package ru.rs.jopds.catalog.page;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;
import ru.rs.jopds.catalog.FavoriteAuthorService;

import java.util.Set;

/**
 * ID избранных авторов вошедшего пользователя — для отметок в списках авторов
 * на главной странице и в разделе авторов
 */
@ControllerAdvice(assignableTypes = {HomePageController.class, AuthorsController.class})
@RequiredArgsConstructor
public class FavoriteAuthorsModelAdvice {

    private final FavoriteAuthorService favoriteAuthorService;

    @ModelAttribute("favoriteAuthorIds")
    public Set<Long> favoriteAuthorIds(Authentication authentication) {
        String username = authentication == null ? null : authentication.getName();
        return favoriteAuthorService.getFavoriteAuthorIds(username);
    }
}
