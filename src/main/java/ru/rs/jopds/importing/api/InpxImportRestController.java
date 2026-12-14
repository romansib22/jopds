package ru.rs.jopds.importing.api;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import ru.rs.jopds.importing.InpxImportService;
import ru.rs.jopds.importing.InpxImportService.ImportStart;
import ru.rs.jopds.importing.ScanStatus;
import ru.rs.jopds.importing.ScanStatusService;

/**
 * REST API переимпорта каталога (страница администрирования):
 * запуск импорта INPX-файла из настроек и статус импорта
 */
@RestController
@RequestMapping("/api/inpx")
@RequiredArgsConstructor
public class InpxImportRestController {

    private final ScanStatusService scanStatusService;
    private final InpxImportService inpxImportService;

    /**
     * Запускает импорт INPX-файла из настроек в фоне: запрос возвращается сразу,
     * ход и ошибки импорта — в статусе
     */
    @PostMapping("/import")
    public ResponseEntity<String> importCatalog() {
        ImportStart importStart;
        try {
            importStart = inpxImportService.startImport();
        } catch (RuntimeException e) {
            // Задача не стартовала и флаг уже освобождён сервисом
            return ResponseEntity.internalServerError()
                .body("Не удалось запустить сканирование: " + e.getMessage());
        }
        return switch (importStart) {
            case NOT_CONFIGURED -> ResponseEntity.badRequest().body("Не задан путь к inpx-файлу");
            case ALREADY_RUNNING -> ResponseEntity.status(409).body("Сканирование уже выполняется. Пожалуйста, подождите.");
            case STARTED -> ResponseEntity.accepted().body("Сканирование запущено. Дождитесь завершения.");
        };
    }

    /**
     * Проверяет статус процесса сканирования
     */
    @GetMapping("/import/status")
    public ResponseEntity<ScanStatus> getScanStatus() {
        return ResponseEntity.ok(scanStatusService.getStatus());
    }
}
