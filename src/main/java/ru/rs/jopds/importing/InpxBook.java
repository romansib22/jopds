package ru.rs.jopds.importing;

import lombok.Builder;

import java.time.LocalDate;
import java.util.List;

/**
 * Книга, прочитанная из строки INPX-файла, — до записи в каталог ({@link BooksToSave}).
 *
 * @param title          название книги
 * @param authorsString  строка авторов для карточки: «Фамилия Имя Отчество, Фамилия Имя Отчество»
 * @param authors        авторы книги
 * @param series         название серии
 * @param seriesNumber   номер в серии
 * @param genres         коды жанров
 * @param language       язык книги
 * @param format         формат файла (fb2, epub, pdf и т.д.)
 * @param fileSize       размер файла в байтах
 * @param date           дата добавления
 * @param filePath       путь к файлу внутри архива
 * @param additionalInfo дополнительная информация
 * @param archivePath    имя архива с книгой
 */
@Builder
public record InpxBook(
        String title,
        String authorsString,
        List<BookAuthor> authors,
        String series,
        Integer seriesNumber,
        List<String> genres,
        String language,
        String format,
        Long fileSize,
        LocalDate date,
        String filePath,
        String additionalInfo,
        String archivePath) {
}
