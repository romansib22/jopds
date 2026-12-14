package ru.rs.jopds.importing;

import lombok.Builder;

/**
 * Автор книги, прочитанный из строки INPX-файла.
 *
 * @param lastName   фамилия
 * @param firstName  имя
 * @param middleName отчество
 * @param fullName   полное имя: «Фамилия Имя Отчество»
 */
@Builder
public record BookAuthor(String lastName, String firstName, String middleName, String fullName) {
}
