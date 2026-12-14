package ru.rs.jopds;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.ConfigurableEnvironment;
import ru.rs.jopds.support.AbstractIntegrationTest;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Файл .env в рабочем каталоге содержит реквизиты рабочей базы — в тестовом профиле
 * он не читается
 */
class EnvFileIsolationTest extends AbstractIntegrationTest {

    @Autowired
    private ConfigurableEnvironment environment;

    @Test
    void testProfileDoesNotReadDotenv() {
        assumeTrue(Files.exists(Path.of(".env")), "В рабочем каталоге нет .env — проверять нечего");

        assertTrue(environment.getPropertySources().stream()
                .noneMatch(source -> source.getName().contains(".env")), "Источники конфигурации содержат .env");
    }
}
