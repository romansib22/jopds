package ru.rs.jopds.catalog.page;

/**
 * Параметры адреса главной страницы — как их хранят закладки и строят ссылки страниц.
 * Имена компонентов совпадают с именами параметров.
 *
 * Флажки приходят только установленными: неотмеченный чекбокс браузер не отправляет,
 * поэтому у них null = «нет» (в примитив такой параметр не связывается)
 */
public record SearchForm(
        String query,
        String searchType,
        Boolean fuzzySearch,
        Long authorId,
        Long seriesAuthorId,
        String seriesName,
        Boolean fromAuthors,
        String authorsPrefix,
        Boolean fromNewBooks,
        String newBooksDate) {

    /** Нестрогий поиск включён */
    public boolean isFuzzySearch() {
        return Boolean.TRUE.equals(fuzzySearch);
    }

    /** Переход из раздела авторов — показать кнопку «Назад к авторам» */
    public boolean isFromAuthors() {
        return Boolean.TRUE.equals(fromAuthors);
    }

    /** Переход со страницы новинок — показать кнопку «Назад» к ним */
    public boolean isFromNewBooks() {
        return Boolean.TRUE.equals(fromNewBooks);
    }
}
