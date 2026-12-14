package ru.rs.jopds.users;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import ru.rs.jopds.support.AbstractIntegrationTest;

import java.nio.charset.StandardCharsets;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Смена пароля: ошибки — сообщением на той же странице, минимальная длина — из одной политики
 */
class PasswordChangeTest extends AbstractIntegrationTest {

    private static final String PAGE = "/settings/change-password";
    private static final String NEW_PASSWORD = "новый-пароль-пользователя";

    /** У каждого теста свой пользователь: база одна на прогон, а пароль тест меняет по-настоящему */
    private static final String CHANGED = "password-changed";
    private static final String MISMATCH = "password-mismatch";
    private static final String SHORT = "password-short";
    private static final String WRONG_OLD = "password-wrong-old";
    private static final String HINT = "password-hint";

    @Test
    void passwordIsChanged() throws Exception {
        mockMvc.perform(formPost(user(CHANGED), PAGE, PAGE)
                        .param("oldPassword", CHANGED)
                        .param("newPassword", NEW_PASSWORD)
                        .param("confirmPassword", NEW_PASSWORD))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/settings?success=password_changed"));

        login(CHANGED, NEW_PASSWORD);
    }

    @Test
    void mismatchIsReported() throws Exception {
        assertRefused(change(MISMATCH)
                        .param("oldPassword", MISMATCH)
                        .param("newPassword", NEW_PASSWORD)
                        .param("confirmPassword", NEW_PASSWORD + "x"),
                "Новый пароль и подтверждение не совпадают");
    }

    /** Короткий новый пароль не принимается — и пароль остаётся прежним */
    @Test
    void shortPasswordIsRefused() throws Exception {
        assertRefused(change(SHORT)
                        .param("oldPassword", SHORT)
                        .param("newPassword", "short")
                        .param("confirmPassword", "short"),
                PasswordPolicy.MESSAGE);

        login(SHORT, SHORT);
    }

    @Test
    void missingNewPasswordIsReported() throws Exception {
        assertRefused(change(WRONG_OLD).param("oldPassword", WRONG_OLD), "Введите новый пароль");
    }

    @Test
    void wrongOldPasswordIsReported() throws Exception {
        assertRefused(change(WRONG_OLD)
                        .param("oldPassword", "не тот пароль")
                        .param("newPassword", NEW_PASSWORD)
                        .param("confirmPassword", NEW_PASSWORD),
                "Неверный старый пароль");
    }

    /** Подсказка и проверки формы построены на той же минимальной длине, что и серверная проверка */
    @Test
    void pageTellsPasswordPolicy() throws Exception {
        String html = mockMvc.perform(get(PAGE).session(user(HINT)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(html, containsString("не менее " + PasswordPolicy.MIN_LENGTH + " символов"));
        assertThat(html, containsString("data-min-length=\"" + PasswordPolicy.MIN_LENGTH + "\""));
    }

    /** Форма со страницы смены пароля в сессии пользователя, чей пароль равен логину */
    private MockHttpServletRequestBuilder change(String login) throws Exception {
        return formPost(user(login), PAGE, PAGE);
    }

    private MockHttpSession user(String login) throws Exception {
        data.user(login, "USER");
        return login(login, login);
    }

    /** Отказ остаётся на странице с объяснением, без перенаправления */
    private void assertRefused(MockHttpServletRequestBuilder request, String explanation) throws Exception {
        String html = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(html, containsString(explanation));
    }
}
