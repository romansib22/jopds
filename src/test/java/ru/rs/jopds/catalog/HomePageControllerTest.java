package ru.rs.jopds.catalog;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import ru.rs.jopds.support.AbstractIntegrationTest;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.hamcrest.Matchers.not;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Матрица адресов главной страницы: один адрес — четыре вида по параметрам,
 * и с каждого вида ссылки ведут туда, откуда пришли (адреса — как в закладках)
 */
class HomePageControllerTest extends AbstractIntegrationTest {

    private static final String USER = "home-reader";
    private static final String AUTHOR = "Грин Александр Степанович";
    private static final String TITLE = "Алые паруса домашней страницы";
    private static final String SERIES = "Морские повести домашней страницы";

    private MockHttpSession session;
    private String authorId;

    @BeforeEach
    void seed() throws Exception {
        data.user(USER, "USER");
        session = login(USER, USER);
        authorId = String.valueOf(data.author("грин", "александр", "степанович", AUTHOR));
        data.linkAuthor(data.book(TITLE, "Грин", "ru", SERIES), Long.parseLong(authorId));
    }

    /** Поиск по автору — вид по умолчанию: найденный автор ведёт на свои книги */
    @Test
    void authorSearchLeadsToBooksOfAuthor() throws Exception {
        assertContains(home(Map.of("query", "грин")),
                "Результаты поиска по авторам", AUTHOR, "href=\"/?authorId=" + authorId + "\"");
    }

    /** В результатах поиска по названию автор — ссылка на его книги с возвратом к тому же поиску */
    @Test
    void titleSearchLinksAuthorToBooksOfAuthor() throws Exception {
        assertContains(home(Map.of("query", "паруса", "searchType", "title", "fuzzySearch", "true")),
                "Результаты поиска", TITLE, "class=\"author-link\"", AUTHOR);
    }

    /** Неизвестный тип поиска — как поиск по названию */
    @Test
    void unknownSearchTypeMeansSearchByTitle() throws Exception {
        assertContains(home(Map.of("query", "паруса", "searchType", "nonsense", "fuzzySearch", "true")),
                TITLE, "class=\"author-link\"");
    }

    @Test
    void booksOfAuthorLeadBackToSearchAndToAuthors() throws Exception {
        String fromSearch = home(Map.of("authorId", authorId, "query", "грин",
                "searchType", "author", "fuzzySearch", "true"));
        assertContains(fromSearch, "Книги автора", TITLE, "← Назад к результатам поиска",
                "searchType=author", "fuzzySearch=true");
        // На странице автора его имя — текст, а не ссылка на ту же страницу
        assertThat(fromSearch, not(containsString("class=\"author-link\"")));

        // Префикс в адресе возврата кодируется: каким бы он ни был в имени автора
        assertContains(home(Map.of("authorId", authorId, "fromAuthors", "true", "authorsPrefix", "A&B")),
                "← Назад к авторам", "href=\"/authors?prefix=A%26B\"");
        assertContains(home(Map.of("authorId", authorId, "fromAuthors", "true")), "← Назад к авторам", "href=\"/authors\"");
    }

    @Test
    void booksOfAuthorLinkToSeries() throws Exception {
        assertContains(home(Map.of("authorId", authorId)), "seriesAuthorId=" + authorId, "seriesName=");
    }

    /** Серия известного происхождения ведёт назад: к книгам автора или к новинкам */
    @Test
    void seriesLeadsBackToAuthorOrToNewBooks() throws Exception {
        assertContains(home(Map.of("seriesAuthorId", authorId, "seriesName", SERIES)),
                "Серия:", SERIES, TITLE, "← Назад к книгам автора");

        assertContains(home(Map.of("seriesAuthorId", authorId, "seriesName", SERIES,
                        "fromNewBooks", "true", "newBooksDate", "2020-01-01")),
                "← Назад к результатам поиска", "/new-books?date=2020-01-01");
    }

    @Test
    void newBooksLinkToSeries() throws Exception {
        data.favorite(USER, Long.parseLong(authorId), AUTHOR);

        assertContains(page("/new-books", Map.of("date", "2000-01-01")),
                TITLE, "seriesAuthorId=" + authorId, "fromNewBooks=true", "newBooksDate=2000-01-01");
    }

    private String home(Map<String, String> params) throws Exception {
        return page("/", params);
    }

    private String page(String path, Map<String, String> params) throws Exception {
        MockHttpServletRequestBuilder request = get(path).session(session);
        params.forEach(request::param);
        MvcResult result = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn();
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static void assertContains(String html, String... expected) {
        for (String text : expected) {
            assertThat(html, containsString(text));
        }
    }
}
