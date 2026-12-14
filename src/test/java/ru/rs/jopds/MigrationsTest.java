package ru.rs.jopds;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationInfo;
import org.flywaydb.core.api.output.ValidateResult;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import ru.rs.jopds.support.AbstractIntegrationTest;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Схема в тестах — та же, что у приложения: все миграции применены и прошли валидацию,
 * поисковые индексы на месте
 */
class MigrationsTest extends AbstractIntegrationTest {

    @Autowired
    private Flyway flyway;

    @Autowired
    private DataSource dataSource;

    @Test
    void everyMigrationScriptIsAppliedAndValid() throws IOException {
        Set<String> applied = new TreeSet<>();
        for (MigrationInfo migration : flyway.info().applied()) {
            if (migration.getVersion() != null) {
                applied.add(migration.getVersion().getVersion());
            }
        }

        assertEquals(scriptVersions(), applied, "Применённые миграции не совпадают со скриптами в classpath");

        ValidateResult validation = flyway.validateWithResult();
        assertTrue(validation.validationSuccessful,
                () -> "Миграции не прошли валидацию: " + validation.invalidMigrations);
    }

    @Test
    void searchIndexesAreInPlace() {
        assertEquals(Set.of("PRIMARY", "idx_title", "idx_series", "idx_language", "idx_format", "idx_title_ft"),
                indexNames("books"));
        assertEquals(Set.of("PRIMARY", "idx_last_name", "idx_first_name", "idx_middle_name", "idx_last_name_ft",
                "idx_full_name"), indexNames("book_author"));
        assertEquals(Set.of("PRIMARY", "idx_book_id", "idx_author_id"), indexNames("book_to_author"));
        assertEquals(Set.of("PRIMARY", "idx_book_to_genre_book_id"), indexNames("book_to_genre"));
        assertEquals(Set.of("PRIMARY", "uc_favorite_author", "idx_favorite_author_book_author_id"),
                indexNames("favorite_author"));
    }

    /** Каталог заменяется импортом целиком — внешних ключей в его таблицах быть не должно */
    @Test
    void catalogTablesHaveNoForeignKeys() {
        assertEquals(0L, oneLong(
                "select count(*) from information_schema.referential_constraints "
                        + "where constraint_schema = database() "
                        + "and table_name in ('books', 'book_author', 'book_to_author', 'book_to_genre')"));
    }

    /** Справочник жанров, через который импорт раскодирует коды из INPX */
    @Test
    void genresAreSeeded() {
        assertEquals("Фэнтези", oneString("select genre from genre where code = 'sf_fantasy'"));
        assertEquals("Классическая проза", oneString("select genre from genre where code = 'prose_classic'"));
    }

    /** Роли, под которыми приложение создаёт пользователей: admin при первом старте — с ролью ADMIN */
    @Test
    void rolesAreSeeded() {
        assertEquals(List.of("ADMIN", "USER"),
                jdbcTemplate.queryForList("select name from roles order by name", String.class));
    }

    /**
     * Обновление с 1.1.0: на такой базе роли уже создал DataInitializer при старте, индекса
     * ещё нет. V15, выполненная по готовой схеме, не падает и ничего не дублирует
     */
    @Test
    void lastMigrationIsHarmlessOnDatabaseOfPreviousVersion() throws Exception {
        try (Connection connection = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new EncodedResource(
                    new ClassPathResource("db/migration/V15__Add_missing_indexes_and_roles.sql"), StandardCharsets.UTF_8));
        }

        assertEquals(List.of("ADMIN", "USER"),
                jdbcTemplate.queryForList("select name from roles order by name", String.class));
        assertEquals(1L, oneLong("select count(*) from information_schema.statistics "
                + "where table_schema = database() and table_name = 'book_author' and index_name = 'idx_full_name'"));
    }

    private static Set<String> scriptVersions() throws IOException {
        Resource[] scripts = new PathMatchingResourcePatternResolver()
                .getResources("classpath:db/migration/V*.sql");
        return Arrays.stream(scripts)
                .map(Resource::getFilename)
                .map(name -> name.replaceFirst("^V(\\d+)__.*$", "$1"))
                .collect(TreeSet::new, Set::add, Set::addAll);
    }
}
