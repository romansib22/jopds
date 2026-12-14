package ru.rs.jopds.importing;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.concurrent.atomic.AtomicReference;

/**
 * Состояние импорта каталога: идёт ли импорт и чем закончился предыдущий.
 */
@Slf4j
@Service
public class ScanStatusService {

    private static final ScanStatus IDLE = new ScanStatus(false, null, null);

    /** Один атомарный объект вместо флага и двух отдельных полей: статус всегда согласован */
    private final AtomicReference<ScanStatus> status = new AtomicReference<>(IDLE);

    /**
     * Захватывает флаг сканирования. true возвращается ровно одному потоку:
     * пока импорт не завершится (успехом или ошибкой), остальные запуски отклоняются.
     */
    public boolean tryStartScan() {
        ScanStatus previous = status.getAndUpdate(current -> current.scanning() ? current : new ScanStatus(true, null, null));
        if (previous.scanning()) {
            return false;
        }
        log.debug("Сканирование запущено");
        return true;
    }

    /**
     * Завершает сканирование с успешным результатом
     */
    public void completeSuccess(String message) {
        status.set(new ScanStatus(false, message, null));
        log.debug("Сканирование завершено успешно: {}", message);
    }

    /**
     * Завершает сканирование с ошибкой
     */
    public void completeError(String error) {
        status.set(new ScanStatus(false, null, error));
        log.debug("Сканирование завершено с ошибкой: {}", error);
    }

    /**
     * Проверяет, идет ли процесс сканирования
     */
    public boolean isScanning() {
        return status.get().scanning();
    }

    /**
     * Возвращает полный статус сканирования
     */
    public ScanStatus getStatus() {
        return status.get();
    }
}
