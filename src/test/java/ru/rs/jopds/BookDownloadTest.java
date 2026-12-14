package ru.rs.jopds;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MvcResult;
import ru.rs.jopds.support.AbstractIntegrationTest;
import ru.rs.jopds.support.TestFiles;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Скачивание книги: файл берётся из архива каталога книг, и только из него —
 * путь к архиву приходит из карточки книги и не даёт выйти за пределы каталога
 */
class BookDownloadTest extends AbstractIntegrationTest {

    private static final String LOGIN = "archive-reader";
    private static final String TITLE = "Книга из хранилища";
    private static final String FB2 = TestFiles.fb2(TITLE, "Текст аннотации");
    private static final String INSIDE_ZIP = "storage.zip";
    private static final String OUTSIDE_ZIP = "outside.zip";

    /** Тот же архив, но лежащий рядом с каталогом книг — вне его */
    private static final Path OUTSIDE_ARCHIVE = TestFiles.OUTSIDE_DIR.resolve(OUTSIDE_ZIP);

    private MockHttpSession user;

    @BeforeAll
    static void writeArchives() {
        TestFiles.writeBookZip(INSIDE_ZIP, Map.of("book.fb2", FB2));
        TestFiles.writeBookZip(OUTSIDE_ARCHIVE, Map.of("book.fb2", FB2));
    }

    @BeforeEach
    void signIn() throws Exception {
        data.user(LOGIN, "USER");
        user = login(LOGIN, LOGIN);
    }

    @Test
    void bookIsDownloadedFromCatalogArchive() throws Exception {
        long bookId = data.bookInArchive(TITLE, INSIDE_ZIP, "book");

        MvcResult download = mockMvc.perform(get("/api/books/download").session(user).param("bookId", String.valueOf(bookId)))
                .andExpect(status().isOk())
                .andReturn();

        assertEquals(TITLE + ".fb2", ContentDisposition
                .parse(download.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION)).getFilename());
        assertEquals(FB2, download.getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    /** «..» в пути к архиву не выводит за пределы каталога книг */
    @Test
    void archiveOutsideCatalogIsNotFound() throws Exception {
        assertTrue(Files.exists(OUTSIDE_ARCHIVE));
        // ../jopds-outside-…/outside.zip относительно каталога книг
        String relativePath = "../" + TestFiles.OUTSIDE_DIR.getFileName() + "/" + OUTSIDE_ZIP;

        assertNotServed(data.bookInArchive("Книга из чужого архива", relativePath, "book"));
    }

    @Test
    void archiveByAbsolutePathIsNotFound() throws Exception {
        assertNotServed(data.bookInArchive("Книга по абсолютному пути", OUTSIDE_ARCHIVE.toString(), "book"));
    }

    @Test
    void bookWithoutArchiveIsNotFound() throws Exception {
        assertNotServed(data.book("Книга без файла", "Автор", "ru"));
    }

    @Test
    void missingArchiveIsNotFound() throws Exception {
        assertNotServed(data.bookInArchive("Книга из пропавшего архива", "no-such-archive.zip", "book"));
    }

    /** Ни один из трёх эндпоинтов не отдаёт ничего, кроме файла из каталога книг */
    private void assertNotServed(long bookId) throws Exception {
        for (String path : new String[]{"/api/books/download", "/api/books/download-zip", "/api/books/annotation"}) {
            mockMvc.perform(get(path).session(user).param("bookId", String.valueOf(bookId)))
                    .andExpect(status().isNotFound());
        }
    }
}
