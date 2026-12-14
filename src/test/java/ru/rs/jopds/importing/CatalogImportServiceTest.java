package ru.rs.jopds.importing;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import ru.rs.jopds.support.AbstractIntegrationTest;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Запись батчей в staging и замена каталога: батч — одна транзакция на все
 * четыре таблицы, после замены индексы на месте, избранное переназначено
 */
class CatalogImportServiceTest extends AbstractIntegrationTest {

    private static final String REMARK = "Ремарк Эрих Мария";
    private static final String THREE_COMRADES = "Три товарища";
    private static final String TIME_TO_LIVE = "Время жить и время умирать";

    @Autowired
    private CatalogImportService catalogImportService;
    @Autowired
    private CatalogStagingService stagingService;

    private long staleAuthorId;

    /** Каталог, который импорт заменяет, и «избранное», ссылающееся на его автора */
    @BeforeEach
    void seedStaleCatalog() {
        data.clearCatalog();
        staleAuthorId = data.author("ремарк", "эрих мария", "", REMARK);
        data.book("Старая книга", REMARK, "ru");
        data.favorite(ADMIN_LOGIN, staleAuthorId, REMARK);
    }

    @AfterEach
    void dropStaging() {
        stagingService.dropTables();
    }

    /**
     * Батч пишется одной транзакцией на все четыре таблицы: сбой на третьей из них
     * (связи книги и автора) откатывает и книги, и авторов. Раньше каждая таблица
     * вставлялась своей транзакцией — в staging оставалась половина батча.
     * После сбоя импорт прекращается, и staging отбрасывается целиком
     * (см. ImportEndToEndTest#failedBatchKeepsOldCatalog)
     */
    @Test
    void failedInsertRollsBackWholeBatch() {
        ImportContext context = catalogImportService.startImport();
        // База отказывает в связи для второй книги батча
        jdbcTemplate.execute("alter table book_to_author_staging add constraint reject_second_book check (book_id <> 1)");

        assertThrows(DataAccessException.class, () -> catalogImportService.saveBatch(
                List.of(book(THREE_COMRADES, "sf_fantasy"), book(TIME_TO_LIVE, "sf_fantasy")), context));

        assertEquals(0L, data.count("books_staging"));
        assertEquals(0L, data.count("book_author_staging"));
        assertEquals(0L, data.count("book_to_author_staging"));
        assertEquals(0L, data.count("book_to_genre_staging"));
        assertEquals(1L, data.count("books"), "Рабочий каталог не затронут");
    }

    /**
     * После замены в рабочих таблицах тот же набор индексов, что задан миграциями
     * (CREATE TABLE ... LIKE переносит их в staging, RENAME TABLE сохраняет),
     * избранное указывает на автора нового каталога, результат сканирования записан
     */
    @Test
    void finishReplacesCatalogKeepsIndexesAndRemapsFavorites() {
        ImportContext context = catalogImportService.startImport();
        catalogImportService.saveBatch(List.of(book(THREE_COMRADES, "sf_fantasy", "prose_classic")), context);
        catalogImportService.saveBatch(List.of(book(TIME_TO_LIVE, "sf_fantasy")), context);

        catalogImportService.finishImport(context, 2, "test.inpx");

        assertEquals(List.of(THREE_COMRADES, TIME_TO_LIVE),
                jdbcTemplate.queryForList("select title from books order by id", String.class));
        assertEquals("Фэнтези, Классическая проза",
                oneString("select genres_string from books where title = ?", THREE_COMRADES));
        // Один автор на два батча — обе книги связаны с ним
        assertEquals(1L, data.count("book_author"));
        assertEquals(2L, data.count("book_to_author"));
        assertEquals(3L, data.count("book_to_genre"));

        assertTrue(indexNames("books").containsAll(
                Set.of("idx_title", "idx_series", "idx_language", "idx_format", "idx_title_ft")), indexNames("books").toString());
        assertTrue(indexNames("book_author").containsAll(
                Set.of("idx_last_name", "idx_first_name", "idx_middle_name", "idx_last_name_ft", "idx_full_name")),
                indexNames("book_author").toString());
        assertTrue(indexNames("book_to_author").containsAll(Set.of("idx_book_id", "idx_author_id")), indexNames("book_to_author").toString());
        assertTrue(indexNames("book_to_genre").contains("idx_book_to_genre_book_id"), indexNames("book_to_genre").toString());

        long newAuthorId = oneLong("select id from book_author where full_name = ?", REMARK);
        assertNotEquals(staleAuthorId, newAuthorId, "ID авторов при переимпорте начинаются заново");
        assertEquals(newAuthorId, oneLong("select book_author_id from favorite_author where username = ?", ADMIN_LOGIN));

        assertEquals(2L, oneLong("select book_count from scan_results order by scan_date desc limit 1"));
        assertEquals(0L, oneLong("select count(*) from information_schema.tables where table_schema = database() "
                + "and (table_name like '%\\_staging' or table_name like '%\\_old')"), "Служебные таблицы импорта удалены");
    }

    /** Книга, как её отдаёт читатель INPX: один автор, заданные жанры */
    private static InpxBook book(String title, String... genres) {
        return InpxBook.builder()
                .title(title)
                .authorsString(REMARK)
                .authors(List.of(BookAuthor.builder().lastName("ремарк").firstName("эрих мария").middleName("").fullName(REMARK).build()))
                .genres(Arrays.asList(genres))
                .language("ru")
                .format("fb2")
                .build();
    }
}
