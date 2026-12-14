package ru.rs.jopds.users.page;

import jakarta.validation.constraints.NotNull;

/**
 * Форма смены роли пользователя в списке страницы администрирования
 */
public record RoleForm(
        @NotNull(message = "Выберите роль")
        Long roleId) {
}
