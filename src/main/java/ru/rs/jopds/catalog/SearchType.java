package ru.rs.jopds.catalog;

/**
 * Что ищет строка запроса на главной странице — значение параметра {@code searchType}
 */
public enum SearchType {
    AUTHOR,
    TITLE,
    SERIES;

    /**
     * Параметр страницы без изменений: отсутствующий — «по автору», неизвестное
     * значение — «по названию» (так страница себя вела всегда)
     */
    public static SearchType fromRequest(String searchType) {
        if (searchType == null || "author".equals(searchType)) {
            return AUTHOR;
        }
        return "series".equals(searchType) ? SERIES : TITLE;
    }
}
