package ru.rs.jopds;

import com.fasterxml.jackson.databind.JsonNode;
import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import ru.rs.jopds.support.AbstractIntegrationTest;
import ru.rs.jopds.support.TestFiles;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.TreeSet;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Любой отказ REST API — JSON с одним полем error (его читает скрипт страницы);
 * ошибка вне контроллеров — обычная страница ошибки
 */
class ApiErrorsTest extends AbstractIntegrationTest {

    private static final String LOGIN = "api-errors-reader";

    private MockHttpSession user;

    @BeforeEach
    void signIn() throws Exception {
        data.user(LOGIN, "USER");
        user = login(LOGIN, LOGIN);
    }

    @Test
    void unknownBookIsNotFoundWithReason() throws Exception {
        long unknown = oneLong("select coalesce(max(id), 0) + 1 from books");

        assertError(get("/api/books/annotation").session(user).param("bookId", String.valueOf(unknown)),
                HttpStatus.NOT_FOUND, "Книга не найдена");
    }

    /** Параметр не того типа или отсутствует, тело не разбирается — 400 с общим текстом, без устройства Spring внутри */
    @Test
    void malformedRequestIsBadRequest() throws Exception {
        assertError(get("/api/books/download").session(user).param("bookId", "abc"),
                HttpStatus.BAD_REQUEST, "Некорректный запрос");
        assertError(get("/api/books/download").session(user), HttpStatus.BAD_REQUEST, "Некорректный запрос");
        assertError(apiPost(user, "/api/favorite-authors/toggle-by-id")
                        .contentType(MediaType.APPLICATION_JSON).content("{не json"),
                HttpStatus.BAD_REQUEST, "Некорректный запрос");
    }

    /** Битый архив — 500 с понятным текстом; подробности (путь, исключение) — только в журнале */
    @Test
    void unreadableArchiveIsInternalError() throws Exception {
        Path broken = TestFiles.DIR.resolve("broken.zip");
        Files.write(broken, new byte[]{1, 2, 3});
        long bookId = data.bookInArchive("Книга из битого архива", "broken.zip", "book");

        assertError(get("/api/books/annotation").session(user).param("bookId", String.valueOf(bookId)),
                HttpStatus.INTERNAL_SERVER_ERROR, "Ошибка при чтении файла книги");
    }

    /** Ошибка вне контроллеров API не превращается в «внутреннюю ошибку»: нет такой страницы — 404 */
    @Test
    void missingPageAndStaticFileAreNotFound() throws Exception {
        mockMvc.perform(get("/no-such-page").session(user))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/js/no-such-script.js").session(user))
                .andExpect(status().isNotFound())
                .andExpect(content().string(not(containsString("Внутренняя ошибка"))));
    }

    /** Страница ошибки: код, понятный текст и выход на главную — в том числе без сессии */
    @Test
    void errorPageExplainsItself() throws Exception {
        assertErrorPage(null, 404, "Страница не найдена.");
        assertErrorPage(user, 403, "Недостаточно прав.");
        assertErrorPage(user, 500, "Произошла внутренняя ошибка.");
    }

    /** session null — запрос не вошедшего */
    private void assertErrorPage(MockHttpSession session, int code, String explanation) throws Exception {
        // Как браузер: страница HTML, а не JSON для роботов и скриптов
        MockHttpServletRequestBuilder request = get("/error")
                .accept(MediaType.TEXT_HTML)
                .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, code)
                .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, "/some-page");
        if (session != null) {
            request.session(session);
        }
        mockMvc.perform(request)
                .andExpect(status().is(code))
                .andExpect(content().string(containsString("Ошибка " + code)))
                .andExpect(content().string(containsString(explanation)))
                .andExpect(content().string(containsString("На главную")));
    }

    private void assertError(MockHttpServletRequestBuilder request, HttpStatus status, String message) throws Exception {
        MvcResult result = mockMvc.perform(request)
                .andExpect(status().is(status.value()))
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertEquals(Set.of("error"), fieldNames(json), json.toPrettyString());
        assertEquals(message, json.get("error").asText());
    }

    private static Set<String> fieldNames(JsonNode json) {
        Set<String> names = new TreeSet<>();
        json.fieldNames().forEachRemaining(names::add);
        return names;
    }
}
