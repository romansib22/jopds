package ru.rs.jopds.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Файл .env: строки KEY=value в UTF-8, подключение штатным импортом конфигурации
 */
class DotenvPropertySourceLoaderTest {

    /** Метка порядка байтов в начале файла */
    private static final String BYTE_ORDER_MARK = String.valueOf((char) 0xFEFF);

    private final DotenvPropertySourceLoader loader = new DotenvPropertySourceLoader();

    @Test
    void readsUtf8Lines() throws IOException {
        String env = BYTE_ORDER_MARK + "BOOKS=C:/Книги/фб2\n"
                + "# комментарий\n"
                + "\n"
                + "   SPACED =  значение с пробелами  \n"
                + "QUOTED=\"в кавычках\"\n"
                + "SINGLE='одиночные'\n"
                + "EMPTY=\n"
                + "LONE_QUOTE=\"\n"
                + "без знака равенства\n";

        Map<?, ?> properties = load(env);

        assertEquals("C:/Книги/фб2", properties.get("BOOKS"));
        assertEquals("значение с пробелами", properties.get("SPACED"));
        assertEquals("в кавычках", properties.get("QUOTED"));
        assertEquals("одиночные", properties.get("SINGLE"));
        assertEquals("", properties.get("EMPTY"));
        assertEquals("\"", properties.get("LONE_QUOTE"));
        assertEquals(6, properties.size());
    }

    @Test
    void missingFileLoadsNothing() throws IOException {
        assertTrue(loader.load("env", new ClassPathResource("no-such-file.env")).isEmpty());
        assertArrayEquals(new String[]{"env"}, loader.getFileExtensions());
    }

    /** spring.config.import находит загрузчик по расширению .env и читает файл как UTF-8 */
    @Test
    void springConfigImportReadsDotenvInUtf8(@TempDir Path tempDir) throws IOException {
        Path envFile = tempDir.resolve(".env");
        Files.writeString(envFile, "BOOKS=C:/Книги/фб2\n", StandardCharsets.UTF_8);

        try (ConfigurableApplicationContext context = new SpringApplicationBuilder(EmptyConfiguration.class)
                .web(WebApplicationType.NONE)
                .run("--spring.config.location=optional:file:" + tempDir + "/",
                        "--spring.config.import=optional:file:" + envFile)) {
            assertEquals("C:/Книги/фб2", context.getEnvironment().getProperty("BOOKS"));
        }
    }

    private Map<?, ?> load(String env) throws IOException {
        List<PropertySource<?>> sources = loader.load("env",
                new ByteArrayResource(env.getBytes(StandardCharsets.UTF_8)));
        assertEquals(1, sources.size());
        return ((MapPropertySource) sources.get(0)).getSource();
    }

    @Configuration(proxyBeanMethods = false)
    static class EmptyConfiguration {
    }
}
