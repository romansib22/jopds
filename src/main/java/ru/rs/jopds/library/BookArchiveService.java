package ru.rs.jopds.library;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ru.rs.jopds.catalog.BookEntity;
import ru.rs.jopds.config.InpxProperties;

import java.io.FilterInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Единственная точка доступа к архивам с книгами.
 *
 * Пути архива и файла приходят из INPX (чужой файл), поэтому не доверяются:
 * архив открывается только внутри каталога книг.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BookArchiveService {

    private final InpxProperties inpxProperties;

    /**
     * Открытый файл книги в архиве. Владелец обязан закрыть поток чтения:
     * вместе с ним закрывается и архив.
     */
    public record BookFile(ZipEntry entry, InputStream content) implements AutoCloseable {

        @Override
        public void close() throws IOException {
            content.close();
        }
    }

    /**
     * Открывает файл книги в её архиве.
     *
     * @throws IllegalStateException каталог с книгами не настроен
     * @throws FileNotFoundException  у книги не задан архив, архива нет или файла нет в нём
     * @throws IOException            ошибка чтения архива
     */
    public BookFile openBookFile(BookEntity book) throws IOException {
        ZipFile zipFile = new ZipFile(resolveArchive(book.getArchivePath()).toFile());
        try {
            ZipEntry entry = findZipEntry(zipFile, book.getFilePath() + "." + book.getFormat());
            if (entry == null) {
                throw new FileNotFoundException("Файл книги не найден в архиве");
            }
            return new BookFile(entry, new ZipFileEntryStream(zipFile, zipFile.getInputStream(entry)));
        } catch (IOException | RuntimeException e) {
            zipFile.close();
            throw e;
        }
    }

    /**
     * Полный путь к архиву внутри каталога книг.
     *
     * @throws FileNotFoundException архив не задан, выходит за пределы каталога
     *                              книг или его нет на диске
     */
    Path resolveArchive(String archivePath) throws FileNotFoundException {
        if (archivePath == null || archivePath.isBlank()) {
            throw new FileNotFoundException("Не указан архив книги");
        }
        Path directory = booksDirectory();
        Path archive;
        try {
            archive = directory.resolve(archivePath).normalize();
        } catch (InvalidPathException e) {
            throw new FileNotFoundException("Недопустимый путь к архиву книги");
        }
        // Выход за пределы каталога книг невозможен: «..» и абсолютный путь отклоняются
        if (!archive.startsWith(directory)) {
            log.warn("Путь архива выходит за пределы каталога книг: {}", archivePath);
            throw new FileNotFoundException("Архив книги не найден");
        }
        if (!Files.isRegularFile(archive)) {
            log.error("Архив не найден: {}", archive);
            throw new FileNotFoundException("Архив книги не найден");
        }
        return archive;
    }

    /**
     * Каталог с книгами: inpx.book-directory, если задан, иначе каталог INPX-файла
     *
     * @throws IllegalStateException не задан ни один из путей
     */
    private Path booksDirectory() {
        String bookDirectory = inpxProperties.getBookDirectory();
        String inpxPath = inpxProperties.getFilePath();
        if (bookDirectory != null && !bookDirectory.isBlank()) {
            return Paths.get(bookDirectory).toAbsolutePath().normalize();
        }
        if (inpxPath != null && !inpxPath.isBlank()) {
            return Paths.get(inpxPath).toAbsolutePath().normalize().getParent();
        }
        throw new IllegalStateException(
                "Не задан ни inpx.book-directory, ни inpx.file-path");
    }

    /**
     * Ищет файл в архиве, перебирая варианты разделителей пути
     */
    private static ZipEntry findZipEntry(ZipFile zipFile, String filePath) {
        ZipEntry entry = zipFile.getEntry(filePath);
        if (entry == null) {
            // Пробуем с обратными слешами
            entry = zipFile.getEntry(filePath.replace("/", "\\"));
        }
        if (entry == null) {
            // Пробуем с прямыми слешами
            entry = zipFile.getEntry(filePath.replace("\\", "/"));
        }
        return entry;
    }

    /**
     * Поток чтения из архива: при закрытии закрывает и сам ZipFile
     */
    private static class ZipFileEntryStream extends FilterInputStream {
        private final ZipFile zipFile;

        ZipFileEntryStream(ZipFile zipFile, InputStream in) {
            super(in);
            this.zipFile = zipFile;
        }

        @Override
        public void close() throws IOException {
            try {
                super.close();
            } finally {
                zipFile.close();
            }
        }
    }
}
