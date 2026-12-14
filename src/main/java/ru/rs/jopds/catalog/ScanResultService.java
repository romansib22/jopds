package ru.rs.jopds.catalog;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * Результаты сканирования каталога и его размер — то, что показывается на главной странице
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ScanResultService {

    private final ScanResultRepository scanResultRepository;
    private final BookRepository bookRepository;

    /**
     * Что показывается на главной странице: сколько книг в каталоге и когда он
     * обновлялся последним сканированием. Результата сканирования ещё нет —
     * книги считаются по таблице books
     */
    public CatalogSummary getSummary() {
        return scanResultRepository.findFirstByOrderByScanDateDesc()
                .map(scanResult -> new CatalogSummary(scanResult.getBookCount(), scanResult.getScanDate()))
                .orElseGet(() -> new CatalogSummary(bookRepository.count(), null));
    }

    /**
     * @param bookCount книг в каталоге по последнему сканированию
     * @param scanDate  дата последнего сканирования; null — сканирования ещё не было
     */
    public record CatalogSummary(long bookCount, LocalDateTime scanDate) {
    }

    /**
     * Сохраняет результат сканирования в БД
     */
    public void saveScanResult(long bookCount, String filePath) {
        ScanResult scanResult = ScanResult.builder()
                .bookCount(bookCount)
                .scanDate(LocalDateTime.now())
                .filePath(filePath)
                .build();

        scanResultRepository.save(scanResult);
        log.info("Результат сканирования сохранен: {} книг, дата: {}", bookCount, scanResult.getScanDate());
    }
}
