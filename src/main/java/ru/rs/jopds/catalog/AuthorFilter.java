package ru.rs.jopds.catalog;

/**
 * Фильтр алфавита на странице авторов: буквы какого алфавита показывать.
 * Имена констант — значения формы фильтра (templates/authors.html)
 */
public enum AuthorFilter {
    ALL,
    RUSSIAN,
    ENGLISH,
    OTHER,
    SYMBOLS;

    /**
     * Подходит ли автор, чьё полное имя начинается с firstLetter
     */
    public boolean matches(String firstLetter) {
        if (firstLetter == null || firstLetter.isEmpty()) {
            return this == ALL;
        }
        char letter = firstLetter.charAt(0);
        boolean cyrillic = (letter >= 'А' && letter <= 'Я') || (letter >= 'а' && letter <= 'я');
        boolean latin = (letter >= 'A' && letter <= 'Z') || (letter >= 'a' && letter <= 'z');
        return switch (this) {
            case ALL -> true;
            case RUSSIAN -> cyrillic;
            case ENGLISH -> latin;
            case SYMBOLS -> (letter >= '0' && letter <= '9') || !Character.isLetter(letter);
            case OTHER -> Character.isLetter(letter) && !cyrillic && !latin;
        };
    }

    /**
     * Фильтр по значению, пришедшему из формы; отсутствующее или неизвестное значение — «Все»
     */
    public static AuthorFilter fromRequest(String value) {
        for (AuthorFilter filter : values()) {
            if (filter.name().equals(value)) {
                return filter;
            }
        }
        return ALL;
    }
}
