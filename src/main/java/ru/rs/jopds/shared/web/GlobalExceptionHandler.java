package ru.rs.jopds.shared.web;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.TypeMismatchException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindException;
import org.springframework.web.ErrorResponse;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.Map;

/**
 * Единый ответ об ошибке для REST API — {@code {"error": "текст"}}, какой бы эндпоинт
 * ни отказал и по какой бы причине. Страницам (MVC) совет не мешает.
 *
 * Ошибка вне контроллеров (нет такого адреса, статический файл) сюда не попадает —
 * её разбирает стандартная страница ошибки.
 */
@Slf4j
@RestControllerAdvice(annotations = RestController.class)
public class GlobalExceptionHandler {

    /** Ошибка, которой контроллер сам описал отказ: код и текст — из исключения */
    @ExceptionHandler(ApiException.class)
    public ResponseEntity<Map<String, String>> apiException(ApiException e) {
        return error(e.getStatus(), e.getMessage());
    }

    /**
     * Некорректный запрос: параметр не того типа или отсутствует, тело не разбирается,
     * форма или тело не прошли проверку. Стандартные ошибки запроса отвечают своим кодом
     */
    @ExceptionHandler({BindException.class, TypeMismatchException.class, ServletRequestBindingException.class,
            HttpMessageNotReadableException.class, ErrorResponseException.class})
    public ResponseEntity<Map<String, String>> invalidRequest(Exception e) {
        HttpStatusCode status = e instanceof ErrorResponse response ? response.getStatusCode() : HttpStatus.BAD_REQUEST;
        return error(status, "Некорректный запрос");
    }

    /**
     * Непредвиденная ошибка. Текст исключения наружу не уходит — в нём может оказаться
     * устройство базы данных или путь на диске; подробности — в журнале
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<Map<String, String>> unexpected(Exception e) throws Exception {
        if (e instanceof AccessDeniedException || e instanceof AuthenticationException) {
            // Отказ в доступе разбирает Spring Security: его ответ — 403 или 401, а не 500
            throw e;
        }
        log.error("Необработанная ошибка REST API", e);
        return error(HttpStatus.INTERNAL_SERVER_ERROR, "Внутренняя ошибка сервера");
    }

    private static ResponseEntity<Map<String, String>> error(HttpStatusCode status, String message) {
        return ResponseEntity.status(status).body(Map.of("error", message));
    }
}
