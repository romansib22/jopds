package ru.rs.jopds.catalog;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import ru.rs.jopds.catalog.BookAuthorRepository.AuthorSummary;

import java.util.List;

/**
 * Навигация по алфавиту авторов: первые символы → префиксы → авторы.
 */
@Service
@RequiredArgsConstructor
public class AuthorService {

    /**
     * Столько авторов помещается в одноколоночный список. На коротком префиксе авторов
     * не больше этого числа — показываем список, иначе следующую ступень префиксов
     */
    public static final int AUTHORS_PER_COLUMN = 20;
    /** С такого префикса авторы показываются всегда, сколько бы их ни было */
    private static final int MIN_DIRECT_PREFIX_LENGTH = 4;

    private final BookAuthorRepository authorRepository;

    /**
     * Первые символы full_name всех авторов
     */
    public List<String> getFirstChars() {
        return authorRepository.getFirstChars();
    }

    /**
     * Оставляет первые символы, подходящие под фильтр
     */
    public List<String> filterFirstChars(List<String> chars, AuthorFilter filter) {
        return chars.stream()
                .filter(filter::matches)
                .toList();
    }

    /**
     * Авторы, чьё полное имя начинается с префикса, по алфавиту
     */
    public List<AuthorRef> getAuthorsByPrefix(String prefix) {
        if (prefix == null || prefix.isBlank()) {
            return List.of();
        }
        return authorRepository.findByFullNamePrefix(prefix.trim().toUpperCase()).stream()
                .map(AuthorSummary::toAuthorRef)
                .toList();
    }

    /**
     * Префиксы следующей длины для указанного базового префикса
     */
    public List<String> getPrefixes(String basePrefix, int length) {
        if (basePrefix == null || basePrefix.isBlank()) {
            return List.of();
        }
        return authorRepository.findPrefixes(basePrefix.trim().toUpperCase(), length);
    }

    /**
     * Одна ступень навигации. Без префикса — первые символы; дальше авторы показываются
     * сразу, если префикс уже длинный или авторов на ступени немного, — иначе следующий
     * уровень префиксов
     */
    public AuthorNavigationResult getNavigationResult(String prefix, AuthorFilter filter) {
        if (prefix == null || prefix.isBlank()) {
            return AuthorNavigationResult.firstChars(filterFirstChars(getFirstChars(), filter));
        }

        String normalizedPrefix = prefix.trim().toUpperCase();
        List<AuthorRef> authors = getAuthorsByPrefix(normalizedPrefix);
        if (normalizedPrefix.length() >= MIN_DIRECT_PREFIX_LENGTH || authors.size() <= AUTHORS_PER_COLUMN) {
            return AuthorNavigationResult.authors(authors, normalizedPrefix);
        }
        return AuthorNavigationResult.prefixes(getPrefixes(normalizedPrefix, normalizedPrefix.length() + 1), normalizedPrefix);
    }

    /**
     * Одна ступень навигации по алфавиту авторов.
     *
     * @param type          что показывается на ступени
     * @param items         первые символы или префиксы ({@link AuthorNavigationType#FIRST_CHARS}
     *                      и {@link AuthorNavigationType#PREFIXES})
     * @param authors       авторы ({@link AuthorNavigationType#AUTHORS})
     * @param currentPrefix префикс ступени; null на первой странице — идти «назад» некуда
     */
    public record AuthorNavigationResult(AuthorNavigationType type, List<String> items, List<AuthorRef> authors,
                                         String currentPrefix) {

        static AuthorNavigationResult firstChars(List<String> chars) {
            return new AuthorNavigationResult(AuthorNavigationType.FIRST_CHARS, chars, List.of(), null);
        }

        static AuthorNavigationResult prefixes(List<String> prefixes, String currentPrefix) {
            return new AuthorNavigationResult(AuthorNavigationType.PREFIXES, prefixes, List.of(), currentPrefix);
        }

        static AuthorNavigationResult authors(List<AuthorRef> authors, String currentPrefix) {
            return new AuthorNavigationResult(AuthorNavigationType.AUTHORS, List.of(), authors, currentPrefix);
        }

        /** Список авторов длиннее одной колонки — выводится в несколько */
        public boolean multiColumn() {
            return authors.size() > AUTHORS_PER_COLUMN;
        }
    }

    /**
     * Что показывается на ступени навигации по алфавиту
     */
    public enum AuthorNavigationType {
        /** Первые символы имён */
        FIRST_CHARS,
        /** Префиксы следующей длины */
        PREFIXES,
        /** Авторы */
        AUTHORS
    }
}
