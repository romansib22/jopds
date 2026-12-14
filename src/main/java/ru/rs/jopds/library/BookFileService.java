package ru.rs.jopds.library;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import ru.rs.jopds.catalog.BookEntity;
import ru.rs.jopds.catalog.BookRepository;
import ru.rs.jopds.library.BookArchiveService.BookFile;
import ru.rs.jopds.shared.web.ApiException;

import java.io.BufferedOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Файлы книг каталога: доступ к книге, её файлу в архиве и скачиванию.
 * Любой отказ — {@link ApiException} с кодом ответа и текстом для пользователя
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class BookFileService {

    private static final String FB2_FORMAT = "fb2";

    private final BookRepository bookRepository;
    private final BookArchiveService bookArchiveService;

    /** Файл для ответа: имя вложения, размер (-1, если неизвестен) и поток, который закрывает получатель */
    public record Download(String fileName, long size, InputStream content) {
    }

    /** Книга каталога; такой книги нет — 404 */
    public BookEntity requireBook(long bookId) {
        return bookRepository.findById(bookId).orElseThrow(() -> {
            log.warn("Книга с ID {} не найдена в БД", bookId);
            return ApiException.notFound("Книга не найдена");
        });
    }

    /** Файл книги как есть: поток прямо из архива, книга не читается в память целиком */
    public Download download(BookEntity book) {
        BookFile file = openFile(book);
        return new Download(downloadName(book), file.entry().getSize(), file.content());
    }

    /** Файл fb2, упакованный в zip; другой формат — 400 */
    public Download downloadAsZip(BookEntity book) {
        if (!isFb2(book)) {
            log.debug("Сжатое скачивание запрошено для формата {}", book.getFormat());
            throw new ApiException(HttpStatus.BAD_REQUEST, "Сжатое скачивание доступно только для формата fb2");
        }
        try (BookFile file = openFile(book)) {
            // zip пишется во временный файл и отдаётся из него потоком:
            // в памяти держится только буфер упаковки
            Path tempZip = Files.createTempFile("jopds-download-", ".zip");
            boolean handedOff = false;
            try {
                writeZip(tempZip, file, bookFileName(book) + "." + FB2_FORMAT);
                // Отдаём готовый zip из временного файла; DELETE_ON_CLOSE удалит его,
                // когда Spring закроет поток после отправки ответа
                long zipSize = Files.size(tempZip);
                InputStream content = Files.newInputStream(tempZip, StandardOpenOption.DELETE_ON_CLOSE);
                handedOff = true;
                return new Download(bookFileName(book) + "." + FB2_FORMAT + ".zip", zipSize, content);
            } finally {
                // Если ответ не был создан (ошибка) — временный файл удаляем сами
                if (!handedOff) {
                    tempZip.toFile().delete();
                }
            }
        } catch (IOException e) {
            log.error("Ошибка при упаковке файла книги {}: {}", book.getId(), e.getMessage(), e);
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Ошибка при упаковке файла книги");
        }
    }

    /**
     * Открытый файл книги; владелец обязан закрыть его вместе с архивом.
     * Отказы {@link BookArchiveService} переводятся в коды ответа
     */
    BookFile openFile(BookEntity book) {
        try {
            return bookArchiveService.openBookFile(book);
        } catch (IllegalStateException e) {
            // Каталог книг не настроен — подсказка в тексте исключения
            log.error("Каталог книг не настроен: {}", e.getMessage());
            throw new ApiException(HttpStatus.BAD_REQUEST, e.getMessage());
        } catch (FileNotFoundException e) {
            log.error("Файл книги {} недоступен: {}", book.getId(), e.getMessage());
            throw ApiException.notFound(e.getMessage());
        } catch (IOException e) {
            log.error("Ошибка при чтении файла книги {}: {}", book.getId(), e.getMessage(), e);
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Ошибка при чтении файла книги");
        }
    }

    static boolean isFb2(BookEntity book) {
        return book.getFormat() != null && FB2_FORMAT.equalsIgnoreCase(book.getFormat());
    }

    private static void writeZip(Path tempZip, BookFile file, String entryName) throws IOException {
        try (ZipOutputStream zip = new ZipOutputStream(
                new BufferedOutputStream(Files.newOutputStream(tempZip)))) {
            ZipEntry entry = new ZipEntry(entryName);
            if (file.entry().getSize() >= 0) {
                entry.setSize(file.entry().getSize());
            }
            zip.putNextEntry(entry);
            file.content().transferTo(zip);
            zip.closeEntry();
        }
    }

    /** Имя файла для скачивания: [номер серии.]Название.формат */
    private static String downloadName(BookEntity book) {
        String name = bookFileName(book);
        String format = book.getFormat().toLowerCase(Locale.ROOT);
        // Название книги само может заканчиваться расширением — второе не добавляем
        return name.toLowerCase(Locale.ROOT).endsWith("." + format) ? name : name + "." + format;
    }

    /** Имя файла книги без расширения: номер серии + название */
    private static String bookFileName(BookEntity book) {
        String fileName = book.getTitle();
        // Если книга из серии, добавляем номер серии
        if (book.getSeries() != null && !book.getSeries().isEmpty() && book.getSeriesNumber() != null) {
            String seriesNumber = book.getSeriesNumber().toString();
            if (seriesNumber.length() == 1) {
                seriesNumber = "0" + seriesNumber;
            }
            fileName = seriesNumber + "." + fileName;
        }
        return sanitizeFileName(fileName);
    }

    /** Очищает имя файла от символов, недопустимых в файловой системе */
    private static String sanitizeFileName(String fileName) {
        if (fileName == null || fileName.trim().isEmpty()) {
            return "book";
        }
        return fileName.replaceAll("[<>:\"/\\|?*]", "_")
                .replaceAll("\\s+", " ")
                .trim();
    }
}
