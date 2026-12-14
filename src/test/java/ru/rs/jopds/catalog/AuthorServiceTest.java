package ru.rs.jopds.catalog;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.rs.jopds.catalog.AuthorService.AuthorNavigationResult;
import ru.rs.jopds.catalog.AuthorService.AuthorNavigationType;
import ru.rs.jopds.catalog.BookAuthorRepository.AuthorSummary;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Ступень навигации по алфавиту выбирается по длине префикса и числу авторов на нём
 */
@ExtendWith(MockitoExtension.class)
class AuthorServiceTest {

    @Mock
    private BookAuthorRepository authorRepository;

    @InjectMocks
    private AuthorService authorService;

    @Test
    void firstCharsAreFilteredByAlphabet() {
        when(authorRepository.getFirstChars()).thenReturn(List.of("A", "А", "Б", "#", "É"));

        AuthorNavigationResult result = authorService.getNavigationResult(null, AuthorFilter.RUSSIAN);

        assertEquals(AuthorNavigationType.FIRST_CHARS, result.type());
        assertEquals(List.of("А", "Б"), result.items());
        assertNull(result.currentPrefix(), "с первой страницы идти «назад» некуда");
        assertFalse(result.multiColumn());
    }

    /** На коротком префиксе список длиннее одной колонки заменяется следующей ступенью префиксов */
    @Test
    void shortPrefixWithManyAuthorsGoesOneLevelDeeper() {
        when(authorRepository.findByFullNamePrefix("АБ")).thenReturn(authors(AuthorService.AUTHORS_PER_COLUMN + 1));
        when(authorRepository.findPrefixes("АБ", 3)).thenReturn(List.of("АБВ", "АБГ"));

        // Префикс приходит таким, каким его ввели, — обрезается и переводится в верхний регистр
        AuthorNavigationResult result = authorService.getNavigationResult(" аб ", AuthorFilter.ALL);

        assertEquals(AuthorNavigationType.PREFIXES, result.type());
        assertEquals(List.of("АБВ", "АБГ"), result.items());
        assertEquals("АБ", result.currentPrefix());
    }

    /** Начиная с четырёх символов префикса авторы показываются сразу, сколько бы их ни было */
    @Test
    void longPrefixShowsAuthorsAtOnce() {
        List<AuthorSummary> many = authors(AuthorService.AUTHORS_PER_COLUMN + 10);
        when(authorRepository.findByFullNamePrefix("АБВГ")).thenReturn(many);

        AuthorNavigationResult result = authorService.getNavigationResult("АБВГ", AuthorFilter.ALL);

        assertEquals(AuthorNavigationType.AUTHORS, result.type());
        assertEquals(many.size(), result.authors().size());
        assertEquals("АБВГ", result.currentPrefix());
        assertTrue(result.multiColumn(), "список длиннее одной колонки — в несколько колонок");
    }

    @Test
    void shortPrefixWithFewAuthorsShowsThem() {
        when(authorRepository.findByFullNamePrefix("АБ")).thenReturn(authors(AuthorService.AUTHORS_PER_COLUMN));

        AuthorNavigationResult result = authorService.getNavigationResult("АБ", AuthorFilter.ALL);

        assertEquals(AuthorNavigationType.AUTHORS, result.type());
        assertEquals(AuthorService.AUTHORS_PER_COLUMN, result.authors().size());
        assertFalse(result.multiColumn(), "список в одну колонку — ровно столько в ней помещается");
    }

    @Test
    void shortListOnLongPrefixIsSingleColumn() {
        when(authorRepository.findByFullNamePrefix("АБВГ")).thenReturn(authors(3));

        AuthorNavigationResult result = authorService.getNavigationResult("АБВГ", AuthorFilter.ALL);

        assertEquals(AuthorNavigationType.AUTHORS, result.type());
        assertFalse(result.multiColumn());
    }

    /** Без префикса авторов на ступени нет — колонок не будет, что бы ни говорил их пустой список */
    @Test
    void firstCharsPageHasNoColumns() {
        AuthorNavigationResult result = authorService.getNavigationResult("", AuthorFilter.ALL);

        assertEquals(AuthorNavigationType.FIRST_CHARS, result.type());
        assertFalse(result.multiColumn());
    }

    @Test
    void blankPrefixAsksNothing() {
        assertTrue(authorService.getAuthorsByPrefix("  ").isEmpty());
        assertTrue(authorService.getPrefixes(null, 3).isEmpty());
        verifyNoInteractions(authorRepository);
    }

    private static List<AuthorSummary> authors(int count) {
        List<AuthorSummary> authors = new ArrayList<>();
        IntStream.range(0, count).forEach(i -> authors.add(summary(i, "АВТОР " + i)));
        return authors;
    }

    private static AuthorSummary summary(long id, String fullName) {
        return new AuthorSummary() {
            @Override
            public Long getId() {
                return id;
            }

            @Override
            public String getFullName() {
                return fullName;
            }

            @Override
            public Number getBookCount() {
                return 1L;
            }
        };
    }
}
