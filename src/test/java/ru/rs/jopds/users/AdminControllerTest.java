package ru.rs.jopds.users;

import org.hamcrest.Matcher;
import org.hamcrest.MatcherAssert;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.info.BuildProperties;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MvcResult;
import ru.rs.jopds.support.AbstractIntegrationTest;

import java.nio.charset.StandardCharsets;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Итог операций с пользователями показывается на странице администрирования
 * и не уносится в адрес страницы
 */
class AdminControllerTest extends AbstractIntegrationTest {

    private static final String PASSWORD = "пароль-для-тестового-пользователя";

    @Autowired
    private BuildProperties buildProperties;

    private MockHttpSession admin;

    @BeforeEach
    void signIn() throws Exception {
        admin = adminSession();
    }

    @Test
    void createdUserIsReportedOnce() throws Exception {
        mockMvc.perform(formPost(admin, "/admin", "/admin/users/create")
                        .param("login", "admin-created")
                        .param("password", PASSWORD)
                        .param("roleId", userRoleId())
                        .param("description", "Создан тестом"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin"));

        assertAdminPage(allOf(
                containsString("Пользователь успешно создан"),
                containsString("admin-created")));
        assertAdminPage(not(containsString("Пользователь успешно создан"))); // сообщение показано один раз
    }

    /** Текст ошибки — на странице, а не в адресе: адрес с текстом исключения оставался в истории браузера */
    @Test
    void invalidDataIsReportedOnPageNotInUrl() throws Exception {
        String login = "admin-already-exists";
        data.user(login, "USER");

        mockMvc.perform(formPost(admin, "/admin", "/admin/users/create")
                        .param("login", login)
                        .param("password", PASSWORD)
                        .param("roleId", userRoleId()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin"));

        assertAdminPage(containsString("Ошибка: Пользователь с логином " + login + " уже существует"));
        assertAdminPage(not(containsString("уже существует")));

        long unknownRole = unknownRoleId();
        mockMvc.perform(formPost(admin, "/admin", "/admin/users/create")
                        .param("login", "admin-unknown-role")
                        .param("password", PASSWORD)
                        .param("roleId", String.valueOf(unknownRole)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin"));

        assertAdminPage(containsString("Ошибка: Роль с ID " + unknownRole + " не найдена"));
    }

    /** Короткий пароль не принимается формой — раньше так создавали пользователя с пустым паролем */
    @Test
    void shortPasswordIsRefused() throws Exception {
        String login = "admin-short-password";

        mockMvc.perform(formPost(admin, "/admin", "/admin/users/create")
                        .param("login", login)
                        .param("password", "short")
                        .param("roleId", userRoleId()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin"));

        assertAdminPage(containsString("Ошибка: " + PasswordPolicy.MESSAGE));
        assertEquals(0L, userCount(login));
    }

    /** Версия на странице — та, что собрал Maven (build-info), а не зашитая в шаблоне */
    @Test
    void buildVersionIsShown() throws Exception {
        assertAdminPage(containsString(">" + buildProperties.getVersion() + "<"));
    }

    /** Форма объясняет, чего не хватает, и пользователя не создаёт */
    @Test
    void missingFieldsAreReported() throws Exception {
        String noRole = "admin-no-role";
        mockMvc.perform(formPost(admin, "/admin", "/admin/users/create")
                        .param("login", noRole)
                        .param("password", PASSWORD))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin"));

        assertAdminPage(containsString("Ошибка: Выберите роль"));
        assertEquals(0L, userCount(noRole));

        mockMvc.perform(formPost(admin, "/admin", "/admin/users/create")
                        .param("login", " ")
                        .param("password", PASSWORD)
                        .param("roleId", userRoleId()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin"));

        assertAdminPage(containsString("Ошибка: Введите логин"));
        assertEquals(0L, userCount(" "));
    }

    @Test
    void roleChangeIsReported() throws Exception {
        String login = "admin-role-change";
        data.user(login, "USER");
        long adminRoleId = oneLong("select id from roles where name = 'ADMIN'");

        mockMvc.perform(formPost(admin, "/admin", "/admin/users/" + login + "/role")
                        .param("roleId", String.valueOf(adminRoleId)))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin"));

        assertAdminPage(containsString("Роль пользователя обновлена"));
        assertEquals(adminRoleId, oneLong("select role_id from users where login = ?", login));
    }

    @Test
    void selfDeactivationIsRefused() throws Exception {
        mockMvc.perform(formPost(admin, "/admin", "/admin/users/" + ADMIN_LOGIN + "/deactivate"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin"));

        assertAdminPage(containsString("Ошибка: Нельзя деактивировать самого себя"));
        assertEquals(1L, activeCount(ADMIN_LOGIN));
    }

    @Test
    void userIsDeactivatedAndActivated() throws Exception {
        String login = "admin-deactivated";
        data.user(login, "USER");

        mockMvc.perform(formPost(admin, "/admin", "/admin/users/" + login + "/deactivate"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin"));

        assertEquals(0L, activeCount(login));
        assertAdminPage(containsString("Пользователь деактивирован"));

        mockMvc.perform(formPost(admin, "/admin", "/admin/users/" + login + "/activate"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/admin"));

        assertEquals(1L, activeCount(login));
        assertAdminPage(containsString("Пользователь активирован"));
    }

    /** Страница администрирования в сессии админа (заодно расходует сообщение прошлого действия) */
    private void assertAdminPage(Matcher<? super String> matcher) throws Exception {
        MvcResult result = mockMvc.perform(get("/admin").session(admin))
                .andExpect(status().isOk())
                .andReturn();
        MatcherAssert.assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8), matcher);
    }

    private String userRoleId() {
        return String.valueOf(oneLong("select id from roles where name = 'USER'"));
    }

    private long unknownRoleId() {
        return oneLong("select coalesce(max(id), 0) + 1 from roles");
    }

    private long activeCount(String login) {
        return oneLong("select count(*) from users where login = ? and is_active", login);
    }

    private long userCount(String login) {
        return oneLong("select count(*) from users where login = ?", login);
    }
}
