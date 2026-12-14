package ru.rs.jopds.catalog;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

/**
 * Книги каталога. Списки книг возвращаются постранично ({@link Page}) и уже
 * отфильтрованными по языкам, включённым у пользователя в настройках ({@link LanguageFilter}).
 *
 * У каждого списка постоянный порядок: страницы не пересекаются и не теряют книги
 */
@Repository
public interface BookRepository extends JpaRepository<BookEntity, Long> {

    /**
     * Группа языка книги — та же классификация, что различают настройки поиска:
     * русский, английский, всё остальное. Язык не указан — «другие»
     */
    String SQL_LANGUAGE_GROUP = "CASE WHEN b.language IS NULL OR TRIM(b.language) = '' THEN '" + LanguageFilter.OTHER + "' "
            + "WHEN LOWER(TRIM(b.language)) IN ('ru', 'rus', 'russian', 'русский') THEN '" + LanguageFilter.RUSSIAN + "' "
            + "WHEN LOWER(TRIM(b.language)) IN ('en', 'eng', 'english', 'английский') THEN '" + LanguageFilter.ENGLISH + "' "
            + "ELSE '" + LanguageFilter.OTHER + "' END";

    /** Оставляет книги включённых у пользователя групп языков ({@link LanguageFilter#groups()}) */
    String SQL_OF_ENABLED_LANGUAGES = " AND " + SQL_LANGUAGE_GROUP + " IN (:languages)";

    /** Книга связана с автором */
    String SQL_BOOK_OF_AUTHOR = "b.id IN (SELECT bta.book_id FROM book_to_author bta WHERE bta.author_id = :authorId)";

    String SQL_WHERE_TITLE = " FROM books b WHERE LOWER(b.title) = LOWER(:title)" + SQL_OF_ENABLED_LANGUAGES;

    String SQL_WHERE_TITLE_FULLTEXT =
            " FROM books b WHERE MATCH(b.title) AGAINST (:query IN BOOLEAN MODE)" + SQL_OF_ENABLED_LANGUAGES;

    String SQL_WHERE_TITLE_LIKE =
            " FROM books b WHERE LOWER(b.title) LIKE LOWER(CONCAT('%', :title, '%'))" + SQL_OF_ENABLED_LANGUAGES;

    String SQL_WHERE_SERIES = " FROM books b WHERE LOWER(b.series) = LOWER(:series)" + SQL_OF_ENABLED_LANGUAGES;

    String SQL_WHERE_SERIES_LIKE =
            " FROM books b WHERE LOWER(b.series) LIKE LOWER(CONCAT('%', :series, '%'))" + SQL_OF_ENABLED_LANGUAGES;

    String SQL_WHERE_BOOKS_OF_AUTHOR = " FROM books b WHERE " + SQL_BOOK_OF_AUTHOR + SQL_OF_ENABLED_LANGUAGES;

    String SQL_WHERE_AUTHOR_SERIES =
            " FROM books b WHERE " + SQL_BOOK_OF_AUTHOR + " AND b.series = :series" + SQL_OF_ENABLED_LANGUAGES;

    String SQL_WHERE_NEW_BOOKS = " FROM books b WHERE b.date >= :minDate "
            + "AND b.id IN (SELECT bta.book_id FROM book_to_author bta "
            + "JOIN favorite_author fa ON fa.book_author_id = bta.author_id WHERE fa.username = :username)"
            + SQL_OF_ENABLED_LANGUAGES;

    /** Порядок каталога — по возрастанию ID, то есть в порядке импорта */
    String SQL_IN_CATALOG_ORDER = " ORDER BY b.id";

    /** Книги, у которых название совпадает с заданным (строгий поиск) */
    @Query(value = "SELECT b.*" + SQL_WHERE_TITLE + SQL_IN_CATALOG_ORDER,
            countQuery = "SELECT COUNT(*)" + SQL_WHERE_TITLE, nativeQuery = true)
    Page<BookEntity> findBooksByTitle(@Param("title") String title, @Param("languages") Collection<String> languages,
                                      Pageable pageable);

    /**
     * Нестрогий поиск по названию через FULLTEXT-индекс (без полного просмотра таблицы).
     * Запрос в boolean-режиме: '+слово1* +слово2*'. Сначала — более близкие совпадения;
     * при равном совпадении — в порядке каталога
     */
    @Query(value = "SELECT b.*" + SQL_WHERE_TITLE_FULLTEXT
            + " ORDER BY MATCH(b.title) AGAINST (:query IN BOOLEAN MODE) DESC, b.id",
            countQuery = "SELECT COUNT(*)" + SQL_WHERE_TITLE_FULLTEXT, nativeQuery = true)
    Page<BookEntity> searchBooksByTitleFulltext(@Param("query") String query,
                                                @Param("languages") Collection<String> languages, Pageable pageable);

