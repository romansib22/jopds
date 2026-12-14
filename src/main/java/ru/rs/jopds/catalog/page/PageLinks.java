package ru.rs.jopds.catalog.page;

/**
 * Адреса страниц постраничного списка. Параметры запроса — те же, что у открытой
 * страницы (поиск, автор, дата новинок); меняется только номер страницы
 * (параметр {@code page}, с нуля)
 *
 * @param path адрес открытой страницы — путь вместе с контекстным путём приложения
 */
public record PageLinks(String path, String queryString) {

    public static final String PAGE_PARAMETER = "page";

    /** Адрес страницы списка: полный, как у ссылок {@code @{...}} в шаблонах */
    public String forPage(int pageIndex) {
        StringBuilder url = new StringBuilder(path == null || path.isBlank() ? "/" : path).append('?');
        if (queryString != null && !queryString.isBlank()) {
            for (String parameter : queryString.split("&")) {
                if (!parameter.startsWith(PAGE_PARAMETER + "=")) {
                    url.append(parameter).append('&');
                }
            }
        }
        return url.append(PAGE_PARAMETER).append('=').append(pageIndex).toString();
    }
}
