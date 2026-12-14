package ru.rs.jopds.users.page;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import ru.rs.jopds.users.PasswordPolicy;
import ru.rs.jopds.users.UserService;

/**
 * Контроллер смены пароля. Ошибка — сообщение на той же странице
 */
@Controller
@RequestMapping("/settings/change-password")
@RequiredArgsConstructor
public class PasswordController {

    private final UserService userService;

    /**
     * Страница смены пароля
     */
    @GetMapping
    public String changePasswordPage(Model model) {
        model.addAttribute("passwordMinLength", PasswordPolicy.MIN_LENGTH);
        return "change-password";
    }

    /**
     * Обработка смены пароля
     */
    @PostMapping
    public String changePassword(@Valid @ModelAttribute ChangePasswordForm form, Authentication authentication, Model model) {
        if (!form.newPassword().equals(form.confirmPassword())) {
            return withError(model, "Новый пароль и подтверждение не совпадают");
        }
        try {
            userService.changePassword(authentication.getName(), form.oldPassword(), form.newPassword());
            return "redirect:/settings?success=password_changed";
        } catch (IllegalArgumentException e) {
            return withError(model, e.getMessage());
        }
    }

    /** Форма не прошла проверку: недлинный или отсутствующий пароль — сообщение на той же странице */
    @ExceptionHandler(BindException.class)
    public String invalidForm(BindException e, Model model) {
        return withError(model, e.getBindingResult().getAllErrors().get(0).getDefaultMessage());
    }

    private static String withError(Model model, String error) {
        model.addAttribute("error", error);
        return "change-password";
    }
}
