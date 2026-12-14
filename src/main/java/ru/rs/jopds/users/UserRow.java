package ru.rs.jopds.users;

/**
 * Строка списка пользователей на странице администрирования: всё, что показывает таблица,
 * и ничего лишнего — без хеша пароля
 */
public record UserRow(String login, Long roleId, String roleName, String description, boolean active) {
}
