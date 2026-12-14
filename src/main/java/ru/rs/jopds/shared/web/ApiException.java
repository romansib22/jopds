package ru.rs.jopds.shared.web;

import org.springframework.http.HttpStatus;

/**
 * Отказ REST API, который контроллер описывает сам: код ответа и текст для скрипта страницы.
 * Ответ собирает {@link GlobalExceptionHandler}
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;

    public ApiException(HttpStatus status, String message) {
        super(message);
        this.status = status;
    }

    public static ApiException notFound(String message) {
        return new ApiException(HttpStatus.NOT_FOUND, message);
    }

    public HttpStatus getStatus() {
        return status;
    }
}
