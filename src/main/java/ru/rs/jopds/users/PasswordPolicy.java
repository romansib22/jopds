package ru.rs.jopds.users;

/**
 * Требования к паролю — в одном месте: для проверки в сервисе, для формы и для подсказки на странице
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 8;

    public static final String MESSAGE = "Пароль должен содержать не менее " + MIN_LENGTH + " символов";

    private PasswordPolicy() {
    }

    /** Пароль подходит под политику */
    public static boolean isStrongEnough(String password) {
        return password != null && password.length() >= MIN_LENGTH;
    }
}
