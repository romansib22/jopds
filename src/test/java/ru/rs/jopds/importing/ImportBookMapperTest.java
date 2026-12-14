package ru.rs.jopds.importing;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Батчи одного импорта идут через один ImportContext: ID сквозные между батчами,
 * авторы не дублируются
 */
class ImportBookMapperTest {

    private static final Map<String, String> GENRES = Map.of("sf_fantasy", "Фэнтези", "sf_history", "Альтернативная история");

    private final ImportBookMapper mapper = new ImportBookMapper();

    @Test
    void idsRunThroughBatchesAndAuthorsAreDeduplicated() {
        ImportContext context = new ImportContext(GENRES);

        BooksToSave first = mapper.map(List.of(book("Книга 1", "Перумов Николай", "Кош Алекс")), context);
        BooksToSave second = mapper.map(List.of(book("Книга 2", "Перумов Николай", "Лукьяненко Сергей")), context);

        // Книги и авторы нумеруются каждая в своей последовательности, сквозной между батчами
        assertEquals(List.of(0L), books(first));
        assertEquals(List.of(1L), books(second));
        assertEquals(List.of("Перумов Николай", "Кош Алекс"), newAuthorNames(first));
        // Автор из первого батча во втором не создаётся заново
        assertEquals(List.of("Лукьяненко Сергей"), newAuthorNames(second));

        // Книга 2 связана с автором из первого батча по его ID
        assertEquals(List.of("0:0", "0:1"), authorLinks(first));
        assertEquals(List.of("1:0", "1:2"), authorLinks(second));

        assertEquals(Map.of("Перумов Николай", 0L, "Кош Алекс", 1L, "Лукьяненко Сергей", 2L), context.authorIdsByName());
    }

    /** В строке книги один автор может встретиться дважды: запись автора и связь — по одной */
    @Test
    void repeatedAuthorIsStoredOnce() {
        ImportContext context = new ImportContext(GENRES);
        BookAuthor twice = BookAuthor.builder().fullName("Булгаков Михаил Афанасьевич").build();

        BooksToSave rows = mapper.map(List.of(InpxBook.builder()
                .title("Мастер и Маргарита").authorsString("Булгаков Михаил Афанасьевич, Булгаков Михаил Афанасьевич")
                .authors(List.of(twice, twice)).genres(List.of()).build()), context);

        assertEquals(1, rows.newAuthors().size());
        assertEquals(1, rows.bookToAuthors().size());
    }

    /** «ё» в имени не плодит второго автора; отсутствующие части имени остаются пустыми, а не падают */
    @Test
    void yoIsFoldedAndMissingNamePartsAreTolerated() {
        ImportContext context = new ImportContext(GENRES);
        BookAuthor withYo = BookAuthor.builder().fullName("Ёлкин Тёма").lastName("Ёлкин").firstName("Тёма").build();
        BookAuthor withE = BookAuthor.builder().fullName("Елкин Тема").lastName("Елкин").firstName("Тема").middleName("").build();

        BooksToSave rows = mapper.map(List.of(book("Стихи", withYo), book("Рассказы", withE)), context);

        assertEquals(1, rows.newAuthors().size());
        assertEquals("Елкин Тема", rows.newAuthors().get(0).getFullName());
        assertEquals("Елкин", rows.newAuthors().get(0).getLastName());
        // У первого автора отчество не задано
        assertNull(rows.newAuthors().get(0).getMiddleName());
        assertEquals(List.of("0:0", "1:0"), authorLinks(rows), "обе книги связаны с одним автором");
    }

    /** Жанр из справочника показывается названием; неизвестный код остаётся кодом — и тоже получает связь */
    @Test
    void genresAreDecodedByNameAndAllAreLinked() {
        ImportContext context = new ImportContext(GENRES);

        BooksToSave rows = mapper.map(List.of(InpxBook.builder()
                .title("Книга").authorsString("Перумов Николай").genres(List.of("sf_fantasy", "unknown_code", "sf_history"))
                .authors(List.of(BookAuthor.builder().fullName("Перумов Николай").build())).build()), context);

        assertEquals("Фэнтези, unknown_code, Альтернативная история", rows.books().get(0).getGenresString());
        assertEquals(List.of("sf_fantasy", "unknown_code", "sf_history"),
                rows.bookToGenres().stream().map(link -> link.getGenreId()).toList());
        assertTrue(rows.bookToGenres().stream().allMatch(link -> link.getBookId() == 0L));
    }

    private static InpxBook book(String title, BookAuthor... authors) {
        return InpxBook.builder()
                .title(title)
                .authorsString(String.join(", ", Arrays.stream(authors).map(BookAuthor::fullName).toList()))
                .authors(List.of(authors))
                .genres(List.of("sf_fantasy"))
                .language("ru")
                .build();
    }

    /** Книга с авторами; у каждого фамилия и имя — по двум первым словам полного имени, как у читателя INPX */
    private static InpxBook book(String title, String... fullNames) {
        return book(title, Arrays.stream(fullNames)
                .map(fullName -> {
                    String[] words = fullName.split(" ");
                    return BookAuthor.builder().fullName(fullName).lastName(words[0].toLowerCase())
                            .firstName(words[1].toLowerCase()).middleName("").build();
                })
                .toArray(BookAuthor[]::new));
    }

    private static List<Long> books(BooksToSave rows) {
        return rows.books().stream().map(book -> book.getId()).toList();
    }

    private static List<String> newAuthorNames(BooksToSave rows) {
        return rows.newAuthors().stream().map(author -> author.getFullName()).toList();
    }

    /** Связи «книга:автор» по ID */
    private static List<String> authorLinks(BooksToSave rows) {
        return rows.bookToAuthors().stream().map(link -> link.getBookId() + ":" + link.getAuthorId()).toList();
    }
}
