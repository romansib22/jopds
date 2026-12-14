package ru.rs.jopds.support;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.IntStream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Сборка тестового INPX-файла (ZIP со structure.info и одним .inp файлом).
 */
public final class InpxTestArchive {

    /** Колонки INP-файла в том порядке, который задаёт structure.info */
    public static final String STRUCTURE = String.join("\n",
            "Authors", "Genres", "Title", "Series", "SeriesNumber", "FilePath",
            "FileSize", "LibId", "Del", "Format", "Date", "Language", "AdditionalInfo");

    private InpxTestArchive() {
    }

    /**
     * Одна строка INP-файла — одна книга.
     *
     * @param authors  авторы через двоеточие, «Фамилия,Имя,Отчество»; как в реальных INP,
     *                 список завершается двоеточием (см. {@link #bookOf})
     * @param genres   коды жанров через точку с запятой
     * @param filePath путь к файлу книги внутри архива, без расширения
     */
    public record InpBook(String authors, String genres, String title, String series, String seriesNumber,
                          String filePath, String fileSize, String format, String date, String language) {

        /** Книга с типичными значениями: fb2, русский, без серии и жанров; файл в архиве назван по названию */
        public static InpBook book(String authors, String title) {
            return new InpBook(authors, "", title, "", "", title, "1000", "fb2", "2024-01-01", "ru");
        }

        /** Книга одного автора — как в реальных INP: «Фамилия,Имя,Отчество:» */
        public static InpBook bookOf(String lastName, String firstName, String middleName, String title) {
            return book(lastName + "," + firstName + "," + middleName + ":", title);
        }

        String toLine() {
            // LibId пустой, Del = 0 (книга не удалена), AdditionalInfo пустой — как в реальных INP
            return String.join("\t", authors, genres, title, series, seriesNumber, filePath, fileSize,
                    "", "0", format, date, language, "");
        }
    }

    /** Книги «Книга 1» … «Книга N» */
    public static List<InpBook> simpleBooks(int count) {
        return IntStream.rangeClosed(1, count)
                .mapToObj(i -> InpBook.book("Автор,Автор,Автор:", "Книга " + i))
                .toList();
    }

    public static void write(Path inpx, List<InpBook> books) throws IOException {
        StringBuilder inp = new StringBuilder();
        for (InpBook book : books) {
            inp.append(book.toLine()).append('\n');
        }
        try (ZipOutputStream zos = new ZipOutputStream(Files.newOutputStream(inpx), StandardCharsets.UTF_8)) {
            zos.putNextEntry(new ZipEntry("structure.info"));
            zos.write(STRUCTURE.getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
            zos.putNextEntry(new ZipEntry("test.inp"));
            zos.write(inp.toString().getBytes(StandardCharsets.UTF_8));
            zos.closeEntry();
        }
    }
}
