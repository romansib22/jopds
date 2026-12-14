package ru.rs.jopds.importing;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.rs.jopds.catalog.FavoriteAuthorService;
import ru.rs.jopds.catalog.Genre;
import ru.rs.jopds.catalog.GenreRepository;
import ru.rs.jopds.catalog.ScanResultService;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Импорт каталога в БД: подготовка staging-таблиц, запись батчей, атомарная замена.
 * Чтение INPX — {@link InpxReaderService}, запись — {@link CatalogStagingService},
 * ход задания — {@link InpxImportService}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CatalogImportService {

    private final CatalogStagingService stagingService;
    private final GenreRepository genreRepository;
    private final FavoriteAuthorService favoriteAuthorService;
    private final ScanResultService scanResultService;

    /** Преобразование строк каталога в записи таблиц — без состояния, см. {@link ImportBookMapper} */
    private final ImportBookMapper bookMapper = new ImportBookMapper();

    /**
     * Начинает импорт каталога: готовит staging-таблицы (рабочие таблицы
     * не трогаются — до конца импорта читатели видят старый каталог)
     * и контекст импорта (справочник жанров загружается один раз).
     * Возвращает контекст, который нужно передавать в каждый saveBatch и в finishImport.
     */
    public ImportContext startImport() {
        long startTime = System.currentTimeMillis();
        stagingService.prepareTables();
        log.info("Staging-таблицы подготовлены за {} мс", System.currentTimeMillis() - startTime);
        return new ImportContext(genreNames());
    }

    /**
     * Сохраняет один батч книг в staging-таблицы (стриминговый импорт:
     * весь каталог никогда не находится в памяти целиком).
     * Батч пишется одной транзакцией на все четыре таблицы: при сбое
     * в staging не остаётся половины батча.
     */
    @Transactional
    public void saveBatch(List<InpxBook> batch, ImportContext context) {
        stagingService.insertBatch(bookMapper.map(batch, context));
    }

    /**
     * Завершает импорт: атомарно заменяет рабочие таблицы на staging,
     * переназначает избранное на новые ID авторов и фиксирует результат сканирования.
     */
    @Transactional
    public void finishImport(ImportContext context, long bookCount, String filePath) {
        stagingService.swapTables();
        // Избранное переназначается только после успешной замены таблиц: при сбое импорта
        // оно продолжает указывать на авторов старого каталога
        favoriteAuthorService.remapToNewCatalog(context.authorIdsByName());
        scanResultService.saveScanResult(bookCount, filePath);
    }

    private Map<String, String> genreNames() {
        return genreRepository.findAll().stream()
                .collect(Collectors.toUnmodifiableMap(Genre::getCode, Genre::getGenre));
    }
}
