package ru.rs.jopds.config;

import org.springframework.boot.env.PropertySourceLoader;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.Resource;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Читает файл {@code .env} (строки {@code KEY=value} в UTF-8) как источник свойств.
 *
 * Файл подключается в application.yml директивой spring.config.import, то есть
 * штатным механизмом конфигурации Spring Boot: значения из {@code .env} не перекрывают
 * переменные окружения и не попадают в лог.
 *
 * Встроенный загрузчик {@code .properties} не годится: он читает файл в ISO-8859-1
 * и портит кириллицу в путях к каталогу книг. Отсутствующий файл — не ошибка:
 * импорт в application.yml объявлен как optional.
 */
public class DotenvPropertySourceLoader implements PropertySourceLoader {

    /** Метка порядка байтов в начале файла, сохранённого в Блокноте */
    private static final String BYTE_ORDER_MARK = String.valueOf((char) 0xFEFF);

    @Override
    public String[] getFileExtensions() {
        return new String[]{"env"};
    }

    @Override
    public List<PropertySource<?>> load(String name, Resource resource) throws IOException {
        if (!resource.exists()) {
            return List.of();
        }
        Map<String, Object> properties = new LinkedHashMap<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(resource.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            boolean firstLine = true;
            while ((line = reader.readLine()) != null) {
                if (firstLine) {
                    line = stripByteOrderMark(line);
                    firstLine = false;
                }
                readLine(line, properties);
            }
        }
        return List.of(new MapPropertySource(name, properties));
    }

    /** Пустые строки и комментарии (со #) пропускаются; парные кавычки вокруг значения снимаются */
    private static void readLine(String line, Map<String, Object> properties) {
        line = line.trim();
        if (line.isEmpty() || line.charAt(0) == '#') {
            return;
        }
        int separator = line.indexOf('=');
        if (separator <= 0) {
            return;
        }
        String value = line.substring(separator + 1).trim();
        if (value.length() >= 2 && (value.startsWith("\"") && value.endsWith("\"")
                || value.startsWith("'") && value.endsWith("'"))) {
            value = value.substring(1, value.length() - 1);
        }
        properties.put(line.substring(0, separator).trim(), value);
    }

    private static String stripByteOrderMark(String line) {
        return line.startsWith(BYTE_ORDER_MARK) ? line.substring(1) : line;
    }
}