    /** Нестрогий поиск по названию по части слова — для слов, которые FULLTEXT-индекс не находит */
    @Query(value = "SELECT b.*" + SQL_WHERE_TITLE_LIKE + SQL_IN_CATALOG_ORDER,
            countQuery = "SELECT COUNT(*)" + SQL_WHERE_TITLE_LIKE, nativeQuery = true)
    Page<BookEntity> findBooksByTitleContaining(@Param("title") String title,
                                                @Param("languages") Collection<String> languages, Pageable pageable);

    /** Книги, у которых серия совпадает с заданной (строгий поиск) */
    @Query(value = "SELECT b.*" + SQL_WHERE_SERIES + SQL_IN_CATALOG_ORDER,
            countQuery = "SELECT COUNT(*)" + SQL_WHERE_SERIES, nativeQuery = true)
    Page<BookEntity> findBooksBySeries(@Param("series") String series, @Param("languages") Collection<String> languages,
                                       Pageable pageable);

    /** Нестрогий поиск по названию серии */
    @Query(value = "SELECT b.*" + SQL_WHERE_SERIES_LIKE + SQL_IN_CATALOG_ORDER,
            countQuery = "SELECT COUNT(*)" + SQL_WHERE_SERIES_LIKE, nativeQuery = true)
    Page<BookEntity> findBooksBySeriesContaining(@Param("series") String series,
                                                 @Param("languages") Collection<String> languages, Pageable pageable);

    /** Книги автора — каждая один раз, сколько бы связей с автором у неё ни было */
    @Query(value = "SELECT b.*" + SQL_WHERE_BOOKS_OF_AUTHOR + SQL_IN_CATALOG_ORDER,
            countQuery = "SELECT COUNT(*)" + SQL_WHERE_BOOKS_OF_AUTHOR, nativeQuery = true)
    Page<BookEntity> findBooksByAuthor(@Param("authorId") long authorId, @Param("languages") Collection<String> languages,
                                       Pageable pageable);

    /** Одна серия автора */
    @Query(value = "SELECT b.*" + SQL_WHERE_AUTHOR_SERIES + SQL_IN_CATALOG_ORDER,
            countQuery = "SELECT COUNT(*)" + SQL_WHERE_AUTHOR_SERIES, nativeQuery = true)
    Page<BookEntity> findBooksOfAuthorSeries(@Param("authorId") long authorId, @Param("series") String series,
                                             @Param("languages") Collection<String> languages, Pageable pageable);

    /** Книги избранных авторов, добавленные не раньше указанной даты, — новые сверху */
    @Query(value = "SELECT b.*" + SQL_WHERE_NEW_BOOKS + " ORDER BY b.date DESC, b.title, b.id DESC",
            countQuery = "SELECT COUNT(*)" + SQL_WHERE_NEW_BOOKS, nativeQuery = true)
    Page<BookEntity> findNewBooksOfFavoriteAuthors(@Param("username") String username, @Param("minDate") LocalDate minDate,
                                                   @Param("languages") Collection<String> languages, Pageable pageable);

    /**
     * Строка связи «книга — автор» для карточек книг: автор и его полное имя.
     * Колонки названы по свойствам, другими словами не разбираются
     */
    interface BookAuthorRow {

        Long getBookId();

        Long getAuthorId();

        String getFullName();
    }

    /**
     * Строка связи «книга — жанр» для карточек книг: название жанра из справочника,
     * кода нет в справочнике — сам код
     */
    interface BookGenreRow {

        Long getBookId();

        String getGenre();
    }

    /**
     * Авторы списка книг одним запросом — для карточек ({@link BookCardAssembler}).
     * Порядок связей — как их записал импорт, то есть как в строке INPX
     */
    @Query(value = "SELECT bta.book_id AS bookId, a.id AS authorId, a.full_name AS fullName "
            + "FROM book_to_author bta "
            + "JOIN book_author a ON a.id = bta.author_id "
            + "WHERE bta.book_id IN (:bookIds) "
            + "ORDER BY bta.id", nativeQuery = true)
    List<BookAuthorRow> findAuthorsOfBooks(@Param("bookIds") Collection<Long> bookIds);

    /**
     * Жанры списка книг одним запросом — для карточек ({@link BookCardAssembler}).
     * Порядок связей — как в строке INPX
     */
    @Query(value = "SELECT btg.book_id AS bookId, COALESCE(g.genre, btg.genre_id) AS genre "
            + "FROM book_to_genre btg "
            + "LEFT JOIN genre g ON g.code = btg.genre_id "
            + "WHERE btg.book_id IN (:bookIds) "
            + "ORDER BY btg.id", nativeQuery = true)
    List<BookGenreRow> findGenresOfBooks(@Param("bookIds") Collection<Long> bookIds);
}
