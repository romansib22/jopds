package ru.rs.jopds.catalog;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FavoriteAuthorRepository extends JpaRepository<FavoriteAuthor, Long> {

    /**
     * Получает всех избранных авторов пользователя, отсортированных по full_name
     */
    List<FavoriteAuthor> findByUsernameOrderByFullNameAsc(String username);

    /** ID авторов из избранного пользователя */
    @Query("select f.bookAuthorId from FavoriteAuthor f where f.username = :username and f.bookAuthorId is not null")
    List<Long> findFavoriteAuthorIds(@Param("username") String username);

    /**
     * Проверяет, есть ли автор в избранном по book_author_id
     */
    boolean existsByUsernameAndBookAuthorId(String username, Long bookAuthorId);

    /**
     * Удаляет избранного автора одним запросом к базе; возвращает число удалённых записей
     */
    @Modifying
    @Query("delete from FavoriteAuthor where username = :username and bookAuthorId = :bookAuthorId")
    int deleteByUsernameAndBookAuthorId(@Param("username") String username, @Param("bookAuthorId") Long bookAuthorId);

    /**
     * Добавляет автора в избранное, если его там ещё нет; возвращает число вставленных записей
     * (0 — запись уже была: уникальный индекс uc_favorite_author)
     */
    @Modifying
    @Query(value = "insert ignore into favorite_author (book_author_id, username, full_name) "
            + "values (:bookAuthorId, :username, :fullName)", nativeQuery = true)
    int insertIfAbsent(@Param("bookAuthorId") Long bookAuthorId,
                       @Param("username") String username,
                       @Param("fullName") String fullName);

    /**
     * Блокирует строку пользователя до конца транзакции. Так переключения избранного
     * одного пользователя выполняются по очереди (см. FavoriteAuthorService#toggleFavoriteByAuthorId)
     */
    @Query(value = "select login from users where login = :username for update", nativeQuery = true)
    List<String> lockUser(@Param("username") String username);
}
