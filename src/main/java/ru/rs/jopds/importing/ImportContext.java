package ru.rs.jopds.importing;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import ru.rs.jopds.catalog.BookAuthorEntity;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

/**
 * Состояние одного импорта каталога: сквозные ID и дедупликация авторов между батчами.
 *
 * Раньше жило в мутируемых полях синглтона-маппера — из-за этого импорт
 * нельзя было разбить на батчи (последовательность ID и дедупликация авторов
 * обнулялись бы на каждом батче). Теперь контекст создаётся на импорт
 * и передаётся через все батчи.
 *
 * Поток один — тот, что ведёт импорт: методы не синхронизированы.
 */
@Getter
@RequiredArgsConstructor
public class ImportContext {

    /** Названия жанров по коду; загружается один раз в начале импорта и дальше не меняется */
    private final Map<String, String> genreNames;

    /** Дедупликация авторов по нормализованному full_name (ё → е) в рамках одного импорта */
    private final Map<String, BookAuthorEntity> authorsByName = new HashMap<>();

    /** ID книг и ID авторов — две независимые последовательности, сквозные между батчами */
    private final AtomicLong bookIds = new AtomicLong();
    private final AtomicLong authorIds = new AtomicLong();

    public long nextBookId() {
        return bookIds.getAndIncrement();
    }

    public long nextAuthorId() {
        return authorIds.getAndIncrement();
    }

    /** Новые ID авторов по нормализованному full_name — по ним избранное переносится на новый каталог */
    public Map<String, Long> authorIdsByName() {
        return authorsByName.entrySet().stream()
                .collect(Collectors.toUnmodifiableMap(Map.Entry::getKey, entry -> entry.getValue().getId()));
    }
}
