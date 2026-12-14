package ru.rs.jopds.catalog;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import ru.rs.jopds.catalog.BookRepository.BookAuthorRow;
import ru.rs.jopds.catalog.BookRepository.BookGenreRow;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Карточки книг собираются из записей каталога: два запроса на весь список,
 * порядок карточек — как в списке
 */
@ExtendWith(MockitoExtension.class)
class BookCardAssemblerTest {

    @Mock
    private BookRepository bookRepository;

    @InjectMocks
    private BookCardAssembler assembler;

    @Test
    void emptyListNeedsNoQueries() {
        assertTrue(assembler.toCards(List.of()).isEmpty());
        verifyNoInteractions(bookRepository);
    }

    @Test
    void cardsFollowTheList() {
        when(bookRepository.findAuthorsOfBooks(List.of(1L, 2L))).thenReturn(List.of(
                authorRow(2L, 20L, "Автор второй"),
                authorRow(1L, 10L, "Автор первой"),
                // В старых каталогах связь бывает продублирована — автор берётся один раз
                authorRow(1L, 10L, "Автор первой")));
        when(bookRepository.findGenresOfBooks(List.of(1L, 2L))).thenReturn(List.of(genreRow(1L, "Фантастика")));

        List<BookCard> cards = assembler.toCards(List.of(
                BookEntity.builder().id(1L).title("Первая").series("Серия").build(),
                BookEntity.builder().id(2L).title("Вторая").build()));

        assertEquals(new BookCard(1L, "Первая", List.of(new AuthorRef(10L, "Автор первой", null)),
                "Серия", null, List.of("Фантастика"), null, null, null, null), cards.get(0));
        assertEquals(new BookCard(2L, "Вторая", List.of(new AuthorRef(20L, "Автор второй", null)),
                null, null, List.of(), null, null, null, null), cards.get(1));
    }

    private static BookAuthorRow authorRow(long bookId, long authorId, String fullName) {
        return new BookAuthorRow() {
            @Override
            public Long getBookId() {
                return bookId;
            }

            @Override
            public Long getAuthorId() {
                return authorId;
            }

            @Override
            public String getFullName() {
                return fullName;
            }
        };
    }

    private static BookGenreRow genreRow(long bookId, String genre) {
        return new BookGenreRow() {
            @Override
            public Long getBookId() {
                return bookId;
            }

            @Override
            public String getGenre() {
                return genre;
            }
        };
    }
}
