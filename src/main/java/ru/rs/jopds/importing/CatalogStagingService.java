package ru.rs.jopds.importing;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.rs.jopds.catalog.BookAuthorEntity;
import ru.rs.jopds.catalog.BookEntity;
import ru.rs.jopds.catalog.BookToAuthor;
import ru.rs.jopds.catalog.BookToGenre;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;

/**
 * Запись каталога в БД на этапе импорта.
 *
 * Импорт идёт в staging-таблицы (*_staging), рабочие таблицы при этом
 * не затрагиваются — пользователи до конца импорта видят старый каталог.
 * В конце импорта таблицы меняются местами одной атомарной операцией
 * RENAME TABLE (см. {@link #swapTables()}): либо каталог заменён целиком,
 * либо (при любом сбое) остался прежним — частично заполненного каталога не бывает.
 *
 * ВНИМАНИЕ: методы вставляют именно в staging-таблицы — это единственный
 * путь записи каталога.
 */
@Slf4j
@RequiredArgsConstructor
@Repository
public class CatalogStagingService {

    /** Каталог: staging-таблица и её рабочая пара */
    private static final String[][] CATALOG_TABLES = {
            {"books_staging", "books"},
            {"book_author_staging", "book_author"},
            {"book_to_author_staging", "book_to_author"},
            {"book_to_genre_staging", "book_to_genre"}
    };

    private static final String INSERT_BOOK = "INSERT INTO books_staging (id, title, authors_string, series, "
            + "series_number, genres_string, language, format, file_size, date, file_path, additional_info, archive_path) "
            + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
    private static final String INSERT_AUTHOR = "INSERT INTO book_author_staging "
            + "(id, last_name, first_name, middle_name, full_name) VALUES (?, ?, ?, ?, ?)";
    private static final String INSERT_BOOK_TO_AUTHOR = "INSERT INTO book_to_author_staging (book_id, author_id) VALUES (?, ?)";
    private static final String INSERT_BOOK_TO_GENRE = "INSERT INTO book_to_genre_staging (book_id, genre_id) VALUES (?, ?)";

    private final JdbcTemplate jdbc;

    /**
     * Пересоздаёт staging-таблицы по текущей схеме рабочих таблиц
     * (CREATE TABLE ... LIKE копирует структуру и индексы, включая FULLTEXT).
     * Остатки прошлого неудачного импорта отбрасываются.
     */
    public void prepareTables() {
        for (String[] tables : CATALOG_TABLES) {
            jdbc.execute("DROP TABLE IF EXISTS " + tables[0]);
            jdbc.execute("CREATE TABLE " + tables[0] + " LIKE " + tables[1]);
        }
        log.info("Staging-таблицы подготовлены ({} шт.)", CATALOG_TABLES.length);
    }

    /**
     * Удаляет staging-таблицы после неудачного импорта: рабочий каталог
     * не был затронут, недокатанные данные не нужны (следующий импорт
     * всё равно пересоздаёт их).
     */
    public void dropTables() {
        for (String[] tables : CATALOG_TABLES) {
            jdbc.execute("DROP TABLE IF EXISTS " + tables[0]);
        }
        log.info("Staging-таблицы удалены");
    }

    /**
     * Атомарно заменяет рабочие таблицы таблицами staging и удаляет старые.
     * RENAME TABLE с несколькими таблицами выполняется как одна операция:
     * между «старый каталог» и «новый каталог» нет промежуточного состояния.
     * До этого момента рабочие таблицы не были затронуты, поэтому при сбое
     * импорта (или этого RENAME) откат не нужен — просто остаётся старый каталог.
     */
    public void swapTables() {
        // На случай остатков прошлого обмена
        dropOldTables();
        jdbc.execute("RENAME TABLE " +
                "books TO books_old, books_staging TO books, " +
                "book_author TO book_author_old, book_author_staging TO book_author, " +
                "book_to_author TO book_to_author_old, book_to_author_staging TO book_to_author, " +
                "book_to_genre TO book_to_genre_old, book_to_genre_staging TO book_to_genre");
        dropOldTables();
        log.info("Рабочие таблицы заменены на staging (атомарный RENAME TABLE)");
    }

    /**
     * Вставляет батч каталога во все четыре staging-таблицы — одним пакетным
     * запросом на таблицу. Участвует в транзакции вызвавшего ({@link CatalogImportService}):
     * при сбое любой из вставок откатываются и предыдущие.
     */
    public void insertBatch(BooksToSave batch) {
        insert(INSERT_BOOK, batch.books(), (statement, book) -> {
            statement.setLong(1, book.getId());
            statement.setString(2, book.getTitle());
            statement.setString(3, book.getAuthorsString());
            statement.setString(4, book.getSeries());
            statement.setObject(5, book.getSeriesNumber());
            statement.setString(6, book.getGenresString());
            statement.setString(7, book.getLanguage());
            statement.setString(8, book.getFormat());
            statement.setObject(9, book.getFileSize());
            statement.setObject(10, book.getDate());
            statement.setString(11, book.getFilePath());
            statement.setString(12, book.getAdditionalInfo());
            statement.setString(13, book.getArchivePath());
        });
        insert(INSERT_AUTHOR, batch.newAuthors(), (statement, author) -> {
            statement.setLong(1, author.getId());
            statement.setString(2, author.getLastName());
            statement.setString(3, author.getFirstName());
            statement.setString(4, author.getMiddleName());
            statement.setString(5, author.getFullName());
        });
        insert(INSERT_BOOK_TO_AUTHOR, batch.bookToAuthors(),
                (statement, link) -> {
                    statement.setLong(1, link.getBookId());
                    statement.setLong(2, link.getAuthorId());
                });
        insert(INSERT_BOOK_TO_GENRE, batch.bookToGenres(),
                (statement, link) -> {
                    statement.setLong(1, link.getBookId());
                    statement.setString(2, link.getGenreId());
                });
        log.debug("В staging вставлено: {} книг, {} авторов, {} и {} связей",
                batch.books().size(), batch.newAuthors().size(),
                batch.bookToAuthors().size(), batch.bookToGenres().size());
    }

    /**
     * Пакетная вставка одного вида записей.
     *
     * @throws org.springframework.dao.DataAccessException база отклонила вставку
     */
    private <T> void insert(String sql, List<T> rows, RowSetter<T> setter) {
        if (rows.isEmpty()) {
            return;
        }
        jdbc.batchUpdate(sql, new BatchPreparedStatementSetter() {
            @Override
            public int getBatchSize() {
                return rows.size();
            }

            @Override
            public void setValues(PreparedStatement statement, int index) throws SQLException {
                setter.setValues(statement, rows.get(index));
            }
        });
    }

    /** Привязывает значения одной записи к параметрам вставки */
    @FunctionalInterface
    private interface RowSetter<T> {
        void setValues(PreparedStatement statement, T row) throws SQLException;
    }

    private void dropOldTables() {
        jdbc.execute("DROP TABLE IF EXISTS books_old, book_author_old, book_to_author_old, book_to_genre_old");
    }
}
