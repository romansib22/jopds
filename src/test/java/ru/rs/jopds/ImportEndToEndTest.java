package ru.rs.jopds;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MvcResult;
import ru.rs.jopds.config.InpxProperties;
import ru.rs.jopds.importing.CatalogImportService;
import ru.rs.jopds.importing.ImportContext;
import ru.rs.jopds.importing.ScanStatusService;
import ru.rs.jopds.support.AbstractIntegrationTest;
import ru.rs.jopds.support.InpxTestArchive;
import ru.rs.jopds.support.InpxTestArchive.InpBook;
import ru.rs.jopds.support.TestFiles;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.awaitility.Awaitility.await;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.doAnswer;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Импорт каталога через HTTP: от INPX-файла до страниц и скачивания.
 * Импорт заменяет каталог целиком, поэтому счётчики проверяются абсолютными величинами.
 */
class ImportEndToEndTest extends AbstractIntegrationTest {

    private static final String BULGAKOV = "Булгаков Михаил Афанасьевич";
    private static final String MASTER = "Мастер и Маргарита";
    private static final String DOG_HEART = "Собачье сердце";
    private static final String WE = "Мы";

    /** Файлы в архиве книг называются по-разному: кириллицей и латиницей — как в реальных библиотеках */
    private static final String MASTER_FB2 = TestFiles.fb2(MASTER, "Роман");
    private static final String DOG_FB2 = TestFiles.fb2(DOG_HEART, "Повесть");

    @Autowired
    private ScanStatusService scanStatusService;
    @Autowired
    private InpxProperties inpxProperties;
    /** Шпион подменяет реальный бин: сбой встраивается в сохранение батча */
    @MockitoSpyBean
    private CatalogImportService catalogImportService;

    @BeforeEach
    void seedStaleCatalog() {
        // Каталог, который импорт должен заменить, и «избранное», ссылающееся на его автора
        data.clearCatalog();
        long staleAuthor = data.author("булгаков", "михаил", "афанасьевич", BULGAKOV);
        long staleBookId = data.book("Старая книга", BULGAKOV, "ru");
        data.linkAuthor(staleBookId, staleAuthor);
        data.favorite(ADMIN_LOGIN, staleAuthor, BULGAKOV);

        // Новый каталог: тот же автор (избранное должно пережить замену), жанры, книга без серии
        TestFiles.writeInpx(List.of(
                InpBook.bookOf("Булгаков", "Михаил", "Афанасьевич", MASTER),
                new InpBook("Булгаков,Михаил,Афанасьевич:", "sf_fantasy;prose_classic", DOG_HEART,
                        "", "", "sobachye-serdtse", "1000", "fb2", "1999-05-01", "ru"),
                InpBook.bookOf("Замятин", "Евгений", "Иванович", WE)));
        TestFiles.writeBookZip("test.zip", Map.of(MASTER + ".fb2", MASTER_FB2, "sobachye-serdtse.fb2", DOG_FB2));
    }

    @Test
    void importReplacesCatalog() throws Exception {
        startImport();

        JsonNode status = importStatus();
        assertFalse(status.get("scanning").asBoolean());
        assertEquals("Импортировано книг: 3", status.get("message").asText());
        assertTrue(status.get("error").isNull());

        assertEquals(3L, data.count("books"));
        assertEquals(2L, data.count("book_author"));
        assertEquals(3L, data.count("book_to_author"));
        assertEquals(2L, data.count("book_to_genre"));
        // Идентификаторы при переимпорте начинаются заново, поэтому старую книгу ищем по названию
        assertEquals(0L, oneLong("select count(*) from books where title = 'Старая книга'"), "Старый каталог не заменён");

        assertEquals(BULGAKOV, oneString("select authors_string from books where title = ?", MASTER));
        assertEquals("Фэнтези, Классическая проза", oneString("select genres_string from books where title = ?", DOG_HEART));

        // Избранное переназначено на автора из нового каталога
        long newAuthorId = oneLong("select id from book_author where full_name = ?", BULGAKOV);
        assertEquals(newAuthorId, oneLong("select book_author_id from favorite_author where username = ?", ADMIN_LOGIN));

        // Служебных таблиц импорта не осталось, поисковые индексы — на месте
        assertEquals(0L, leftoverTables(), "Остались служебные таблицы импорта");
        assertTrue(indexNames("books").containsAll(List.of("idx_title", "idx_title_ft")), indexNames("books").toString());
        assertTrue(indexNames("book_author").contains("idx_last_name_ft"), indexNames("book_author").toString());
    }

    /** Импортированный каталог виден на страницах, ищется и скачивается */
    @Test
    void importedCatalogIsServed() throws Exception {
        startImport();
        MockHttpSession admin = adminSession();

        mockMvc.perform(get("/").session(admin))
                .andExpect(content().string(containsString("<strong>3</strong>")));
        mockMvc.perform(get("/").session(admin).param("query", "булгаков").param("searchType", "author"))
                .andExpect(content().string(containsString(BULGAKOV)));
        // Нестрогий поиск — через FULLTEXT-индекс таблицы, пережившей RENAME TABLE
        mockMvc.perform(get("/").session(admin).param("query", "маргарит").param("searchType", "title")
                        .param("fuzzySearch", "true"))
                .andExpect(content().string(containsString(MASTER)));
        // Новинки избранного автора: книга 1999 года под дату фильтра не попадает
        mockMvc.perform(get("/new-books").session(admin).param("date", "2000-01-01"))
                .andExpect(content().string(containsString(MASTER)))
                .andExpect(content().string(not(containsString(DOG_HEART))));

        long masterId = oneLong("select id from books where title = ?", MASTER);
        MvcResult download = mockMvc.perform(get("/api/books/download").session(admin).param("bookId", String.valueOf(masterId)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_OCTET_STREAM))
                .andReturn();
        assertEquals(MASTER + ".fb2", ContentDisposition
                .parse(download.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION)).getFilename());
        assertEquals(MASTER_FB2, download.getResponse().getContentAsString(StandardCharsets.UTF_8));

