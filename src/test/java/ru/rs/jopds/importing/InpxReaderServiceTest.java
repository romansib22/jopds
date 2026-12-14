package ru.rs.jopds.importing;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import ru.rs.jopds.support.InpxTestArchive;
import ru.rs.jopds.support.InpxTestArchive.InpBook;

import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class InpxReaderServiceTest {

    @Test
    void parseAuthors() {
        InpxReaderService service = new InpxReaderService();
        List<BookAuthor> result = service.parseAuthors("Бабкин,Михаил,Александрович:Белянин,Андрей,Олегович:Кош,Алекс,:Перумов,Ник,:Пехов,Алексей,Юрьевич:", "[;:]");
        assertEquals(5, result.size());
        assertEquals("бабкин", result.get(0).lastName());
        assertEquals("михаил", result.get(0).firstName());
        assertEquals("александрович", result.get(0).middleName());
        assertEquals("Бабкин Михаил Александрович", result.get(0).fullName());
        assertEquals("кош", result.get(2).lastName());
        assertEquals("алекс", result.get(2).firstName());
        assertEquals("", result.get(2).middleName());
        assertEquals("Кош Алекс", result.get(2).fullName());
    }

    /**
     * Стриминговое чтение: книги отдаются батчами заданного размера,
     * последний батч — остаток; общее количество не теряется
     */
    @Test
    void streamInpxFileBatchesAndTotal(@TempDir Path tempDir) throws IOException {
        Path inpx = tempDir.resolve("test.inpx");
        InpxTestArchive.write(inpx, InpxTestArchive.simpleBooks(5));

        InpxReaderService service = new InpxReaderService();
        List<Integer> batchSizes = new ArrayList<>();
        List<InpxBook> allBooks = new ArrayList<>();

        InpxReaderService.ReadResult total = service.streamInpxFile(inpx, batch -> {
            batchSizes.add(batch.size());
            allBooks.addAll(batch);
        }, 2);

        assertEquals(new InpxReaderService.ReadResult(5, 0), total);
        assertEquals(List.of(2, 2, 1), batchSizes);
        assertEquals(5, allBooks.size());
        assertEquals("Книга 1", allBooks.get(0).title());
        assertEquals("Книга 5", allBooks.get(4).title());
    }

    /**
     * Сбой потребителя батча (сохранения в БД) — не «битая строка»: исключение
     * пробрасывается, а батч не пересылается повторно с каждой следующей строкой файла
     */
    @Test
    void consumerFailurePropagates(@TempDir Path tempDir) throws IOException {
        Path inpx = tempDir.resolve("test.inpx");
        InpxTestArchive.write(inpx, InpxTestArchive.simpleBooks(5));

        InpxReaderService service = new InpxReaderService();
        List<Integer> batchSizes = new ArrayList<>();

        assertThrows(IllegalStateException.class, () -> service.streamInpxFile(inpx, batch -> {
            batchSizes.add(batch.size());
            throw new IllegalStateException("сбой сохранения");
        }, 2));

        assertEquals(List.of(2), batchSizes);
    }

    /**
     * Строка авторов на карточке собирается из распарсенных имён: список без
     * завершающего двоеточия не обрезается, два автора разделяются запятой
     */
    @Test
    void authorsStringFollowsParsedAuthors(@TempDir Path tempDir) throws IOException {
        Path inpx = tempDir.resolve("test.inpx");
        InpxTestArchive.write(inpx, List.of(
                InpBook.book("Булгаков,Михаил,Афанасьевич", "Мастер и Маргарита"),
                InpBook.book("Перумов,Ник,:Пехов,Алексей,Юрьевич:", "Мальчик и тьма"),
                // Без автора книга терялась молча (ошибка парсинга глоталась) — теперь пропускается и считается
                InpBook.book("", "Книга без автора")));

        InpxReaderService service = new InpxReaderService();
        List<InpxBook> books = new ArrayList<>();

        InpxReaderService.ReadResult result = service.streamInpxFile(inpx, books::addAll, 100);

        assertEquals(new InpxReaderService.ReadResult(2, 1), result);
        assertEquals(List.of("Булгаков Михаил Афанасьевич", "Перумов Ник, Пехов Алексей Юрьевич"),
                books.stream().map(InpxBook::authorsString).toList());
    }
}
