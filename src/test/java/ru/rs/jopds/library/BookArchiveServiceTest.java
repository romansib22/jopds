package ru.rs.jopds.library;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.rs.jopds.catalog.BookEntity;
import ru.rs.jopds.config.InpxProperties;
import ru.rs.jopds.library.BookArchiveService.BookFile;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class BookArchiveServiceTest {

    private static final String ENTRY = "book.fb2";
    private static final String CONTENT = "содержание книги";

    private Path booksDirectory;
    private Path outsideDirectory;
    private InpxProperties properties;
    private BookArchiveService service;

    @BeforeEach
    void setUp(@TempDir Path tempDir) throws IOException {
        booksDirectory = Files.createDirectory(tempDir.resolve("books"));
        outsideDirectory = Files.createDirectory(tempDir.resolve("outside"));
        writeZip(booksDirectory.resolve("books.zip"));
        writeZip(outsideDirectory.resolve("books.zip"));
        properties = new InpxProperties();
        properties.setBookDirectory(booksDirectory.toString());
        service = new BookArchiveService(properties);
    }

    @Test
    void opensBookFileInsideCatalog() throws IOException {
        try (BookFile file = service.openBookFile(book("books.zip", "book"))) {
            assertEquals(ENTRY, file.entry().getName());
            assertEquals(CONTENT, new String(file.content().readAllBytes(), StandardCharsets.UTF_8));
        }
    }

    /** «..», не выводящий из каталога книг, — обычный путь */
    @Test
    void resolvesPathStayingInsideCatalog() throws IOException {
        assertEquals(booksDirectory.resolve("books.zip"), service.resolveArchive("sub/../books.zip"));
    }

    /** Путь из карточки книги может указывать и на архив за пределами каталога */
    @Test
    void archiveOutsideCatalogIsRejected() {
        assertThrows(FileNotFoundException.class, () -> service.resolveArchive("../outside/books.zip"));
        assertThrows(FileNotFoundException.class,
                () -> service.resolveArchive(outsideDirectory.resolve("books.zip").toString()));
    }

    @Test
    void unknownArchiveIsRejected() {
        assertThrows(FileNotFoundException.class, () -> service.resolveArchive("no-such.zip"));
        assertThrows(FileNotFoundException.class, () -> service.resolveArchive(" "));
        assertThrows(FileNotFoundException.class, () -> service.resolveArchive(null));
    }

    /** Файла нет в архиве — исключение, и архив закрыт (иначе Windows не даст его удалить) */
    @Test
    void missingBookFileClosesArchive() {
        assertThrows(FileNotFoundException.class, () -> service.openBookFile(book("books.zip", "missing")));

        assertDoesNotThrow(() -> Files.delete(booksDirectory.resolve("books.zip")));
    }

    /** Без inpx.book-directory каталогом книг считается каталог INPX-файла */
    @Test
    void fallsBackToInpxFileDirectory() throws IOException {
        properties.setBookDirectory("");
        properties.setFilePath(booksDirectory.resolve("catalog.inpx").toString());

        assertEquals(booksDirectory.resolve("books.zip"), service.resolveArchive("books.zip"));
    }

    @Test
    void nothingConfiguredIsRejected() {
        properties.setBookDirectory("");

        assertThrows(IllegalStateException.class, () -> service.resolveArchive("books.zip"));
    }

    private static BookEntity book(String archivePath, String filePath) {
        BookEntity book = new BookEntity();
        book.setArchivePath(archivePath);
        book.setFilePath(filePath);
        book.setFormat("fb2");
        return book;
    }

    private static void writeZip(Path zip) throws IOException {
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(zip), StandardCharsets.UTF_8)) {
            zos.putNextEntry(new ZipEntry(ENTRY));
            zos.write(CONTENT.getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
    }
}
