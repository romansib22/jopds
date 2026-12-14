package ru.rs.jopds.catalog.page;

import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import ru.rs.jopds.catalog.SearchService;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/**
 * Новинки избранных авторов: книги, добавленные не раньше выбранной даты
 */
@Controller
@RequiredArgsConstructor
public class NewBooksController {

    /** Насколько дней назад смотреть, если дата не задана */
    private static final int DEFAULT_PERIOD_DAYS = 30;

    private final SearchService searchService;

    /**
     * Книги показываются, только если дата задана; без неё — форма с датой по умолчанию.
     * Список — постранично; номер страницы приходит параметром page (без него — первая)
     */
    @GetMapping("/new-books")
    public String newBooks(@RequestParam(required = false) String date, Pageable page, Authentication authentication,
                           Model model) {
        LocalDate searchDate = date == null || date.isBlank() ? defaultDate() : parseDate(date);

        model.addAttribute("searchDate", searchDate);
        model.addAttribute("searchDateStr", searchDate.format(DateTimeFormatter.ISO_LOCAL_DATE));
        if (date != null && !date.isBlank()) {
            model.addAttribute("searchResults",
                    searchService.newBooksOfFavoriteAuthors(authentication.getName(), searchDate, page));
        }
        return "new-books";
    }

    /** Неразборная дата — как незаданная, чтобы страница не падала на любом значении параметра */
    private static LocalDate parseDate(String date) {
        try {
            return LocalDate.parse(date.trim(), DateTimeFormatter.ISO_LOCAL_DATE);
        } catch (DateTimeParseException e) {
            return defaultDate();
        }
    }

    private static LocalDate defaultDate() {
        return LocalDate.now().minusDays(DEFAULT_PERIOD_DAYS);
    }
}
