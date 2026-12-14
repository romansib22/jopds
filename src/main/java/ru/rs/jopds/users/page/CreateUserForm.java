package ru.rs.jopds.users.page;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import ru.rs.jopds.users.PasswordPolicy;

/**
 * Форма создания пользователя на странице администрирования
 */
public record CreateUserForm(
        @NotBlank(message = "Введите логин")
        @Size(max = 100, message = "Логин — не длиннее 100 символов")
        String login,

        @NotNull(message = "Введите пароль")
        @Size(min = PasswordPolicy.MIN_LENGTH, message = PasswordPolicy.MESSAGE)
        String password,

        @NotNull(message = "Выберите роль")
        Long roleId,

        @Size(max = 500, message = "Описание — не длиннее 500 символов")
        String description) {
}
