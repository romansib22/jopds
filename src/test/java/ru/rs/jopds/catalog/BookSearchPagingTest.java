package ru.rs.jopds.catalog;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import ru.rs.jopds.support.AbstractIntegrationTest;
import ru.rs.jopds.users.UserSettingsService;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.function.IntFunction;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Постраничные списки книг: страницы не пересекаются и не теряют книги, счётчик
 * страниц учитывает фильтр языка, а ссылки навигации сохраняют параметры поиска.
 *
 * Названия и имена здесь не встречаются больше ни в одном тесте: база одна на прогон
 */
class BookSearchPagingTest extends AbstractIntegrationTest {

    private static final String USER = "paging-reader";
    private static final int PAGE_SIZE = 50;
    private static final int BOOKS = 130;

    private static final String TOKEN = "pagingbook";
    private static final String AUTHOR = "Paging Author";
    private static final String SERIES = "PagingSeries";

    /** Книги с разными вариантами записи языка, какие встречаются в каталоге */
    private static final String[] LANGUAGES = {
            "ru", "RU", "rus", "russian", "русский",
            "en", " eng ", "english", "английский",
            "de", "uk", "", "   ", null};
    private static final boolean[] FLAGS = {true, false};

    @Autowired
    private SearchService searchService;
    @Autowired
    private UserSettingsService userSettingsService;

    private MockHttpSession session;
    private long authorId;

    @BeforeEach
    void seed() throws Exception {
        data.clearCatalog();
        data.user(USER, "USER");
        // Настройки остаются от прошлого теста: включаем все языки
        userSettingsService.saveSettings(USER, true, true, true);
        session = login(USER, USER);
    }

    @Test
    void titleSearchPagesDoNotOverlap() {
        seedBooks();

        IntFunction<Page<BookCard>> search =
                index -> searchService.searchBooks(TOKEN, SearchType.TITLE, USER, true, pageable(index));

        assertEquals(title(1), search.apply(0).getContent().getFirst().title(), "порядок каталога — по возрастанию ID");
        assertPagesDoNotOverlap(search);
    }

    @Test
    void seriesSearchPagesDoNotOverlap() {
        seedBooks();

        assertPagesDoNotOverlap(index -> searchService.searchBooks(SERIES, SearchType.SERIES, USER, false, pageable(index)));
    }

    @Test
    void booksOfAuthorPagesDoNotOverlap() {
        seedBooks();

        assertPagesDoNotOverlap(index -> searchService.booksOfAuthor(authorId, USER, pageable(index)));
    }

    @Test
    void seriesOfAuthorPagesDoNotOverlap() {
        seedBooks();

        assertPagesDoNotOverlap(index -> searchService.booksOfAuthorSeries(authorId, SERIES, USER, pageable(index)));
    }

    /** За избранным автором закреплены те же книги, что и в каталоге: новинки — тоже три страницы */
    @Test
    void newBooksPagesDoNotOverlap() {
        seedBooks();
        data.favorite(USER, authorId, AUTHOR);

        assertPagesDoNotOverlap(index ->
                searchService.newBooksOfFavoriteAuthors(USER, LocalDate.of(2000, 1, 1), pageable(index)));
    }

    /**
     * Фильтр языка в SQL (LanguageFilter) отбирает те же книги, что отбирало прежде
     * правило в Java: как ни записан язык книги и какие флаги ни сохранены
     */
    @Test
    void languageFilterMatchesFormerJavaRule() {
        for (String language : LANGUAGES) {
            data.book(TOKEN + " language", AUTHOR, language);
        }
        PageRequest whole = PageRequest.of(0, BOOKS);

        for (boolean russian : FLAGS) {
            for (boolean english : FLAGS) {
                for (boolean other : FLAGS) {
                    userSettingsService.saveSettings(USER, russian, english, other);

                    List<String> found = searchService.searchBooks(TOKEN + " language", SearchType.TITLE, USER, false, whole)
                            .getContent().stream().map(book -> String.valueOf(book.language())).sorted().toList();

                    assertEquals(expected(russian, english, other), found,
                            "русский=" + russian + ", английский=" + english + ", другие=" + other);
                }
            }
        }
    }

    /** NULL в колонке настроек — язык выключен; записи настроек нет — включены все */
    @Test
    void missingSettingsAndNullFlags() {
        seedBooks();
        PageRequest whole = PageRequest.of(0, BOOKS);

        jdbcTemplate.update("update user_settings set search_russian = null where user_login = ?", USER);
        assertEquals(0, searchService.booksOfAuthor(authorId, USER, whole).getTotalElements(),
                "NULL в колонке — как снятый флажок");

        assertEquals(BOOKS, searchService.booksOfAuthor(authorId, "reader-without-settings", whole).getTotalElements(),
                "настроек не сохраняли — книг не прячем");
    }

    @Test
    void pagerKeepsSearchParameters() throws Exception {
        seedBooks();

        String html = page("/", "query", TOKEN, "searchType", "title", "fuzzySearch", "true", "page", "1");

        assertContains(html,
                "Найдено книг: <strong>130</strong>",
                "Страница <span>2</span> из <span>3</span>",
                "href=\"/?query=" + TOKEN + "&amp;searchType=title&amp;fuzzySearch=true&amp;page=0\"",
                "href=\"/?query=" + TOKEN + "&amp;searchType=title&amp;fuzzySearch=true&amp;page=2\"");
        assertEquals(PAGE_SIZE, cards(html));
    }

