package ru.rs.jopds.shared.web;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Вошедший пользователь — в модели каждой страницы: {@code username} и {@code isAdmin}.
 * Роль берётся из аутентификации, без запроса к базе. У анонимного username = null
 */
@ControllerAdvice
public class CurrentUserAdvice {

    private static final String ADMIN_AUTHORITY = "ROLE_ADMIN";

    @ModelAttribute("username")
    public String username(Authentication authentication) {
        return authentication == null ? null : authentication.getName();
    }

    @ModelAttribute("isAdmin")
    public boolean isAdmin(Authentication authentication) {
        return authentication != null && authentication.getAuthorities().stream()
                .anyMatch(authority -> ADMIN_AUTHORITY.equals(authority.getAuthority()));
    }
}
