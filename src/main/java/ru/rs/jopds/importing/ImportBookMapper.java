package ru.rs.jopds.importing;

import ru.rs.jopds.catalog.BookAuthorEntity;
import ru.rs.jopds.catalog.BookEntity;
import ru.rs.jopds.catalog.BookToAuthor;
import ru.rs.jopds.catalog.BookToGenre;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Книги, прочитанные из INPX ({@link InpxBook}), → записи staging-таблиц ({@link BooksToSave}).
 * Без состояния и без зависимостей: всё, что накапливается между батчами
 * (ID, авторы), живёт в {@link ImportContext}.
 */
public class ImportBookMapper {

    /**
     * Преобразует батч книг в записи для вставки.
     * Все батчи одного импорта должны проходить через один и тот же ImportContext —
     * тогда ID и дедупликация авторов сквозные между батчами.
     */
    public BooksToSave map(List<InpxBook> books, ImportContext context) {
        List<BookEntity> bookRows = new ArrayList<>(books.size());
        List<BookAuthorEntity> newAuthors = new ArrayList<>();
        List<BookToAuthor> bookToAuthors = new ArrayList<>();
        List<BookToGenre> bookToGenres = new ArrayList<>();
        for (InpxBook book : books) {
            long bookId = context.nextBookId();
            bookRows.add(toBookRow(book, bookId, context.getGenreNames()));
            // Один и тот же автор может повторяться в строке книги — связь с ним нужна одна
            Set<Long> bookAuthorIds = new LinkedHashSet<>();
            for (BookAuthor author : book.authors()) {
                long authorId = authorId(author, context, newAuthors);
                if (bookAuthorIds.add(authorId)) {
                    bookToAuthors.add(BookToAuthor.builder().bookId(bookId).authorId(authorId).build());
                }
            }
            // Связь заводится с каждым жанром строки. Кода нет в справочнике — связь всё равно
            // нужна: на карточке такой жанр остаётся кодом, а не пропадает
            for (String genre : book.genres()) {
                bookToGenres.add(BookToGenre.builder().bookId(bookId).genreId(genre).build());
            }
        }
        return new BooksToSave(bookRows, newAuthors, bookToAuthors, bookToGenres);
    }

    /** На карточке книги жанры показываются названиями; кода нет в справочнике — остаётся кодом */
    private static BookEntity toBookRow(InpxBook book, long bookId, Map<String, String> genreNames) {
        List<String> genreLabels = book.genres().stream().map(genre -> genreNames.getOrDefault(genre, genre)).toList();
        return BookEntity.builder()
                .id(bookId)
                .title(book.title())
                .authorsString(book.authorsString())
                .series(book.series())
                .seriesNumber(book.seriesNumber())
                .genresString(String.join(", ", genreLabels))
                .language(book.language())
                .format(book.format())
                .fileSize(book.fileSize())
                .date(book.date())
                .filePath(book.filePath())
                .additionalInfo(book.additionalInfo())
                .archivePath(book.archivePath())
                .build();
    }

    /**
     * ID автора по полному имени. Новому автору выдаётся ID, и он попадает
     * в вставку один раз за импорт — в батче, где встретился впервые
     */
    private static long authorId(BookAuthor author, ImportContext context, List<BookAuthorEntity> newAuthors) {
        String fullName = normalize(author.fullName());
        BookAuthorEntity known = context.getAuthorsByName().get(fullName);
        if (known != null) {
            return known.getId();
        }
        BookAuthorEntity created = BookAuthorEntity.builder()
                .id(context.nextAuthorId())
                .lastName(normalize(author.lastName()))
                .firstName(normalize(author.firstName()))
                .middleName(normalize(author.middleName()))
                .fullName(fullName)
                .build();
        context.getAuthorsByName().put(fullName, created);
        newAuthors.add(created);
        return created.getId();
    }

    /** Ключ автора: «ё» и «е» — одна буква, поэтому имя хранится и сравнивается с «е» */
    static String normalize(String name) {
        return name == null ? null : name.replace('ё', 'е').replace('Ё', 'Е').trim();
    }
}
