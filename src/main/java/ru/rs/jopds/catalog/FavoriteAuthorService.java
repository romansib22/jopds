package ru.rs.jopds.catalog;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Сервис для работы с избранными авторами
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FavoriteAuthorService {

    private final FavoriteAuthorRepository favoriteAuthorRepository;

    /**
     * Получает всех избранных авторов пользователя
     */
    public List<FavoriteAuthor> getFavoriteAuthors(String username) {
        if (username == null) {
            return List.of();
        }
        return favoriteAuthorRepository.findByUsernameOrderByFullNameAsc(username);
    }

    /**
     * ID авторов из избранного пользователя — для отметок «в избранном» в списках.
     * У анонимного избранного нет
     */
    public Set<Long> getFavoriteAuthorIds(String username) {
        if (username == null) {
            return Set.of();
        }
        return Set.copyOf(favoriteAuthorRepository.findFavoriteAuthorIds(username));
    }

    /**
     * Переназначает избранное всех пользователей на ID авторов нового каталога.
     * При переимпорте ID авторов начинаются заново, полное имя остаётся тем же —
     * по нему запись и находится. Автора, которого в новом каталоге нет,
     * оставляем как есть: иначе избранное пользователя молча потеряется.
     *
     * Вызывается после атомарной замены таблиц: при сбое импорта избранное
     * не должно указывать на авторов незавершённого каталога.
     *
     * @param newAuthorIdsByName новые ID авторов по нормализованному full_name (ё → е)
     */
    @Transactional
    public void remapToNewCatalog(Map<String, Long> newAuthorIdsByName) {
        for (FavoriteAuthor favorite : favoriteAuthorRepository.findAll()) {
            if (favorite.getFullName() != null) {
                Long newAuthorId = newAuthorIdsByName.get(favorite.getFullName());
                if (newAuthorId != null) {
                    favorite.setBookAuthorId(newAuthorId);
                }
            }
        }
    }

    /**
     * Проверяет, является ли автор избранным по book_author_id
     */
    public boolean isFavoriteByAuthorId(String username, Long bookAuthorId) {
        if (username == null || bookAuthorId == null) {
            return false;
        }
        return favoriteAuthorRepository.existsByUsernameAndBookAuthorId(username, bookAuthorId);
    }

    /**
     * Переключает статус избранного по book_author_id и возвращает новый статус
     *
     * Переключения одного пользователя выполняются по очереди: до конца транзакции
     * заблокирована его строка в users ({@link FavoriteAuthorRepository#lockUser()}).
     * Без очереди одновременные запросы (двойной клик, две вкладки) ломались об
     * уникальный индекс, а «удалить, потом вставить» в InnoDB при этом взаимно
     * блокируется: вставка ждёт записей того же автора, затронутых параллельной
     * транзакцией.
     *
     * READ COMMITTED, а не REPEATABLE READ по умолчанию: InnoDB блокирует меньше
     * промежутков между записями (gap locks) — переключения разных пользователей
     * не мешают друг другу.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean toggleFavoriteByAuthorId(String username, Long bookAuthorId, String fullName) {
        if (username == null || bookAuthorId == null) {
            return false;
        }

        favoriteAuthorRepository.lockUser(username);

        if (favoriteAuthorRepository.existsByUsernameAndBookAuthorId(username, bookAuthorId)) {
            favoriteAuthorRepository.deleteByUsernameAndBookAuthorId(username, bookAuthorId);
            log.debug("Автор с ID {} удален из избранного для пользователя {}", bookAuthorId, username);
            return false;
        }
        favoriteAuthorRepository.insertIfAbsent(bookAuthorId, username, fullName);
        log.debug("Автор с ID {} добавлен в избранное для пользователя {}", bookAuthorId, username);
        return true;
    }
}
