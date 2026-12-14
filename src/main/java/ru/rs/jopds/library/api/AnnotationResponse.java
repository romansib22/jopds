package ru.rs.jopds.library.api;

import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Ответ с аннотацией книги. Поле всегда одно: аннотация, сообщение об отсутствии или текст ошибки
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AnnotationResponse(String annotation, String message, String error) {

    public static AnnotationResponse annotation(String text) {
        return new AnnotationResponse(text, null, null);
    }

    public static AnnotationResponse message(String text) {
        return new AnnotationResponse(null, text, null);
    }
}
