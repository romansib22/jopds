package ru.rs.jopds.importing;

import ru.rs.jopds.catalog.BookAuthorEntity;
import ru.rs.jopds.catalog.BookEntity;
import ru.rs.jopds.catalog.BookToAuthor;
import ru.rs.jopds.catalog.BookToGenre;

import java.util.List;

/**
 * Записи одного батча каталога — по списку на каждую staging-таблицу.
 * Новые авторы попадают в список один раз за импорт, даже если встретились в нескольких книгах.
 */
public record BooksToSave(List<BookEntity> books,
                          List<BookAuthorEntity> newAuthors,
                          List<BookToAuthor> bookToAuthors,
                          List<BookToGenre> bookToGenres) {
}
