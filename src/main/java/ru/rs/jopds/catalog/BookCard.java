package ru.rs.jopds.catalog;

import java.time.LocalDate;
import java.util.List;

/**
 * Карточка книги в списках каталога: поиск, книги автора, новинки.
 *
 * @param id          ID книги
 * @param title       название
 * @param authors     авторы в порядке строки INPX
 * @param series      название серии
 * @param seriesNumber номер в серии
 * @param genres       жанры — названия из справочника; кода нет в справочнике — сам код
 * @param language     язык книги
 * @param format       формат файла (fb2, epub, pdf и т.д.)
 * @param fileSize     размер файла в байтах
 * @param date         дата добавления
 */
public record BookCard(
        Long id,
        String title,
        List<AuthorRef> authors,
        String series,
        Integer seriesNumber,
        List<String> genres,
        String language,
        String format,
        Long fileSize,
        LocalDate date) {
}
