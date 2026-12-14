package ru.rs.jopds.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Каталог с файлами, доступными приложению в интеграционных тестах:
 * INPX-файл импорта и архивы с книгами.
 *
 * Один на JVM: путь к каталогу фиксируется в контексте при старте
 * (inpx.file-path, inpx.book-directory), поэтому тесты не создают новые
 * каталоги, а перезаписывают файлы в этом.
 */
public final class TestFiles {

    public static final Path DIR = createTempDirectory(null, "jopds-test-files");

    /** INPX-файл, на который смотрит админка (inpx.file-path) */
    public static final Path INPX = DIR.resolve("catalog.inpx");

    /**
     * Архив с книгами, на который ссылается импорт: archive_path получается из имени
     * .inp-файла в INPX («test.inp» → «test.zip»)
     */
    public static final Path BOOK_ZIP = DIR.resolve("test.zip");

    /**
     * Каталог-сосед вне {@link #DIR}: книга не должна доставать файлы отсюда,
     * даже если путь к архиву в её карточке указывает сюда
     */
    public static final Path OUTSIDE_DIR = createTempDirectory(DIR.getParent(), "jopds-outside");

    static {
        // Лучшее усилие: открытые приложением файлы Windows удалить не даст
        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            deleteQuietly(DIR);
            deleteQuietly(OUTSIDE_DIR);
        }));
    }

    private TestFiles() {
    }

    /** Перезаписывает {@link #INPX} заданными книгами */
    public static void writeInpx(List<InpxTestArchive.InpBook> books) {
        try {
            InpxTestArchive.write(INPX, books);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Пишет архив с fb2-файлами в {@link #DIR}: имя файла внутри архива → содержимое */
    public static void writeBookZip(String zipName, Map<String, String> fb2ByEntry) {
        writeBookZip(DIR.resolve(zipName), fb2ByEntry);
    }

    /** Пишет архив с fb2-файлами по заданному пути: имя файла внутри архива → содержимое */
    public static void writeBookZip(Path zip, Map<String, String> fb2ByEntry) {
        try (ZipOutputStream zos = new ZipOutputStream(
                Files.newOutputStream(zip), StandardCharsets.UTF_8)) {
            for (Map.Entry<String, String> entry : fb2ByEntry.entrySet()) {
                zos.putNextEntry(new ZipEntry(entry.getKey()));
                zos.write(entry.getValue().getBytes(StandardCharsets.UTF_8));
                zos.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Минимальный валидный fb2 с аннотацией */
    public static String fb2(String title, String annotation) {
        return """
                <?xml version="1.0" encoding="UTF-8"?>
                <FictionBook xmlns="http://www.gribuser.ru/xml/fictionbook/2.0">
                  <description>
                    <title-info>
                      <book-title>%s</book-title>
                      <annotation>%s</annotation>
                    </title-info>
                  </description>
                  <body><section><p>Текст</p></section></body>
                </FictionBook>
                """.formatted(title, annotation);
    }

    /** @param parent родительский каталог, null — системный временный каталог */
    private static Path createTempDirectory(Path parent, String prefix) {
        try {
            return parent == null ? Files.createTempDirectory(prefix) : Files.createTempDirectory(parent, prefix);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void deleteQuietly(Path directory) {
        try (Stream<Path> paths = Files.walk(directory)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
        } catch (IOException ignored) {
            // каталог останется во временной папке
        }
    }
}
