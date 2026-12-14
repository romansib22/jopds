package ru.rs.jopds.importing;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import ru.rs.jopds.config.InpxProperties;

import java.nio.file.Path;
import java.util.concurrent.Executor;

/**
 * Фоновый импорт INPX-каталога.
 * Импорт стриминговый: книги читаются из архива и сохраняются в БД порциями
 * (inpx.import-batch-size штук), весь каталог никогда не находится в памяти целиком.
 *
 * Захват флага сканирования и постановка задачи исполнителю — в одном месте
 * ({@link #submit}): флаг занят ровно с момента принятия задачи до её завершения.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InpxImportService {

    /** Исход запуска импорта */
    public enum ImportStart {
        /** Задача принята исполнителем */
        STARTED,
        /** Уже идёт другой импорт */
        ALREADY_RUNNING,
        /** Путь к INPX-файлу не настроен */
        NOT_CONFIGURED
    }

    private final InpxReaderService inpxReaderService;
    private final CatalogImportService catalogImportService;
    private final CatalogStagingService catalogStagingService;
    private final ScanStatusService scanStatusService;
    private final InpxProperties inpxProperties;
    /** Единственный исполнитель импортов; имя поля совпадает с именем бина */
    private final Executor scanTaskExecutor;

    /**
     * Запускает импорт INPX-файла, путь к которому задан в настройках.
     * Ошибки импорта доступны через {@link ScanStatusService#getStatus()}.
     */
    public ImportStart startImport() {
        String filePath = inpxProperties.getFilePath();
        if (filePath == null || filePath.isBlank()) {
            return ImportStart.NOT_CONFIGURED;
        }
        return submit(() -> runImport(Path.of(filePath), filePath));
    }

    /**
     * Захватывает флаг сканирования и ставит задачу исполнителю.
     *
     * @throws RuntimeException исполнитель отклонил задачу (флаг при этом освобождён)
     */
    private ImportStart submit(Runnable task) {
        if (!scanStatusService.tryStartScan()) {
            return ImportStart.ALREADY_RUNNING;
        }
        try {
            scanTaskExecutor.execute(() -> {
                // catch Throwable: флаг обязан освободиться при любом исходе, иначе все
                // последующие запуски будут отклоняться до перезапуска приложения
                try {
                    task.run();
                } catch (Throwable e) {
                    failImport(e);
                }
            });
        } catch (RuntimeException e) {
            // Задача не стартовала (например, исполнитель отклонил её)
            failImport(e);
            throw e;
        }
        return ImportStart.STARTED;
    }

    /**
     * Стриминговый импорт: батчи книг передаются из читателя прямо в сохранение,
     * минуя промежуточный список всех книг. До замены таблиц рабочий каталог
     * не трогается — при любой ошибке читатели продолжают видеть старый каталог.
     *
     * @throws RuntimeException ошибка чтения архива или сохранения: каталог не меняется
     */
    private void runImport(Path inpxPath, String statusFilePath) {
        long startTime = System.currentTimeMillis();
        log.info("Запуск фонового сканирования INPX: {}", inpxPath);

        ImportContext context = catalogImportService.startImport();
        long[] saved = {0};
        InpxReaderService.ReadResult read = inpxReaderService.streamInpxFile(inpxPath, batch -> {
            catalogImportService.saveBatch(batch, context);
            saved[0] += batch.size();
            log.info("Сохранён батч: {} книг (всего: {})", batch.size(), saved[0]);
        }, inpxProperties.getImportBatchSize());

        // Пустой или оборванный файл не должен затирать рабочий каталог
        int minBooks = inpxProperties.getImportMinBooks();
        if (read.books() < minBooks) {
            throw new IllegalStateException("Прочитано книг: " + read.books()
                    + " — меньше минимума (" + minBooks + "). Каталог не изменён.");
        }

        catalogImportService.finishImport(context, read.books(), statusFilePath);

        long elapsedMs = System.currentTimeMillis() - startTime;
        log.info("Фоновое сканирование завершено: {} книг за {} минут", read.books(), elapsedMs / 60000);
        String message = "Импортировано книг: " + read.books();
        if (read.skipped() > 0) {
            message += ", пропущено строк: " + read.skipped();
        }
        scanStatusService.completeSuccess(message);
    }

    /**
     * Фиксирует ошибку импорта: отбрасывает staging-таблицы и освобождает флаг
     * «идёт импорт», записывая причину сбоя в статус
     */
    private void failImport(Throwable e) {
        log.error("Ошибка при фоновом сканировании: {}", e.getMessage(), e);
        try {
            catalogStagingService.dropTables();
        } catch (RuntimeException dropFailure) {
            // Например, база недоступна: тогда это уже и есть ошибка импорта,
            // а staging будет пересоздан при следующем запуске
            log.warn("Не удалось удалить staging-таблицы: {}", dropFailure.getMessage());
        }
        String reason = e.getMessage() != null ? e.getMessage() : e.toString();
        scanStatusService.completeError("Ошибка при импорте: " + reason);
    }
}
