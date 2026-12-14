package ru.rs.jopds.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Конфигурация INPX-каталога: где лежат файлы и как читается импорт
 */
@Data
@Component
@ConfigurationProperties(prefix = "inpx")
public class InpxProperties {

    /**
     * Полный путь к INPX-файлу ({@code inpx.file-path}). Каталог этого файла —
     * каталог архивов с книгами, если не задан {@code inpx.book-directory}
     */
    private String filePath;

    /**
     * Путь к каталогу с zip-архивами книг ({@code inpx.book-directory}) —
     * книги скачиваются из них
     */
    private String bookDirectory;

    /**
     * Минимум книг в INPX-файле, при котором каталог заменяется ({@code inpx.import-min-books}).
     * Защита от подмены каталога пустым или оборванным файлом.
     */
    private int importMinBooks = 1;

    /**
     * Сколько книг читается из INPX и сохраняется за один заход ({@code inpx.import-batch-size})
     */
    private int importBatchSize = 5000;
}
