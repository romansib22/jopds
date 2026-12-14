package ru.rs.jopds.catalog;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuthorFilterTest {

    /** Буква попадает ровно в один из фильтров, кроме «Все» */
    @Test
    void letterIsSortedIntoItsFilter() {
        assertEquals(AuthorFilter.RUSSIAN, filterFor("Б"));
        assertEquals(AuthorFilter.RUSSIAN, filterFor("ю"));
        assertEquals(AuthorFilter.ENGLISH, filterFor("A"));
        assertEquals(AuthorFilter.ENGLISH, filterFor("z"));
        assertEquals(AuthorFilter.SYMBOLS, filterFor("9"));
        assertEquals(AuthorFilter.SYMBOLS, filterFor("#"));
        // Буква вне русского и английского алфавитов — «Другие»
        assertEquals(AuthorFilter.OTHER, filterFor("É"));
        assertEquals(AuthorFilter.OTHER, filterFor("ä"));
    }

    @Test
    void allPassesEmptyLetterAndOthersDropIt() {
        assertTrue(AuthorFilter.ALL.matches(null));
        assertTrue(AuthorFilter.ALL.matches(""));
        for (AuthorFilter filter : List.of(AuthorFilter.RUSSIAN, AuthorFilter.ENGLISH,
                AuthorFilter.SYMBOLS, AuthorFilter.OTHER)) {
            assertFalse(filter.matches(null), filter.name());
            assertFalse(filter.matches(""), filter.name());
        }
    }

    /** Значение формы — имя константы; отсутствующее и неизвестное значение — «Все» */
    @Test
    void requestValueIsFilterName() {
        assertEquals(AuthorFilter.RUSSIAN, AuthorFilter.fromRequest("RUSSIAN"));
        assertEquals(AuthorFilter.SYMBOLS, AuthorFilter.fromRequest("SYMBOLS"));
        assertEquals(AuthorFilter.ALL, AuthorFilter.fromRequest("ALL"));
        assertEquals(AuthorFilter.ALL, AuthorFilter.fromRequest(null));
        assertEquals(AuthorFilter.ALL, AuthorFilter.fromRequest(""));
        assertEquals(AuthorFilter.ALL, AuthorFilter.fromRequest("russian"));
        assertEquals(AuthorFilter.ALL, AuthorFilter.fromRequest("unknown"));
    }

    private static AuthorFilter filterFor(String letter) {
        List<AuthorFilter> matching = Stream.of(AuthorFilter.RUSSIAN, AuthorFilter.ENGLISH,
                        AuthorFilter.SYMBOLS, AuthorFilter.OTHER)
                .filter(filter -> filter.matches(letter))
                .toList();
        assertEquals(1, matching.size(), "буква «" + letter + "»");
        return matching.get(0);
    }
}
