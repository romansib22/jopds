package ru.rs.jopds.catalog.page;

import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import ru.rs.jopds.catalog.AuthorFilter;
import ru.rs.jopds.catalog.AuthorService;
import ru.rs.jopds.catalog.AuthorService.AuthorNavigationResult;

/**
 * Страница авторов: навигация по алфавиту от первых символов до списков авторов
 */
@Controller
@RequiredArgsConstructor
public class AuthorsController {

    private static final String SESSION_FILTER_KEY = "authorsFilterType";

    private final AuthorService authorService;

    @GetMapping("/authors")
    public String authors(@RequestParam(required = false) String prefix, HttpSession session, Model model) {
        // Фильтр алфавита живёт в сессии, пока пользователь его не сменит
        AuthorFilter filter = session.getAttribute(SESSION_FILTER_KEY) instanceof AuthorFilter stored
                ? stored : AuthorFilter.ALL;
        model.addAttribute("currentFilter", filter.name());

        AuthorNavigationResult result = authorService.getNavigationResult(prefix, filter);
        model.addAttribute("navigationResult", result);
        model.addAttribute("navType", result.type().name());
        model.addAttribute("backPrefix", backPrefix(result.currentPrefix()));
        return "authors";
    }

    @PostMapping("/authors/filter")
    public String filterAuthors(@RequestParam String filterType, HttpSession session) {
        session.setAttribute(SESSION_FILTER_KEY, AuthorFilter.fromRequest(filterType));
        return "redirect:/authors";
    }

    /** Префикс ступени уровнем выше; null — назад некуда, это первая ступень */
    private static String backPrefix(String currentPrefix) {
        return currentPrefix == null || currentPrefix.length() <= 1
                ? null : currentPrefix.substring(0, currentPrefix.length() - 1);
    }
}