    @Test
    void firstAndLastPagesHaveOneLinkEach() throws Exception {
        seedBooks();

        String first = page("/", "query", SERIES, "searchType", "series", "page", "0");
        assertContains(first, "Страница <span>1</span> из <span>3</span>", "Следующая →");
        assertThat(first, not(containsString("← Предыдущая")));

        String last = page("/", "query", SERIES, "searchType", "series", "page", "2");
        assertContains(last, "Страница <span>3</span> из <span>3</span>", "← Предыдущая");
        assertThat(last, not(containsString("Следующая →")));
        assertEquals(BOOKS - 2 * PAGE_SIZE, cards(last));
    }

    /** Книг меньше страницы — навигация не нужна */
    @Test
    void singlePageHasNoPager() throws Exception {
        authorId = data.author("paging", "single", "", AUTHOR);
        data.linkAuthor(data.book(TOKEN + " single", AUTHOR, "ru"), authorId);

        String html = page("/", "authorId", String.valueOf(authorId));

        assertEquals(1, cards(html));
        assertThat(html, not(containsString("class=\"pager\"")));
    }

    /** Размер страницы ограничен настройкой (200), сортировка из запроса не применяется — у списков свой порядок */
    @Test
    void pageSizeIsLimitedAndSortIsIgnored() throws Exception {
        seedBooks();

        String html = page("/", "authorId", String.valueOf(authorId), "size", "500", "sort", "nonsense");

        assertEquals(BOOKS, cards(html), "запрошено 500 — умещается в предел 200, все книги на одной странице");
        assertThat(html, not(containsString("class=\"pager\"")));
    }

    @Test
    void otherListsArePaginatedToo() throws Exception {
        seedBooks();
        data.favorite(USER, authorId, AUTHOR);

        String booksOfAuthor = page("/", "authorId", String.valueOf(authorId),
                "fromAuthors", "true", "authorsPrefix", "PAG", "page", "2");
        assertContains(booksOfAuthor, "Страница <span>3</span> из <span>3</span>",
                "href=\"/?authorId=" + authorId + "&amp;fromAuthors=true&amp;authorsPrefix=PAG&amp;page=1\"");

        String series = page("/", "seriesAuthorId", String.valueOf(authorId), "seriesName", SERIES, "page", "1");
        assertContains(series, "Страница <span>2</span> из <span>3</span>",
                "href=\"/?seriesAuthorId=" + authorId + "&amp;seriesName=" + SERIES + "&amp;page=2\"");

        String newBooks = page("/new-books", "date", "2000-01-01", "page", "1");
        assertContains(newBooks, "Страница <span>2</span> из <span>3</span>",
                "href=\"/new-books?date=2000-01-01&amp;page=2\"");
    }

    /** Страница за пределами списка (закладка на то время, когда книг было больше) — просто пустая */
    @Test
    void pageBeyondLastIsEmpty() throws Exception {
        seedBooks();

        String html = page("/", "authorId", String.valueOf(authorId), "page", "999");

        assertEquals(0, cards(html));
        assertThat(html, not(containsString("Страница ")));
    }

    /** BOOKS книг одного автора в одной серии; названия различаются номером */
    private void seedBooks() {
        authorId = data.author("paging", "author", "", AUTHOR);
        for (int number = 1; number <= BOOKS; number++) {
            data.linkAuthor(data.book(title(number), AUTHOR, "ru", SERIES), authorId);
        }
    }

    private static String title(int number) {
        return TOKEN + " " + number;
    }

    private static PageRequest pageable(int index) {
        return PageRequest.of(index, PAGE_SIZE);
    }

    /** Первая страница — полная, на остальных книги, которых не было на предыдущих; всего — BOOKS */
    private void assertPagesDoNotOverlap(IntFunction<Page<BookCard>> list) {
        Page<BookCard> first = list.apply(0);
        assertEquals(BOOKS, first.getTotalElements());
        assertEquals(3, first.getTotalPages());

        List<String> titles = new ArrayList<>();
        for (int index = 0; index < first.getTotalPages(); index++) {
            List<String> onPage = list.apply(index).getContent().stream().map(BookCard::title).toList();
            assertEquals(Math.min(PAGE_SIZE, BOOKS - index * PAGE_SIZE), onPage.size(), "страница " + index);
            titles.addAll(onPage);
        }
        assertEquals(BOOKS, titles.size());
        assertEquals(BOOKS, new HashSet<>(titles).size(), "одна и та же книга попала на две страницы");
    }

    /** Прежнее правило (Java): пустой язык — «другие», иначе — по нижнему регистру и без пробелов */
    private static List<String> expected(boolean russian, boolean english, boolean other) {
        List<String> languages = new ArrayList<>();
        for (String language : LANGUAGES) {
            String group = formerJavaGroup(language);
            boolean enabled = (russian && "ru".equals(group))
                    || (english && "en".equals(group))
                    || (other && "other".equals(group));
            if (enabled) {
                languages.add(String.valueOf(language));
            }
        }
        return languages.stream().sorted().toList();
    }

    private static String formerJavaGroup(String language) {
        if (language == null || language.trim().isEmpty()) {
            return "other";
        }
        String normalized = language.toLowerCase(Locale.ROOT).trim();
        if (List.of("ru", "rus", "russian", "русский").contains(normalized)) {
            return "ru";
        }
        if (List.of("en", "eng", "english", "английский").contains(normalized)) {
            return "en";
        }
        return "other";
    }

    /** Страница с параметрами запроса в адресе — как её открывает ссылка навигации */
    private String page(String path, String... parameters) throws Exception {
        MockHttpServletRequestBuilder request = get(path).session(session);
        for (int index = 0; index < parameters.length; index += 2) {
            request.queryParam(parameters[index], parameters[index + 1]);
        }
        MvcResult result = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andReturn();
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private static int cards(String html) {
        return html.split("class=\"book-card\"", -1).length - 1;
    }

    private static void assertContains(String html, String... expected) {
        for (String text : expected) {
            assertThat(html, containsString(text));
        }
    }
}
