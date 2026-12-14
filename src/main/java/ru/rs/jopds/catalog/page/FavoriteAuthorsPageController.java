package ru.rs.jopds.catalog.page;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import ru.rs.jopds.catalog.FavoriteAuthorService;

@Controller
@RequiredArgsConstructor
public class FavoriteAuthorsPageController {

    private final FavoriteAuthorService favoriteAuthorService;

    /** Список избранных авторов пользователя */
    @GetMapping("/favorite-authors")
    public String favoriteAuthors(Authentication authentication, Model model) {
        model.addAttribute("favoriteAuthors", favoriteAuthorService.getFavoriteAuthors(authentication.getName()));
        return "favorite-authors";
    }
}
