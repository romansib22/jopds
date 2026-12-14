package ru.rs.jopds;

import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import ru.rs.jopds.support.AbstractIntegrationTest;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Разметка страниц: общие части (шапка, карточка книги, сообщения, окна) — из фрагментов
 * templates/fragments, а действия размечены data-атрибутами, которые разбирает
 * static/js/common.js. Инлайн-обработчиков в разметке нет
 */
class TemplateRenderTest extends AbstractIntegrationTest {

    private static final String AUTHOR = "Шаблонный Автор";
    private static final String OTHER_AUTHOR = "Шаблонный Второй";
    private static final String OTHER_TITLE = "Шаблонная книга второго автора";
    private static final String TITLE = "Шаблонная книга шаблона";
    private static final String SERIES = "Шаблонная серия";
    private static final String READER = "template-reader";

    /** Адрес и заголовок вкладки страниц каталога */
    private static final String[][] CATALOG_PAGES = {
            {"/", "Каталог книг - JOPDS"},
            {"/authors", "Авторы - JOPDS"},
            {"/favorite-authors", "Избранные авторы - JOPDS"},
            {"/new-books", "Новинки избранных авторов - JOPDS"}};

    /** Адрес и заголовок вкладки остальных страниц пользователя */
    private static final String[][] ACCOUNT_PAGES = {
            {"/settings", "Настройки - JOPDS"},
            {"/settings/change-password", "Смена пароля - JOPDS"},
            {"/admin", "Администрирование - JOPDS"}};

    /** Атрибуты действий: в разметке и в common.js — одни и те же */
    private static final String[] DATA_ACTIONS = {
            "data-annotation", "data-toggle-favorite", "data-remove-favorite",
            "data-open", "data-close", "data-confirm", "data-auto-submit"};

    private MockHttpSession admin;
    private long authorId;
    private long bookId;

    @BeforeEach
    void seedCatalog() throws Exception {
        jdbcTemplate.update("delete from favorite_author where username = ?", ADMIN_LOGIN);
        authorId = data.author("шаблонный", "автор", "", AUTHOR);
        bookId = data.book(TITLE, AUTHOR, "ru", SERIES);
        data.linkAuthor(bookId, authorId);
        data.linkAuthor(data.book(OTHER_TITLE, OTHER_AUTHOR, "ru"),
                data.author("шаблонный", "второй", "", OTHER_AUTHOR));
        jdbcTemplate.update("update books set file_size = ? where id = ?", 1_234_567L, bookId);
        admin = adminSession();
    }

    /** Шапка каталога — из fragments/layout.html: на каждой странице одна, с именем, настройками и выходом */
    @Test
    void catalogPagesShareLayout() throws Exception {
        for (String[] page : CATALOG_PAGES) {
            String html = html(admin, page[0]);

            assertEquals(page[1], between(html, "<title>", "</title>"), page[0]);
            assertEquals(1, count(html, "<header"), page[0]);
            assertEquals(1, count(html, "action=\"/logout\""), page[0]);
            assertEquals(1, count(html, "class=\"header-stats\""), page[0]);
            assertTrue(html.contains("<span>" + ADMIN_LOGIN + "</span>"), page[0]);
            assertTrue(html.contains("href=\"/settings\""), page[0]);
            assertTrue(html.contains(">Администрирование</a>"), page[0]);
            assertNoInlineHandlers(html, page[0]);
        }
        // Вторая строка шапки главной — счётчик книг, переданный страницей
        assertTrue(html(admin, "/").contains("Книг в каталоге:"));
    }

    /** Настройки, смена пароля и администрирование — с той же шапкой, но со своими ссылками */
    @Test
    void accountPagesShareLayout() throws Exception {
        for (String[] page : ACCOUNT_PAGES) {
            String html = html(admin, page[0]);

            assertEquals(page[1], between(html, "<title>", "</title>"), page[0]);
            assertEquals(1, count(html, "<header"), page[0]);
            assertEquals(1, count(html, "action=\"/logout\""), page[0]);
            // Ссылки страницы вставлены в шапку один раз
            assertEquals(1, count(html, "id=\"page-links\""), page[0]);
            assertEquals(1, count(html, ">Главная</a>"), page[0]);
            assertNoInlineHandlers(html, page[0]);
        }
    }

