package ru.rs.jopds.catalog;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Записи каталога → карточки книг ({@link BookCard}).
 * Авторы и жанры читаются из связей книги двумя запросами на весь список —
 * по запросу на каждую книгу здесь нет.
 */
@Component
@RequiredArgsConstructor
public class BookCardAssembler {

    private final BookRepository bookRepository;

    /**
     * Собирает карточки для списка книг. Порядок карточек — как в списке;
     * авторы и жанры внутри карточки — в порядке строки INPX
     */
    public List<BookCard> toCards(List<BookEntity> books) {
        if (books.isEmpty()) {
            return List.of();
        }
        List<Long> bookIds = books.stream().map(BookEntity::getId).toList();
        Map<Long, List<AuthorRef>> authors = authorsByBook(bookIds);
        Map<Long, List<String>> genres = genresByBook(bookIds);
        return books.stream()
                .map(book -> toCard(book,
                        authors.getOrDefault(book.getId(), List.of()),
                        genres.getOrDefault(book.getId(), List.of())))
                .toList();
    }

    private static BookCard toCard(BookEntity book, List<AuthorRef> authors, List<String> genres) {
        return new BookCard(book.getId(), book.getTitle(), authors, book.getSeries(), book.getSeriesNumber(),
                genres, book.getLanguage(), book.getFormat(), book.getFileSize(), book.getDate());
    }

    /** Авторы книг по связям каталога; в старых каталогах связь бывает продублирована — автор берётся один раз */
    private Map<Long, List<AuthorRef>> authorsByBook(List<Long> bookIds) {
        Map<Long, List<AuthorRef>> authors = new LinkedHashMap<>();
        for (BookRepository.BookAuthorRow row : bookRepository.findAuthorsOfBooks(bookIds)) {
            List<AuthorRef> ofBook = authors.computeIfAbsent(row.getBookId(), key -> new ArrayList<>());
            AuthorRef author = new AuthorRef(row.getAuthorId(), row.getFullName(), null);
            if (!ofBook.contains(author)) {
                ofBook.add(author);
            }
        }
        return authors;
    }

    /** Названия жанров книг */
    private Map<Long, List<String>> genresByBook(List<Long> bookIds) {
        Map<Long, List<String>> genres = new LinkedHashMap<>();
        for (BookRepository.BookGenreRow row : bookRepository.findGenresOfBooks(bookIds)) {
            genres.computeIfAbsent(row.getBookId(), key -> new ArrayList<>()).add(row.getGenre());
        }
        return genres;
    }
}
