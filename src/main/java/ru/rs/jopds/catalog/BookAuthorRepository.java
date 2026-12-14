package ru.rs.jopds.catalog;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * Авторы каталога.
 *
 * Списки авторов (поиск, навигация по алфавиту) возвращают проекцию
 * {@link AuthorSummary} — автора вместе с числом его книг в каталоге.
 */
@Repository
public interface BookAuthorRepository extends JpaRepository<BookAuthorEntity, Long> {

    /**
     * Строка списка авторов: сам автор и число его книг в каталоге.
     * Колонки запроса названы по свойствам (id, firstName, …), другими словами не разбираются
     */
    interface AuthorSummary {

        Long getId();

        String getFullName();

        Number getBookCount();

        /** Та же строка в виде, в котором её получают страницы */
        default AuthorRef toAuthorRef() {
            return new AuthorRef(getId(), getFullName(), getBookCount() == null ? null : getBookCount().intValue());
        }
    }

    /**
     * Общая часть запросов списка. Автор без книг в список не попадает (INNER JOIN)
     */
    String SQL_AUTHOR_SUMMARY = "SELECT a.id AS id, a.full_name AS fullName, COUNT(bta.book_id) AS bookCount "
            + "FROM book_author a "
            + "JOIN book_to_author bta ON bta.author_id = a.id "
            + "WHERE ";

    String SQL_GROUP_BY_AUTHOR = " GROUP BY a.id, a.first_name, a.last_name, a.middle_name, a.full_name";

    /**
     * Строгий поиск авторов по фамилии
     */
    @Query(value = SQL_AUTHOR_SUMMARY + "a.last_name = :lastName" + SQL_GROUP_BY_AUTHOR, nativeQuery = true)
    List<AuthorSummary> findByLastNameExact(@Param("lastName") String lastName);

    /**
     * Нестрогий поиск авторов по фамилии
     */
    @Query(value = SQL_AUTHOR_SUMMARY + "a.last_name LIKE CONCAT('%', :lastName, '%')" + SQL_GROUP_BY_AUTHOR,
            nativeQuery = true)
    List<AuthorSummary> findByLastNameContaining(@Param("lastName") String lastName);

    /**
     * Нестрогий поиск авторов по фамилии через FULLTEXT-индекс (без полного просмотра таблицы).
     * Запрос в boolean-режиме: '+фамилия*' (совпадение по префиксу).
     */
    @Query(value = SQL_AUTHOR_SUMMARY + "MATCH(a.last_name) AGAINST (:query IN BOOLEAN MODE)" + SQL_GROUP_BY_AUTHOR,
            nativeQuery = true)
    List<AuthorSummary> searchByLastNameFulltext(@Param("query") String query);

    /**
     * Строгий поиск по двум словам — имя и фамилия в любом из двух порядков:
     * «Фамилия Имя» и «Имя Фамилия». Автор, подходящий под оба порядка, попадает в результат один раз
     */
    @Query(value = SQL_AUTHOR_SUMMARY
            + "(a.first_name = :word1 AND a.last_name = :word2) "
            + "OR (a.first_name = :word2 AND a.last_name = :word1)"
            + SQL_GROUP_BY_AUTHOR, nativeQuery = true)
    List<AuthorSummary> findByNameAndLastNameExact(@Param("word1") String word1, @Param("word2") String word2);

    /**
     * Нестрогий поиск по двум словам — имя и фамилия в любом из двух порядков
     * (те же порядки, что в {@link #findByNameAndLastNameExact})
     */
    @Query(value = SQL_AUTHOR_SUMMARY
            + "(a.first_name LIKE CONCAT('%', :word1, '%') AND a.last_name LIKE CONCAT('%', :word2, '%')) "
            + "OR (a.first_name LIKE CONCAT('%', :word2, '%') AND a.last_name LIKE CONCAT('%', :word1, '%'))"
            + SQL_GROUP_BY_AUTHOR, nativeQuery = true)
    List<AuthorSummary> findByNameAndLastNameContaining(@Param("word1") String word1, @Param("word2") String word2);

    /**
     * Строгий поиск по трём словам — фамилия, имя и отчество в двух порядках:
     * «Фамилия Имя Отчество» и «Имя Отчество Фамилия»
     */
    @Query(value = SQL_AUTHOR_SUMMARY
            + "(a.last_name = :word1 AND a.first_name = :word2 AND a.middle_name = :word3) "
            + "OR (a.last_name = :word3 AND a.first_name = :word1 AND a.middle_name = :word2)"
            + SQL_GROUP_BY_AUTHOR, nativeQuery = true)
    List<AuthorSummary> findByFullNamePartsExact(@Param("word1") String word1, @Param("word2") String word2,
            @Param("word3") String word3);

    /**
     * Нестрогий поиск по трём словам — те же два порядка, что в {@link #findByFullNamePartsExact}
     */
    @Query(value = SQL_AUTHOR_SUMMARY
            + "(a.last_name LIKE CONCAT('%', :word1, '%') AND a.first_name LIKE CONCAT('%', :word2, '%') "
            + "AND a.middle_name LIKE CONCAT('%', :word3, '%')) "
            + "OR (a.last_name LIKE CONCAT('%', :word3, '%') AND a.first_name LIKE CONCAT('%', :word1, '%') "
            + "AND a.middle_name LIKE CONCAT('%', :word2, '%'))"
            + SQL_GROUP_BY_AUTHOR, nativeQuery = true)
    List<AuthorSummary> findByFullNamePartsContaining(@Param("word1") String word1, @Param("word2") String word2,
            @Param("word3") String word3);

    /**
     * Получает уникальные первые символы full_name авторов, отсортированные по алфавиту
     */
    @Query(value = "SELECT DISTINCT UPPER(LEFT(full_name, 1)) AS first_char "
            + "FROM book_author "
            + "WHERE full_name IS NOT NULL AND full_name != '' "
            + "ORDER BY first_char", nativeQuery = true)
    List<String> getFirstChars();

    /**
     * Получает авторов, у которых full_name начинается с указанного префикса, по алфавиту
     */
    @Query(value = SQL_AUTHOR_SUMMARY + "a.full_name LIKE CONCAT(:prefix, '%')" + SQL_GROUP_BY_AUTHOR
            + " ORDER BY a.full_name", nativeQuery = true)
    List<AuthorSummary> findByFullNamePrefix(@Param("prefix") String prefix);

    /**
     * Получает уникальные префиксы заданной длины из full_name авторов, начинающихся
     * с указанного базового префикса, — следующую ступень навигации по алфавиту
     */
    @Query(value = "SELECT DISTINCT UPPER(LEFT(full_name, :length)) AS prefix "
            + "FROM book_author "
            + "WHERE full_name LIKE CONCAT(:basePrefix, '%') "
            + "ORDER BY prefix", nativeQuery = true)
    List<String> findPrefixes(@Param("basePrefix") String basePrefix, @Param("length") int length);
}
