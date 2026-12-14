package ru.rs.jopds.catalog;

import ru.rs.jopds.users.UserSettings;

import java.util.ArrayList;
import java.util.List;

/**
 * Языки книг, которые остаются в списках каталога, — по настройкам пользователя
 * («Русский», «Английский», «Другие языки»).
 *
 * Фильтр выполняется в SQL вместе со списком ({@link BookRepository}): иначе
 * счётчик страниц считает и книги, которые отсеются после запроса
 */
public record LanguageFilter(boolean russian, boolean english, boolean other) {

    /** Группы языков — значения выражения {@link BookRepository#SQL_LANGUAGE_GROUP} */
    public static final String RUSSIAN = "ru";
    public static final String ENGLISH = "en";
    public static final String OTHER = "other";
    /** Все языки выключены: не совпадает ни с одной группой, список пуст */
    private static final String NOTHING = "none";

    /** Все языки включены */
    public static LanguageFilter all() {
        return new LanguageFilter(true, true, true);
    }

    /** По сохранённым настройкам; записи настроек нет — все языки включены */
    public static LanguageFilter of(UserSettings settings) {
        if (settings == null) {
            return all();
        }
        return new LanguageFilter(enabled(settings.getSearchRussian()), enabled(settings.getSearchEnglish()),
                enabled(settings.getSearchOtherLanguages()));
    }

    /** NULL в колонке настроек — флаг не включён: так же, как показывает страница (чекбокс снят) */
    private static boolean enabled(Boolean flag) {
        return flag != null && flag;
    }

    /**
     * Группы языков, которые остаются в списке, — параметр запросов списка книг.
     * Пустого списка запрос не понимает, поэтому когда всё выключено, в нём одна
     * группа, которой нет ни у одной книги
     */
    public List<String> groups() {
        List<String> groups = new ArrayList<>(3);
        if (russian) {
            groups.add(RUSSIAN);
        }
        if (english) {
            groups.add(ENGLISH);
        }
        if (other) {
            groups.add(OTHER);
        }
        return groups.isEmpty() ? List.of(NOTHING) : List.copyOf(groups);
    }
}