        assertEquals("Роман", getJson(admin, "/api/books/annotation?bookId=" + masterId).get("annotation").asText());
    }

    @Test
    void missingFileKeepsOldCatalog() throws Exception {
        Files.delete(TestFiles.INPX);
        long scansBefore = data.count("scan_results");

        startImport();

        JsonNode status = importStatus();
        assertFalse(status.get("scanning").asBoolean());
        assertTrue(status.get("error").asText().contains("не найден"), status.toString());
        assertTrue(status.get("message").isNull());
        assertEquals(1L, data.count("books"), "Старый каталог должен остаться на месте");
        assertEquals(scansBefore, data.count("scan_results"), "Неудачный импорт не фиксируется в scan_results");

        // Флаг сканирования освобождён — следующий импорт принимается
        mockMvc.perform(apiPost(adminSession(), "/api/inpx/import"))
                .andExpect(status().isAccepted());
        awaitImport();
    }

    @Test
    void corruptFileKeepsOldCatalog() throws Exception {
        Files.write(TestFiles.INPX, new byte[]{1, 2, 3, 4, 5, 6, 7, 8});

        startImport();

        JsonNode status = importStatus();
        assertFalse(status.get("scanning").asBoolean());
        assertTrue(status.get("error").asText().contains("ZIP"), status.toString());
        assertEquals(1L, data.count("books"), "Старый каталог должен остаться на месте");
    }

    /**
     * Сбой сохранения батча — сбой импорта, а не «битая строка»: батч не пересылается,
     * читатели продолжают видеть старый каталог, ошибка видна в статусе
     */
    @Test
    void failedBatchKeepsOldCatalog() throws Exception {
        TestFiles.writeInpx(InpxTestArchive.simpleBooks(5));
        AtomicInteger batches = new AtomicInteger();
        doAnswer(invocation -> {
            if (batches.incrementAndGet() == 2) {
                throw new IllegalStateException("сбой сохранения батча");
            }
            return invocation.callRealMethod();
        }).when(catalogImportService).saveBatch(anyList(), any(ImportContext.class));

        // Батч меньше файла: сбой происходит на втором батче, после первого сохранённого
        int batchSize = inpxProperties.getImportBatchSize();
        inpxProperties.setImportBatchSize(2);
        try {
            startImport();
        } finally {
            inpxProperties.setImportBatchSize(batchSize);
        }

        JsonNode status = importStatus();
        assertFalse(status.get("scanning").asBoolean());
        assertTrue(status.get("error").asText().contains("сбой сохранения батча"), status.toString());
        assertEquals(2, batches.get(), "После сбоя батчи больше не отправляются");
        assertEquals(1L, data.count("books"), "Старый каталог должен остаться на месте");
        assertEquals(0L, leftoverTables(), "Staging-таблицы после сбоя отброшены");
    }

    /** Пустой INPX не подменяет рабочий каталог пустотой */
    @Test
    void emptyCatalogIsRejected() throws Exception {
        TestFiles.writeInpx(List.of());

        startImport();

        JsonNode status = importStatus();
        assertFalse(status.get("scanning").asBoolean());
        assertTrue(status.get("error").asText().contains("Прочитано книг: 0"), status.toString());
        assertEquals(1L, data.count("books"), "Старый каталог должен остаться на месте");
        assertEquals(0L, leftoverTables(), "Staging-таблицы после отклонённого импорта отброшены");
    }

    /** Книга без автора не теряется молча: она пропускается и учитывается в статусе */
    @Test
    void booksWithoutAuthorsAreSkipped() throws Exception {
        TestFiles.writeInpx(List.of(
                InpBook.bookOf("Булгаков", "Михаил", "Афанасьевич", MASTER),
                InpBook.book("", DOG_HEART)));

        startImport();

        assertEquals("Импортировано книг: 1, пропущено строк: 1", importStatus().get("message").asText());
        assertEquals(1L, data.count("books"));
        assertEquals(MASTER, oneString("select title from books"));
    }

    /** Количество служебных таблиц импорта, оставшихся в базе (не должно быть ни одной) */
    private long leftoverTables() {
        return oneLong("select count(*) from information_schema.tables where table_schema = database() "
                + "and (table_name like '%\\_staging' or table_name like '%\\_old')");
    }

    /** Запускает импорт и ждёт его завершения */
    private void startImport() throws Exception {
        mockMvc.perform(apiPost(adminSession(), "/api/inpx/import"))
                .andExpect(status().isAccepted())
                .andExpect(content().string("Сканирование запущено. Дождитесь завершения."));
        awaitImport();
    }

    private void awaitImport() {
        await("завершение импорта").atMost(Duration.ofMinutes(3)).pollInterval(Duration.ofMillis(200))
                .until(() -> !scanStatusService.isScanning());
    }

    private JsonNode importStatus() throws Exception {
        return getJson(adminSession(), "/api/inpx/import/status");
    }
}
