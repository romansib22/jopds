package ru.rs.jopds;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import ru.rs.jopds.catalog.AuthorService;
import ru.rs.jopds.support.AbstractIntegrationTest;

import java.util.Locale;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Дымовые проверки страниц: открываются и показывают посеянные данные
 * (кириллица проходит через БД, шаблоны и поиск без искажений)
 */
class PagesSmokeTest extends AbstractIntegrationTest {

    private static final String FULL_NAME = "Булгаков Михаил Афанасьевич";
    private static final String TITLE = "Мастер и Маргарита";
    private static final String SERIES = "Библиотека русской классики";
    private static final String ENGLISH_AUTHOR = "Clarke Arthur Charles";

    private long authorId;
    private MockHttpSession admin;

    @BeforeEach
    void seedCatalog() throws Exception {
        jdbcTemplate.update("delete from favorite_author where username = 'admin'");
        authorId = data.author("булгаков", "михаил", "афанасьевич", FULL_NAME);
        data.linkAuthor(data.book(TITLE, FULL_NAME, "ru", SERIES), authorId);
        // Автор на латинице — для фильтра алфавита
        data.author("clarke", "arthur", "charles", ENGLISH_AUTHOR);
        data.favorite(ADMIN_LOGIN, authorId, FULL_NAME);
        admin = adminSession();
    }

