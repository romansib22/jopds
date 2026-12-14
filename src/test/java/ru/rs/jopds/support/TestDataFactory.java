package ru.rs.jopds.support;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * Посев тестовых данных напрямую в БД (в обход сервисов приложения):
 * тесты проверяют поведение, а не собственные же заглушки.
 *
 * Имена и названия в тестах должны быть уникальными: база одна на все
 * тестовые классы прогона, а импорт каталога заменяет её целиком.
 */
@Component
public class TestDataFactory {

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;

    public TestDataFactory(JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
    }

    /** Автор каталога с пустыми фамилией/именем/отчеством — только full_name */
    public long author(String fullName) {
        return author("", "", "", fullName);
    }

    /** Автор каталога; фамилия, имя и отчество — в нижнем регистре, как их пишет импорт */
    public long author(String lastName, String firstName, String middleName, String fullName) {
        long id = nextId("book_author");
        jdbc.update("insert into book_author (id, last_name, first_name, middle_name, full_name) values (?, ?, ?, ?, ?)",
                id, lastName, firstName, middleName, fullName);
        return id;
    }

    /** Книга без архивных атрибутов (на карточке нет кнопок скачивания) */
    public long book(String title, String authorsString, String language) {
        return book(title, authorsString, language, null);
    }

    /** Книга в серии */
    public long book(String title, String authorsString, String language, String series) {
        long id = nextId("books");
        jdbc.update("insert into books (id, title, authors_string, series, language, format, date) values (?, ?, ?, ?, ?, ?, ?)",
                id, title, authorsString, series, language, "fb2", LocalDate.of(2024, 1, 1));
        return id;
    }

    /**
     * Книга в архиве каталога книг.
     *
     * @param archivePath имя архива относительно inpx.book-directory
     * @param filePath    имя файла внутри архива, без расширения
     */
    public long bookInArchive(String title, String archivePath, String filePath) {
        long id = nextId("books");
        jdbc.update("insert into books (id, title, authors_string, language, format, file_path, archive_path) "
                + "values (?, ?, ?, ?, ?, ?, ?)", id, title, "", "ru", "fb2", filePath, archivePath);
        return id;
    }

    public void linkAuthor(long bookId, long authorId) {
        jdbc.update("insert into book_to_author (book_id, author_id) values (?, ?)", bookId, authorId);
    }

    public void favorite(String username, long authorId, String fullName) {
        jdbc.update("insert into favorite_author (book_author_id, username, full_name) values (?, ?, ?)",
                authorId, username, fullName);
    }

    /** Пользователь с ролями и настройками по умолчанию; пароль равен логину. Уже созданного не трогает */
    public void user(String login, String roleName) {
        if (jdbc.queryForObject("select count(*) from users where login = ?", Long.class, login) > 0) {
            return;
        }
        jdbc.update("insert into users (login, password, role_id, is_active) "
                + "values (?, ?, (select id from roles where name = ?), true)", login, passwordEncoder.encode(login), roleName);
        jdbc.update("insert into user_settings (user_login) values (?)", login);
    }

    /** Очищает каталог (и привязанное к его авторам избранное) — как это делает импорт */
    public void clearCatalog() {
        for (String table : new String[]{"book_to_genre", "book_to_author", "favorite_author", "book_author", "books"}) {
            jdbc.update("delete from " + table);
        }
    }

    public long count(String table) {
        return jdbc.queryForObject("select count(*) from " + table, Long.class);
    }

    private long nextId(String table) {
        return jdbc.queryForObject("select coalesce(max(id), 0) + 1 from " + table, Long.class);
    }
}
