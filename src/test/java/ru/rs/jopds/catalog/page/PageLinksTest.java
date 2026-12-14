package ru.rs.jopds.catalog.page;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Адреса страниц постраничного списка: меняется только номер страницы,
 * остальные параметры запроса переносятся как есть
 */
class PageLinksTest {

    @Test
    void otherParametersAreKeptInTheirOrder() {
        PageLinks links = new PageLinks("/", "query=tolstoy&searchType=title&fuzzySearch=true&page=7");

        assertEquals("/?query=tolstoy&searchType=title&fuzzySearch=true&page=3", links.forPage(3));
    }

    /** Адрес страницы — путь открытой страницы с контекстным путём приложения */
    @Test
    void pathOfTheOpenPageIsKept() {
        assertEquals("/jopds/new-books?date=2000-01-01&page=2",
                new PageLinks("/jopds/new-books", "date=2000-01-01").forPage(2));
    }

    @Test
    void onlyExactPageParameterIsReplaced() {
        assertEquals("/?pageSize=10&page=0", new PageLinks("/", "page=2&pageSize=10").forPage(0));
        assertEquals("/?page=5", new PageLinks("/", "page=2").forPage(5));
    }

    @Test
    void withoutQueryString() {
        assertEquals("/?page=1", new PageLinks("/", null).forPage(1));
        assertEquals("/?page=1", new PageLinks("/", "").forPage(1));
        assertEquals("/?page=1", new PageLinks("/", "  ").forPage(1));
        assertEquals("/?page=1", new PageLinks(null, null).forPage(1));
    }

    /** Значения переносятся в том же виде, как пришли: закодированные — закодированными */
    @Test
    void parameterValuesAreNotDecodedBack() {
        PageLinks links = new PageLinks("/", "query=%D1%82%D0%BE%D0%BB%D1%81%D1%82%D0%BE%D0%B9&page=0");

        assertEquals("/?query=%D1%82%D0%BE%D0%BB%D1%81%D1%82%D0%BE%D0%B9&page=2", links.forPage(2));
    }
}
