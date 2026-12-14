package ru.rs.jopds.users.page;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ru.rs.jopds.users.PasswordPolicy;

/**
 * Форма смены пароля. Подтверждение сверяется с новым паролем в контроллере
 */
public record ChangePasswordForm(
        @NotNull(message = "Введите старый пароль")
        String oldPassword,

        @NotNull(message = "Введите новый пароль")
        @Size(min = PasswordPolicy.MIN_LENGTH, message = PasswordPolicy.MESSAGE)
        String newPassword,

        String confirmPassword) {
}
