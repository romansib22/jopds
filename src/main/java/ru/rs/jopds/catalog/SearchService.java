package ru.rs.jopds.catalog;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import ru.rs.jopds.catalog.BookAuthorRepository.AuthorSummary;
import ru.rs.jopds.users.UserSettingsService;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Locale;

/**
 * Поиск по каталогу: авторы по имени, книги — по названию, серии, автору и избранному.
 * Авторы возвращаются как {@link AuthorRef}, книги — страницами карточек
 * ({@link Page} из {@link BookCard}). Языки, выключенные у пользователя
 * в настройках, отсеивает сам запрос ({@link LanguageFilter})
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SearchService {

    /**
     * Минимальная длина токена FULLTEXT-индекса InnoDB (innodb_ft_min_token_size).
     * Запросы с более короткими словами через MATCH не находятся — для них LIKE-fallback.
     */
    private static final int FULLTEXT_MIN_TOKEN = 3;

    private final BookRepository bookRepository;
    private final BookAuthorRepository authorRepository;
    private final BookCardAssembler bookCardAssembler;
    private final UserSettingsService userSettingsService;

    /**
     * Поиск авторов по одному, двум или трём словам имени (фамилия, имя, отчество —
     * в любом порядке). Нестрогий ищет по началу слов, строгий — по точному совпадению
     */
    public List<AuthorRef> searchAuthors(String query, boolean fuzzy) {
        if (query == null || query.isBlank()) {
            return List.of();
        }

        String[] words = splitWords(query.trim().toLowerCase(Locale.ROOT));
        List<AuthorSummary> found = switch (words.length) {
            case 1 -> fuzzy ? findByLastNameFuzzy(words[0]) : authorRepository.findByLastNameExact(words[0]);
            case 2 -> fuzzy
                    ? authorRepository.findByNameAndLastNameContaining(words[0], words[1])
                    : authorRepository.findByNameAndLastNameExact(words[0], words[1]);
            case 3 -> fuzzy
                    ? authorRepository.findByFullNamePartsContaining(words[0], words[1], words[2])
                    : authorRepository.findByFullNamePartsExact(words[0], words[1], words[2]);
            // Четыре и больше слов каталог не различает
            default -> List.of();
        };

        List<AuthorRef> authors = found.stream().map(AuthorSummary::toAuthorRef).toList();
        log.debug("Поиск авторов по запросу «{}» (нестрогий: {}): найдено {}", query, fuzzy, authors.size());
        return authors;
    }

    /** Книги автора — в порядке каталога */
    public Page<BookCard> booksOfAuthor(long authorId, String userLogin, Pageable pageable) {
        return cards(bookRepository.findBooksByAuthor(authorId, enabledLanguages(userLogin), unsorted(pageable)));
    }

    /** Книги одной серии автора */
    public Page<BookCard> booksOfAuthorSeries(long authorId, String series, String userLogin, Pageable pageable) {
        return cards(bookRepository.findBooksOfAuthorSeries(authorId, series, enabledLanguages(userLogin),
                unsorted(pageable)));
    }

    /**
     * Поиск книг по названию или серии. Нестрогий ищет по началу слов (FULLTEXT-индекс,
     * для коротких слов — LIKE), строгий — по точному совпадению
     */
    public Page<BookCard> searchBooks(String query, SearchType type, String userLogin, boolean fuzzy, Pageable pageable) {
        if (query == null || query.isBlank()) {
            return Page.empty(pageable);
        }

        String text = query.trim().toLowerCase(Locale.ROOT);
        Collection<String> languages = enabledLanguages(userLogin);
        Pageable page = unsorted(pageable);
        Page<BookEntity> books = switch (type) {
            case SERIES -> fuzzy
                    ? bookRepository.findBooksBySeriesContaining(text, languages, page)
                    : bookRepository.findBooksBySeries(text, languages, page);
            case TITLE -> searchByTitle(text, fuzzy, languages, page);
            // По автору ищут авторов (searchAuthors), а не книги
            case AUTHOR -> Page.empty(page);
        };
        return cards(books);
    }

    /** Книги избранных авторов, добавленные не раньше указанной даты, — новые сверху */
    public Page<BookCard> newBooksOfFavoriteAuthors(String username, LocalDate fromDate, Pageable pageable) {
        return cards(bookRepository.findNewBooksOfFavoriteAuthors(username, fromDate, enabledLanguages(username),
                unsorted(pageable)));
    }

    /**
     * Слова запроса: по запятой, если она есть, иначе по пробелам — так понимаются
     * и «Фамилия Имя», и «Фамилия, Имя»
     */
    private static String[] splitWords(String query) {
        String[] words = query.contains(", ")
                ? query.split(", ")
                : query.contains(",") ? query.split(",") : query.split("\\s+");
        return Arrays.stream(words).map(String::trim).toArray(String[]::new);
    }

    /**
     * Нестрогий поиск по фамилии: FULLTEXT-индекс для слов не короче FULLTEXT_MIN_TOKEN,
     * LIKE — для коротких (индекс такие слова не находит)
     */
    private List<AuthorSummary> findByLastNameFuzzy(String lastName) {
        String booleanQuery = toBooleanPrefixQuery(lastName);
        return booleanQuery != null
                ? authorRepository.searchByLastNameFulltext(booleanQuery)
                : authorRepository.findByLastNameContaining(lastName);
    }

    /** Нестрогий поиск по названию — те же два пути, что в {@link #findByLastNameFuzzy} */
    private Page<BookEntity> searchByTitle(String title, boolean fuzzy, Collection<String> languages, Pageable page) {
        if (!fuzzy) {
            return bookRepository.findBooksByTitle(title, languages, page);
        }
        String booleanQuery = toBooleanPrefixQuery(title);
        return booleanQuery != null
                ? bookRepository.searchBooksByTitleFulltext(booleanQuery, languages, page)
                : bookRepository.findBooksByTitleContaining(title, languages, page);
    }

    /** Группы языков, включённых у пользователя в настройках; настройки читаются один раз на список */
    private Collection<String> enabledLanguages(String userLogin) {
        return LanguageFilter.of(userSettingsService.getSettings(userLogin).orElse(null)).groups();
    }

    /** Порядок у каждого списка свой и задан в запросе: из запрошенной страницы берутся только номер и размер */
    private static Pageable unsorted(Pageable pageable) {
        return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
    }

    private Page<BookCard> cards(Page<BookEntity> page) {
        log.debug("Книг в списке: {} (всего: {})", page.getNumberOfElements(), page.getTotalElements());
        return new PageImpl<>(bookCardAssembler.toCards(page.getContent()), page.getPageable(), page.getTotalElements());
    }

    /**
     * Преобразует поисковый запрос в boolean-выражение FULLTEXT: '+слово1* +слово2*'
     * (все слова обязательны, префиксное совпадение — ближе всего к бывшему LIKE '%слово%').
     * Слова короче FULLTEXT_MIN_TOKEN и спецсимволы boolean-режима отбрасываются.
     *
     * @return boolean-запрос или null, если не осталось ни одного подходящего слова (нужен LIKE-fallback)
     */
    private static String toBooleanPrefixQuery(String query) {
        String[] words = query.trim().toLowerCase().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (String word : words) {
            String clean = word.replaceAll("[+\\-<>\\(\\)~*\"@]", "");
            if (clean.length() >= FULLTEXT_MIN_TOKEN) {
                if (sb.length() > 0) {
                    sb.append(' ');
                }
                sb.append('+').append(clean).append('*');
            }
        }
        return sb.length() == 0 ? null : sb.toString();
    }
}
