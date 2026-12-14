package ru.rs.jopds.catalog;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import ru.rs.jopds.catalog.BookAuthorRepository.AuthorSummary;
import ru.rs.jopds.catalog.AuthorRef;
import ru.rs.jopds.support.AbstractIntegrationTest;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Запросы списка авторов: каждый автор попадает в результат один раз при любом
 * порядке слов в запросе; счётчик книг — по связям каталога
 */
class BookAuthorRepositoryTest extends AbstractIntegrationTest {

    private static final String LEO = "Толстой Лев Николаевич";
    private static final String ALEXEI = "Толстой Алексей Константинович";
    private static final String TATIANA = "Толстая Татьяна";
    private static final String IVANOV = "Иванов Иван";

    @Autowired
    private BookAuthorRepository authorRepository;
    @Autowired
    private BookRepository bookRepository;

    private long leoId;

    /** Авторы с книгами; части имён — в нижнем регистре, как их пишет импорт */
    @BeforeEach
    void seedAuthors() {
        data.clearCatalog();
        leoId = data.author("толстой", "лев", "николаевич", LEO);
        long alexeiId = data.author("толстой", "алексей", "константинович", ALEXEI);
        long tatianaId = data.author("толстая", "татьяна", "", TATIANA);
        long ivanovId = data.author("иванов", "иван", "", IVANOV);
        // Автор без книг в списках не показывается
        data.author("бескнижный", "николай", "", "Бескнижный Николай");

        data.linkAuthor(data.book("Война и мир", LEO, "ru"), leoId);
        data.linkAuthor(data.book("Анна Каренина", LEO, "ru"), leoId);
        data.linkAuthor(data.book("Князь Серебряный", ALEXEI, "ru"), alexeiId);
        data.linkAuthor(data.book("Метель", TATIANA, "ru"), tatianaId);
        data.linkAuthor(data.book("Дневник", IVANOV, "ru"), ivanovId);
    }

    /** Поиск по фамилии — строгий, нестрогий и через FULLTEXT-индекс */
    @Test
    void searchByLastNameListsAuthorsWithBookCount() {
        assertEquals(List.of(ALEXEI, LEO), names(authorRepository.findByLastNameExact("толстой")));
        assertEquals(List.of(TATIANA, ALEXEI, LEO), names(authorRepository.findByLastNameContaining("толст")));
        assertEquals(List.of(TATIANA, ALEXEI, LEO), names(authorRepository.searchByLastNameFulltext("+толст*")));

        AuthorRef leo = authorRepository.findByLastNameExact("толстой").stream()
                .filter(author -> LEO.equals(author.getFullName()))
                .findFirst().orElseThrow().toAuthorRef();
        assertEquals(leoId, leo.authorId());
        assertEquals(2, leo.bookCount());
    }

    /** Запрос из двух слов понимается и как «Фамилия Имя», и как «Имя Фамилия» */
    @Test
    void twoWordsMatchInEitherOrder() {
        assertEquals(List.of(LEO), names(authorRepository.findByNameAndLastNameExact("толстой", "лев")));
        assertEquals(List.of(LEO), names(authorRepository.findByNameAndLastNameExact("лев", "толстой")));
        assertEquals(List.of(LEO), names(authorRepository.findByNameAndLastNameContaining("толст", "лев")));
        assertEquals(List.of(LEO), names(authorRepository.findByNameAndLastNameContaining("лев", "толст")));
    }

    /** Три слова — в порядке «Фамилия Имя Отчество» и «Имя Отчество Фамилия»; строгий и нестрогий поиск понимают одни порядки */
    @Test
    void threeWordsMatchSurnameFirstAndSurnameLast() {
        assertEquals(List.of(LEO), names(authorRepository.findByFullNamePartsExact("толстой", "лев", "николаевич")));
        assertEquals(List.of(LEO), names(authorRepository.findByFullNamePartsExact("лев", "николаевич", "толстой")));
        assertEquals(List.of(LEO), names(authorRepository.findByFullNamePartsContaining("толст", "лев", "нико")));
        assertEquals(List.of(LEO), names(authorRepository.findByFullNamePartsContaining("лев", "нико", "толст")));
    }

    /**
     * Автор, подходящий под оба порядка слов, попадает в список один раз. Раньше каждый
     * порядок был отдельным запросом, и результаты склеивались через UNION ALL:
     * «Иванов Иван» по запросу «иван иван» показывался дважды
     */
    @Test
    void authorMatchingBothWordOrdersIsListedOnce() {
        assertEquals(List.of(IVANOV), names(authorRepository.findByNameAndLastNameContaining("иван", "иван")));
        assertEquals(List.of(IVANOV), names(authorRepository.findByNameAndLastNameContaining("иван", "иванов")));
        assertEquals(List.of(IVANOV), names(authorRepository.findByNameAndLastNameContaining("иванов", "иван")));
    }

    /** Навигация по алфавиту: первые буквы, авторы префикса по алфавиту и следующие ступени префиксов */
    @Test
    void prefixNavigation() {
        assertEquals(List.of("Б", "И", "Т"), authorRepository.getFirstChars());
        assertEquals(List.of(TATIANA, ALEXEI, LEO), fullNames(authorRepository.findByFullNamePrefix("ТОЛСТ")));
        assertEquals(List.of(), authorRepository.findByFullNamePrefix("БЕС"), "Автор без книг в навигации не показывается");

        assertEquals(List.of("ТО"), authorRepository.findPrefixes("Т", 2));
        assertEquals(List.of("ТОЛСТА", "ТОЛСТО"), authorRepository.findPrefixes("ТОЛСТ", 6));
        assertEquals(List.of("ТОЛСТАЯ", "ТОЛСТОЙ"), authorRepository.findPrefixes("Т", 7), "Два Толстых — одна ступень");
    }

    /** Книга с двумя одинаковыми связями с автором (в старых каталогах так бывает) показывается один раз */
    @Test
    void bookWithDuplicateAuthorLinkIsListedOnce() {
        long twiceLinked = data.book("Война и мир. Продолжение", LEO, "ru");
        data.linkAuthor(twiceLinked, leoId);
        data.linkAuthor(twiceLinked, leoId);

        Page<BookEntity> books = bookRepository.findBooksByAuthor(leoId, LanguageFilter.all().groups(), PageRequest.of(0, 50));
        assertEquals(3, books.getNumberOfElements());
        assertEquals(3, books.getTotalElements(), "книга с двумя связями считается один раз");
    }

    /** Полные имена по алфавиту: порядок строк в запросе не гарантирован, повтор виден как повторяющееся имя */
    private static List<String> names(List<AuthorSummary> authors) {
        return fullNames(authors).stream().sorted().toList();
    }

    private static List<String> fullNames(List<AuthorSummary> authors) {
        return authors.stream().map(AuthorSummary::getFullName).toList();
    }
}