    /** Страница входа и страница ошибки — без аккаунта: их открывают и без сессии */
    @Test
    void publicPagesHaveNoAccountBlock() throws Exception {
        String login = html(null, "/login");
        assertEquals("Вход - JOPDS", between(login, "<title>", "</title>"));
        assertEquals(0, count(login, "<header"), "/login");
        assertEquals(0, count(login, "action=\"/logout\""), "/login");

        String error = mockMvc.perform(get("/error").accept(MediaType.TEXT_HTML)
                        .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 404)
                        .requestAttr(RequestDispatcher.ERROR_REQUEST_URI, "/no-such-page"))
                .andExpect(status().isNotFound())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertEquals("404 — ошибка — JOPDS", between(error, "<title>", "</title>"));
        assertEquals(1, count(error, "<header"), "/error");
        assertEquals(0, count(error, "action=\"/logout\""), "/error");
        assertTrue(error.contains("← На главную"), "/error");
    }

    /** Обычному пользователю в шапке нет ссылки на администрирование */
    @Test
    void plainUserHasNoAdminLink() throws Exception {
        data.user(READER, "USER");

        String home = html(login(READER, READER), "/");
        assertTrue(home.contains("action=\"/logout\""));
        assertFalse(home.contains(">Администрирование</a>"));
    }

    /**
     * Списки книг собраны из fragments/book-card.html: карточка с кнопкой аннотации,
     * а окно аннотации на странице одно
     */
    @Test
    void bookListsAreBuiltFromTheCardFragment() throws Exception {
        // Строгий поиск делит запрос на слова и находит также книги других авторов —
        // поэтому проверяется вхождение карточки, а не число карточек
        String search = html(admin, "/", "query", TITLE, "searchType", "title");
        assertTrue(search.contains("data-book-id=\"" + bookId + "\""), "поиск по названию");
        assertTrue(search.contains("data-size=\"1234567\""));
        // В результатах поиска автор — ссылка на свои книги
        assertTrue(search.contains("class=\"author-link\""));

        // На странице автора его имя — текст
        String ofAuthor = html(admin, "/", "authorId", String.valueOf(authorId));
        assertTrue(ofAuthor.contains("class=\"author-name-display\""));
        assertFalse(ofAuthor.contains("class=\"author-link\""));

        data.favorite(ADMIN_LOGIN, authorId, AUTHOR);
        String newBooks = html(admin, "/new-books", "date", "2000-01-01");

        for (String html : new String[]{search, ofAuthor, newBooks}) {
            assertTrue(html.contains(TITLE));
            assertTrue(html.contains("data-annotation"));
            assertEquals(1, count(html, "id=\"annotationModal\""));
            assertTrue(html.contains("data-close=\"annotationModal\""));
        }
    }

    /** Кнопки избранного — fragments/favorite-button.html: состояние — классом, действие — data-атрибутом */
    @Test
    void favoriteButtonsAreMarkedForCommonScript() throws Exception {
        data.favorite(ADMIN_LOGIN, authorId, AUTHOR);

        // В результатах поиска авторов: избранный — золотая звезда, прочие — пустые
        String search = html(admin, "/", "query", "шаблонный", "searchType", "author");
        assertTrue(search.contains("class=\"btn-favorite btn-favorite-remove\""));
        assertTrue(search.contains("class=\"btn-favorite btn-favorite-add\""));
        assertTrue(search.contains("data-toggle-favorite"));

        // В списке избранных звезда только убирает
        String favorites = html(admin, "/favorite-authors");
        assertTrue(favorites.contains("data-remove-favorite"));
        assertFalse(favorites.contains("data-toggle-favorite"));
    }

    /** Список пользователей размечен один раз (карточки на узком экране — дело CSS), без скриптов в разметке */
    @Test
    void adminPageHasSingleUsersTable() throws Exception {
        String adminPage = html(admin, "/admin");

        assertEquals(1, count(adminPage, "<table"));
        assertTrue(adminPage.contains("class=\"users-table\""));
        assertEquals(data.count("users") + 1, count(adminPage, "<tr"));   // строки пользователей и шапка
        assertTrue(adminPage.contains("data-label=\"Логин\""));
        assertTrue(adminPage.contains("data-open=\"createUserModal\""));
        assertTrue(adminPage.contains("data-close=\"createUserModal\""));
        assertTrue(adminPage.contains("data-auto-submit"));
        assertTrue(adminPage.contains("data-confirm="));
        assertTrue(adminPage.contains("(нельзя деактивировать самого себя)"));
        assertFalse(adminPage.contains("users-table-mobile"));
        assertFalse(adminPage.contains("checkTableOverflow"));
        assertEquals(0, count(adminPage, "success-message"));   // без flash-сообщения — без блока
    }

    /** Итог сохранения настроек и смены пароля страница сообщает по адресу возврата — и только известные */
    @Test
    void settingsPageReportsResultOfReturn() throws Exception {
        assertEquals(1, count(html(admin, "/settings", "success", "saved"), "Настройки успешно сохранены"));
        assertEquals(1, count(html(admin, "/settings", "success", "password_changed"), "Пароль успешно изменен"));
        assertEquals(0, count(html(admin, "/settings"), "success-message"));
        assertEquals(0, count(html(admin, "/settings", "success", "unknown"), "success-message"));
    }

    /** Каждому data-атрибуту действия в разметке есть обработчик в common.js */
    @Test
    void commonScriptHandlesEveryDataAction() throws Exception {
        String script = mockMvc.perform(get("/js/common.js"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);

        // Комментарий в начале файла не в счёт: атрибут должен быть в коде
        String code = script.replaceAll("(?m)^\\s*//.*$", "");
        for (String attribute : DATA_ACTIONS) {
            assertTrue(code.contains(attribute), attribute);
        }
    }

    /** session null — запрос не вошедшего */
    private String html(MockHttpSession session, String page, String... params) throws Exception {
        MockHttpServletRequestBuilder request = get(page);
        if (session != null) {
            request.session(session);
        }
        for (int at = 0; at < params.length; at += 2) {
            request.param(params[at], params[at + 1]);
        }
        return mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static void assertNoInlineHandlers(String html, String page) {
        assertFalse(html.contains("onclick="), page);
        assertFalse(html.contains("onchange="), page);
    }

    private static int count(String text, String part) {
        int found = 0;
        for (int at = text.indexOf(part); at >= 0; at = text.indexOf(part, at + part.length())) {
            found++;
        }
        return found;
    }

    private static String between(String text, String open, String close) {
        int start = text.indexOf(open) + open.length();
        return text.substring(start, text.indexOf(close, start));
    }
}
