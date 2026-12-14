package ru.rs.jopds.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.MariaDBContainer;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.nio.charset.StandardCharsets;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * База интеграционных тестов: приложение целиком (HTTP через MockMvc) и настоящая
 * MariaDB в Testcontainers — с теми же миграциями Flyway и нативным SQL, что и в проде.
 *
 * Контейнер один на JVM и живёт до её завершения: контекст Spring кэшируется между
 * тестовыми классами, а соединения пула указывают на порт контейнера. Поэтому база
 * одна на прогон — каждый тест сеет свои данные ({@link TestDataFactory}) и не
 * полагается на порядок выполнения.
 *
 * Без запущенного Docker тесты пропускаются — такой прогон ничего не проверяет.
 *
 * Запросы с токеном строятся на настоящих значениях страницы ({@link #pageToken}).
 * Хелперы spring-security-test здесь не годятся: csrf() и formLogin() подменяют
 * хранилище токенов в общем фильтре CsrfFilter на сессионное — для всех
 * последующих тестов в этой JVM, пока жив кэш контекстов.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers(disabledWithoutDocker = true)
public abstract class AbstractIntegrationTest {

    /** Администратор, которого DataInitializer создаёт при первом старте */
    protected static final String ADMIN_LOGIN = "admin";
    protected static final String ADMIN_PASSWORD = "test-admin-password";

    /** CSRF-токен страницы: cookie XSRF-TOKEN и скрытое поле формы */
    public record PageToken(Cookie cookie, String formValue) {
    }

    /** Скрытое поле CSRF, которое Thymeleaf добавляет в форму с th:action */
    private static final Pattern CSRF_FIELD = Pattern.compile("name=\"_csrf\" value=\"([^\"]+)\"");

    /** Образ БД можно заменить: -Djopds.test.mariadb.image=mariadb:10.6 */
    private static final String MARIADB_IMAGE = System.getProperty("jopds.test.mariadb.image", "mariadb:10.11");

    private static MariaDBContainer<?> database;

    @Autowired
    protected MockMvc mockMvc;
    @Autowired
    protected JdbcTemplate jdbcTemplate;
    @Autowired
    protected ObjectMapper objectMapper;
    @Autowired
    protected TestDataFactory data;

    static synchronized MariaDBContainer<?> database() {
        if (database == null) {
            database = new MariaDBContainer<>(DockerImageName.parse(MARIADB_IMAGE))
                    .withDatabaseName("jopds")
                    .withUsername("jopds")
                    .withPassword("jopds");
            database.start();
        }
        return database;
    }

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        MariaDBContainer<?> db = database();
        registry.add("spring.datasource.url", db::getJdbcUrl);
        registry.add("spring.datasource.username", db::getUsername);
        registry.add("spring.datasource.password", db::getPassword);
        // Явные значения вместо переменных окружения разработчика и .env
        registry.add("admin.default-password", () -> ADMIN_PASSWORD);
        registry.add("inpx.file-path", () -> TestFiles.INPX.toString());
        registry.add("inpx.book-directory", () -> TestFiles.DIR.toString());
    }

    /**
     * Вход через настоящую форму логина — со скрытым полем _csrf и cookie, как у браузера;
     * возвращает сессию с аутентификацией
     */
    protected MockHttpSession login(String username, String password) throws Exception {
        PageToken token = pageToken(null, "/login");
        MvcResult result = mockMvc.perform(post("/login")
                        .param("username", username)
                        .param("password", password)
                        .param("_csrf", token.formValue())
                        .cookie(token.cookie()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/"))
                .andReturn();
        return (MockHttpSession) result.getRequest().getSession(false);
    }

    protected MockHttpSession adminSession() throws Exception {
        return login(ADMIN_LOGIN, ADMIN_PASSWORD);
    }

    /** POST-запрос к REST API как из скрипта страницы (static/js/common.js):
     * CSRF-токен из cookie, выставленной при отрисовке главной страницы, — заголовком */
    protected MockHttpServletRequestBuilder apiPost(MockHttpSession session, String path) throws Exception {
        Cookie token = pageToken(session, "/").cookie();
        return withSession(post(path), session).cookie(token).header("X-XSRF-TOKEN", token.getValue());
    }

    /** POST-запрос формы со страницы page: скрытое поле _csrf и cookie, как у браузера */
    protected MockHttpServletRequestBuilder formPost(MockHttpSession session, String page, String path) throws Exception {
        PageToken token = pageToken(session, page);
        return withSession(post(path), session).cookie(token.cookie()).param("_csrf", token.formValue());
    }

    /**
     * CSRF-токен, который сервер выставил при отрисовке страницы: cookie XSRF-TOKEN
     * (её значение уходит заголовком) и значение скрытого поля _csrf из формы.
     * Сессия null — запрос не вошедшего
     */
    protected PageToken pageToken(MockHttpSession session, String page) throws Exception {
        MvcResult result = mockMvc.perform(withSession(get(page), session))
                .andExpect(status().isOk())
                .andReturn();
        Cookie cookie = result.getResponse().getCookie("XSRF-TOKEN");
        assertNotNull(cookie, "Страница " + page + " не выставила cookie XSRF-TOKEN");
        Matcher field = CSRF_FIELD.matcher(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertTrue(field.find(), "Страница " + page + " не содержит скрытого поля _csrf");
        return new PageToken(cookie, field.group(1));
    }

    private static MockHttpServletRequestBuilder withSession(MockHttpServletRequestBuilder request, MockHttpSession session) {
        return session == null ? request : request.session(session);
    }

    protected JsonNode getJson(MockHttpSession session, String path) throws Exception {
        MvcResult result = mockMvc.perform(get(path).session(session))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    protected long oneLong(String sql, Object... args) {
        return jdbcTemplate.queryForObject(sql, Long.class, args);
    }

    protected String oneString(String sql, Object... args) {
        return jdbcTemplate.queryForObject(sql, String.class, args);
    }

    /** Имена индексов таблицы (включая PRIMARY и уникальные) */
    protected Set<String> indexNames(String table) {
        return new TreeSet<>(jdbcTemplate.queryForList(
                "select distinct index_name from information_schema.statistics "
                        + "where table_schema = database() and table_name = ?", String.class, table));
    }
}
