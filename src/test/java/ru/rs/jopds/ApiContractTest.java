package ru.rs.jopds;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MvcResult;
import ru.rs.jopds.importing.ScanStatusService;
import ru.rs.jopds.support.AbstractIntegrationTest;
import ru.rs.jopds.support.TestFiles;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Контракты REST API, на которые опирается JavaScript страниц: коды состояния и формы ответов
 */
class ApiContractTest extends AbstractIntegrationTest {

    private static final String TITLE = "Книга из архива";
    private static final String FILE_NAME = TITLE + ".fb2";
    private static final String FB2 = TestFiles.fb2(TITLE,
            "<p>Первый абзац</p><p>Второй абзац с <emphasis>выделением</emphasis></p>");

    private static final String LOGIN = "api-reader";

    @Autowired
    private ScanStatusService scanStatusService;

    private MockHttpSession user;
    private long bookId;

    @BeforeAll
    static void writeBookArchive() {
        TestFiles.writeBookZip("test.zip", Map.of(
                "book1.fb2", FB2,
                "no-annotation.fb2", TestFiles.fb2("Без аннотации", "")));
    }

    @BeforeEach
    void seed() throws Exception {
        data.user(LOGIN, "USER");
        user = login(LOGIN, LOGIN);
        bookId = data.bookInArchive(TITLE, "test.zip", "book1");
    }

    /** Статус импорта читает админка */
    @Test
    void scanStatusShape() throws Exception {
        JsonNode status = getJson(adminSession(), "/api/inpx/import/status");

        assertTrue(status.get("scanning").isBoolean());
        assertTrue(status.has("message"));
        assertTrue(status.has("error"));
    }

    /** Пока импорт идёт, повторный запуск не принимается */
    @Test
    void importIsRejectedWhileAnotherIsRunning() throws Exception {
        assertTrue(scanStatusService.tryStartScan());
        try {
            mockMvc.perform(apiPost(adminSession(), "/api/inpx/import"))
                    .andExpect(status().isConflict())
                    .andExpect(content().string("Сканирование уже выполняется. Пожалуйста, подождите."));
        } finally {
            scanStatusService.completeError("Отменено тестом");
        }
        assertFalse(scanStatusService.isScanning());
    }

    @Test
    void favoriteTogglesAndReportsState() throws Exception {
        long authorId = data.author("ремарк", "эрих мария", "", "Ремарк Эрих Мария");
        String request = "{\"bookAuthorId\": %d, \"fullName\": \"Ремарк Эрих Мария\"}".formatted(authorId);

        assertTrue(toggleFavorite(request).get("isFavorite").asBoolean());
        assertEquals(1L, favoritesOfUser(authorId));
        assertTrue(getJson(user, "/api/favorite-authors/check-by-id?bookAuthorId=" + authorId)
                .get("isFavorite").asBoolean());

        assertFalse(toggleFavorite(request).get("isFavorite").asBoolean());
        assertEquals(0L, favoritesOfUser(authorId));
        assertFalse(getJson(user, "/api/favorite-authors/check-by-id?bookAuthorId=" + authorId)
                .get("isFavorite").asBoolean());
    }

    @Test
    void downloadReturnsFileFromArchive() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/books/download").session(user).param("bookId", String.valueOf(bookId)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_OCTET_STREAM))
                .andReturn();

        assertEquals(FILE_NAME, fileNameOf(result));
        assertEquals(FB2, result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    @Test
    void downloadAsZipWrapsSingleFile() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/books/download-zip").session(user).param("bookId", String.valueOf(bookId)))
                .andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_OCTET_STREAM))
                .andReturn();

        assertEquals(FILE_NAME + ".zip", fileNameOf(result));
        try (ZipInputStream zip = new ZipInputStream(
                new ByteArrayInputStream(result.getResponse().getContentAsByteArray()), StandardCharsets.UTF_8)) {
            ZipEntry entry = zip.getNextEntry();
            assertNotNull(entry, "В архиве нет ни одного файла");
            assertEquals(FILE_NAME, entry.getName());
            assertEquals(FB2, new String(zip.readAllBytes(), StandardCharsets.UTF_8));
            assertNull(zip.getNextEntry(), "В архиве должен быть ровно один файл");
        }
    }

    @Test
    void annotationIsPlainTestWithParagraphs() throws Exception {
        JsonNode json = getJson(user, "/api/books/annotation?bookId=" + bookId);

        assertEquals(Set.of("annotation"), fieldNames(json));
        assertEquals("Первый абзац\n\nВторой абзац с выделением", json.get("annotation").asText());
    }

    @Test
    void missingAnnotationIsReportedAsMessage() throws Exception {
        long id = data.bookInArchive("Без аннотации", "test.zip", "no-annotation");

        JsonNode json = getJson(user, "/api/books/annotation?bookId=" + id);

        assertEquals(Set.of("message"), fieldNames(json));
        assertEquals("Аннотация не найдена", json.get("message").asText());
    }

    @Test
    void unknownBookIsNotFound() throws Exception {
        long unknown = oneLong("select coalesce(max(id), 0) + 1 from books");
        for (String path : new String[]{"/api/books/download", "/api/books/download-zip", "/api/books/annotation"}) {
            mockMvc.perform(get(path).session(user).param("bookId", String.valueOf(unknown)))
                    .andExpect(status().isNotFound());
        }
    }

    @Test
    void zipAndAnnotationAreOnlyForFb2() throws Exception {
        long id = data.bookInArchive("Книга в другом формате", "test.zip", "book1");
        jdbcTemplate.update("update books set format = 'pdf' where id = ?", id);

        mockMvc.perform(get("/api/books/download-zip").session(user).param("bookId", String.valueOf(id)))
                .andExpect(status().isBadRequest());

        MvcResult result = mockMvc.perform(get("/api/books/annotation").session(user).param("bookId", String.valueOf(id)))
                .andExpect(status().isBadRequest())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertEquals(Set.of("error"), fieldNames(json));
        assertEquals("Аннотация доступна только для формата FB2", json.get("error").asText());
    }

    private JsonNode toggleFavorite(String body) throws Exception {
        MvcResult result = mockMvc.perform(apiPost(user, "/api/favorite-authors/toggle-by-id")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(result.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private long favoritesOfUser(long authorId) {
        return oneLong("select count(*) from favorite_author where username = ? and book_author_id = ?", LOGIN, authorId);
    }

    private static String fileNameOf(MvcResult result) {
        return ContentDisposition.parse(result.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION)).getFilename();
    }

    private static Set<String> fieldNames(JsonNode json) {
        Set<String> names = new TreeSet<>();
        json.fieldNames().forEachRemaining(names::add);
        return names;
    }
}