    @Test
    void homePageRenders() throws Exception {
        mockMvc.perform(get("/").session(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Книг в каталоге:")))
                .andExpect(content().string(containsString("Администрирование")));
    }

    @Test
    void searchByAuthorExact() throws Exception {
        mockMvc.perform(get("/").session(admin).param("query", "булгаков").param("searchType", "author"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Найдено авторов:")))
                .andExpect(content().string(containsString(FULL_NAME)));
    }

    /** Нестрогий поиск идёт через FULLTEXT-индекс (слова короче 3 символов — через LIKE) */
    @Test
    void searchByAuthorFuzzy() throws Exception {
        mockMvc.perform(get("/").session(admin).param("query", "булг").param("searchType", "author")
                        .param("fuzzySearch", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(FULL_NAME)));
    }

    @Test
    void searchByTitle() throws Exception {
        // строгий и нестрогий поиск должны находить книгу и показывать её автора
        for (String[] params : new String[][]{
                {"мастер и маргарита", null},
                {"маргарит", "true"}}) {
            var request = get("/").session(admin)
                    .param("query", params[0])
                    .param("searchType", "title");
            if (params[1] != null) {
                request.param("fuzzySearch", params[1]);
            }
            mockMvc.perform(request)
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString(TITLE)))
                    .andExpect(content().string(containsString(FULL_NAME)));
        }
    }

    @Test
    void searchBySeries() throws Exception {
        mockMvc.perform(get("/").session(admin).param("query", "библиотека").param("searchType", "series")
                        .param("fuzzySearch", "true"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(SERIES)))
                .andExpect(content().string(containsString(TITLE)));
    }

    @Test
    void booksOfAuthor() throws Exception {
        mockMvc.perform(get("/").session(admin).param("authorId", String.valueOf(authorId)))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Книги автора")))
                .andExpect(content().string(containsString(TITLE)))
                .andExpect(content().string(containsString(FULL_NAME)));
    }

    @Test
    void seriesOfAuthor() throws Exception {
        mockMvc.perform(get("/").session(admin)
                        .param("seriesAuthorId", String.valueOf(authorId))
                        .param("seriesName", SERIES))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Серия:")))
                .andExpect(content().string(containsString(SERIES)))
                .andExpect(content().string(containsString(TITLE)));
    }

    @Test
    void authorsIndexShowsFirstCharacters() throws Exception {
        mockMvc.perform(get("/authors").session(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Авторы")))
                .andExpect(content().string(containsString(">Б<")));
    }

    @Test
    void authorsByPrefix() throws Exception {
        mockMvc.perform(get("/authors").session(admin).param("prefix", "БУЛ"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(FULL_NAME)));
    }

    /**
     * Список авторов длиннее одной колонки — в несколько колонок. На коротком префиксе
     * стольких авторов не показывают вовсе: следующая ступень префиксов
     */
    @Test
    void authorsListColumns() throws Exception {
        String many = "Пейджинговый Автор";
        int count = AuthorService.AUTHORS_PER_COLUMN + 5;
        for (int number = 1; number <= count; number++) {
            String fullName = many + " " + number;
            long id = data.author("пейджинговый", "автор " + number, "", fullName);
            data.linkAuthor(data.book("Пейджинговая книга " + number, fullName, "ru"), id);
        }

        // Длинный префикс: авторы показываются всегда, длинный список — в несколько колонок
        mockMvc.perform(get("/authors").session(admin).param("prefix", "ПЕЙДЖИНГ"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("authors-list-container-multi")))
                .andExpect(content().string(containsString(many + " " + count)));

        // Короткий префикс: авторов больше одной колонки — список сменяется префиксами следующей длины
        mockMvc.perform(get("/authors").session(admin).param("prefix", "ПЕЙ"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("prefixes-list")))
                .andExpect(content().string(not(containsString("authors-list"))));

        // На том же длинном префиксе авторов немного — одна колонка
        mockMvc.perform(get("/authors").session(admin).param("prefix", many.toUpperCase(Locale.ROOT) + " 1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("authors-list-container-single")));
    }

    /** Фильтр алфавита хранится в сессии: выбранное значение отмечено в форме и действует на список букв */
    @Test
    void authorsFilterIsKeptInSession() throws Exception {
        mockMvc.perform(formPost(admin, "/authors", "/authors/filter").param("filterType", "ENGLISH"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/authors"));
        mockMvc.perform(get("/authors").session(admin))
                .andExpect(content().string(containsString("<option value=\"ENGLISH\" selected=\"selected\">")))
                .andExpect(content().string(containsString(">C<")))
                .andExpect(content().string(not(containsString(">Б<"))));

        // Неизвестное значение — как «Все»
        mockMvc.perform(formPost(admin, "/authors", "/authors/filter").param("filterType", "unknown"))
                .andExpect(status().is3xxRedirection());
        mockMvc.perform(get("/authors").session(admin))
                .andExpect(content().string(containsString("<option value=\"ALL\" selected=\"selected\">")))
                .andExpect(content().string(containsString(">Б<")));
    }

    @Test
    void favoriteAuthorsPage() throws Exception {
        mockMvc.perform(get("/favorite-authors").session(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(FULL_NAME)));
    }

    @Test
    void newBooksOfFavoriteAuthors() throws Exception {
        mockMvc.perform(get("/new-books").session(admin).param("date", "2000-01-01"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(TITLE)));
    }

    @Test
    void settingsPages() throws Exception {
        mockMvc.perform(get("/settings").session(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Фильтр при поиске")));
        mockMvc.perform(get("/settings/change-password").session(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Изменить пароль")));
    }

    @Test
    void adminPage() throws Exception {
        mockMvc.perform(get("/admin").session(admin))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Сканирование INPX-файла")))
                .andExpect(content().string(containsString("Список пользователей")));
    }

    @Test
    void loginPageIsPublic() throws Exception {
        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Войти")));
    }

    @Test
    void anonymousIsRedirectedToLogin() throws Exception {
        mockMvc.perform(get("/"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrlPattern("**/login"));
    }

    @Test
    void plainUserCannotOpenAdminPage() throws Exception {
        data.user("reader", "USER");
        mockMvc.perform(get("/admin").session(login("reader", "reader")))
                .andExpect(status().isForbidden());
    }

    /** На каждой странице со скриптами подключён common.js: CSRF-токен для запросов к API */
    @Test
    void pagesLoadCommonScripts() throws Exception {
        for (String page : new String[]{"/", "/authors", "/favorite-authors", "/new-books", "/admin"}) {
            mockMvc.perform(get(page).session(admin))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("src=\"/js/common.js\"")));
        }
        mockMvc.perform(get("/js/common.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("function getCsrfToken()")));
    }

    /** Фильтр языков из настроек действует на все виды поиска книг */
    @Test
    void languageFilterHidesUnwantedBooks() throws Exception {
        data.user("polyglot", "USER");
        long author = data.author("гонкур", "", "", "Гонкур");
        data.linkAuthor(data.book("Книга на русском", "Гонкур", "ru"), author);
        data.linkAuthor(data.book("Das Buch auf Deutsch", "Goncourt", "de"), author);
        MockHttpSession session = login("polyglot", "polyglot");

        // В настройках отмечен только русский язык
        mockMvc.perform(formPost(session, "/settings", "/settings/search-filters")
                        .param("searchRussian", "true"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/settings?success=saved"));

        String hidden = "Das Buch auf Deutsch";
        mockMvc.perform(get("/").session(session).param("authorId", String.valueOf(author)))
                .andExpect(content().string(containsString("Книга на русском")))
                .andExpect(content().string(not(containsString(hidden))));
        mockMvc.perform(get("/").session(session).param("query", "buch").param("searchType", "title")
                        .param("fuzzySearch", "true"))
                .andExpect(content().string(containsString("Ничего не найдено")))
                .andExpect(content().string(not(containsString(hidden))));
        mockMvc.perform(get("/").session(session).param("query", "книга на русском").param("searchType", "title"))
                .andExpect(content().string(containsString("Книга на русском")));
    }
}
