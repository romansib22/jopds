package ru.rs.jopds.catalog.api;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.rs.jopds.catalog.FavoriteAuthorService;

/**
 * REST API избранного. Оба ответа одинаковы по форме — скрипту страницы нужно только
 * одно: состояние автора в избранном
 */
@RestController
@RequestMapping("/api/favorite-authors")
@RequiredArgsConstructor
public class FavoriteAuthorRestController {

    private final FavoriteAuthorService favoriteAuthorService;

    /** Переключает автора в избранном и возвращает новое состояние */
    @PostMapping("/toggle-by-id")
    public FavoriteState toggleById(@RequestBody ToggleFavoriteRequest request, Authentication authentication) {
        boolean isFavorite = favoriteAuthorService.toggleFavoriteByAuthorId(
                authentication.getName(), request.bookAuthorId(), request.fullName());
        return new FavoriteState(isFavorite);
    }

    /** Состояние автора в избранном */
    @GetMapping("/check-by-id")
    public FavoriteState checkById(@RequestParam long bookAuthorId, Authentication authentication) {
        return new FavoriteState(favoriteAuthorService.isFavoriteByAuthorId(authentication.getName(), bookAuthorId));
    }

    public record FavoriteState(@JsonProperty("isFavorite") boolean isFavorite) {
    }

    /** Запрос переключения: ID автора и его полное имя — запасается в избранное, пока автора нет в каталоге */
    public record ToggleFavoriteRequest(Long bookAuthorId, String fullName) {
    }
}
