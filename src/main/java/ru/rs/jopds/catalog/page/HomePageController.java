package ru.rs.jopds.catalog.page;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import ru.rs.jopds.catalog.ScanResultService;
import ru.rs.jopds.catalog.ScanResultService.CatalogSummary;
import ru.rs.jopds.catalog.SearchService;
import ru.rs.jopds.catalog.SearchType;

/**
 * Главная страница. Один адрес — четыре вида, по параметрам ({@link SearchForm}):
 * без параметров — форма поиска; {@code query} + {@code searchType} — результаты поиска;
 * {@code authorId} — книги автора; {@code seriesAuthorId} + {@code seriesName} — серия автора
 */
@Controller
@RequiredArgsConstructor
public class HomePageController {

    /** Тип поиска, когда параметр searchType не задан */
    private static final String AUTHOR_SEARCH = "author";

    private final ScanResultService scanResultService;
    private final SearchService searchService;

    /** Списки книг — постранично; номер страницы приходит параметром page (без него — первая) */
    @GetMapping("/")
    public String index(@ModelAttribute SearchForm form, Pageable page, Authentication authentication, Model model) {
        String username = authentication.getName();
        String searchType = form.searchType() != null ? form.searchType() : AUTHOR_SEARCH;

        CatalogSummary summary = scanResultService.getSummary();
        model.addAttribute("bookCount", summary.bookCount());
        model.addAttribute("scanDate", summary.scanDate());
        model.addAttribute("searchType", searchType);
        model.addAttribute("fuzzySearch", form.isFuzzySearch());

        if (form.seriesAuthorId() != null && form.seriesName() != null && !form.seriesName().isBlank()) {
            return seriesOfAuthor(form, username, page, model);
        }
        if (form.authorId() != null) {
            return booksOfAuthor(form, searchType, username, page, model);
        }
        if (form.query() != null && !form.query().isBlank()) {
            search(form.query(), searchType, form.isFuzzySearch(), username, page, model);
        }
        return "index";
    }

    /** Одна серия автора; параметры от страницы новинок держат кнопку «Назад» к ним */
    private String seriesOfAuthor(SearchForm form, String username, Pageable page, Model model) {
        model.addAttribute("searchResults",
                searchService.booksOfAuthorSeries(form.seriesAuthorId(), form.seriesName(), username, page));
        model.addAttribute("authorId", form.seriesAuthorId());
        model.addAttribute("seriesName", form.seriesName());
        model.addAttribute("isSeriesView", true);
        if (form.isFromNewBooks()) {
            model.addAttribute("fromNewBooks", true);
            model.addAttribute("newBooksDate", form.newBooksDate());
        }
        return "index";
    }

    /** Книги автора: из раздела авторов и из результатов поиска сюда ведут свои кнопки «Назад» */
    private String booksOfAuthor(SearchForm form, String searchType, String username, Pageable page, Model model) {
        model.addAttribute("searchResults", searchService.booksOfAuthor(form.authorId(), username, page));
        model.addAttribute("authorId", form.authorId());
        if (form.isFromAuthors()) {
            model.addAttribute("fromAuthors", true);
            model.addAttribute("authorsPrefix", form.authorsPrefix());
        }
        if (form.query() != null && !form.query().isBlank()) {
            model.addAttribute("backToSearchQuery", form.query());
            model.addAttribute("backToSearchType", searchType);
            model.addAttribute("backToFuzzySearch", form.isFuzzySearch());
            model.addAttribute("showBackToSearch", true);
        }
        return "index";
    }

    /** Поиск: по автору — список авторов, по названию и серии — список книг */
    private void search(String query, String searchType, boolean fuzzySearch, String username, Pageable page,
                        Model model) {
        if (AUTHOR_SEARCH.equals(searchType)) {
            model.addAttribute("searchAuthors", searchService.searchAuthors(query.trim(), fuzzySearch));
        } else {
            model.addAttribute("searchResults",
                    searchService.searchBooks(query.trim(), SearchType.fromRequest(searchType), username, fuzzySearch,
                            page));
        }
        model.addAttribute("searchQuery", query);
    }
}
