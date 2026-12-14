package ru.rs.jopds.importing;

/**
 * Статус процесса сканирования INPX.
 *
 * @param scanning идёт ли импорт прямо сейчас
 * @param message  результат последнего завершённого импорта (успех)
 * @param error    причина сбоя последнего импорта
 */
public record ScanStatus(boolean scanning, String message, String error) {
}
