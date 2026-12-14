package ru.rs.jopds.catalog;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import ru.rs.jopds.support.AbstractIntegrationTest;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Переключение избранного по book_author_id
 */
class FavoriteAuthorServiceTest extends AbstractIntegrationTest {

    private static final String FULL_NAME = "Взаимно Блокируемый Автор";

    /** Пользователи и авторы: каждое четвёртое одновременное переключение — один и тот же статус */
    private static final String[] LOGINS = {"favorite-toggle", "favorite-toggle-second"};
    private static final int THREADS = 16;
    private static final int ROUNDS = 5;

    @Autowired
    private FavoriteAuthorService favoriteAuthorService;

    private final long[] authors = new long[LOGINS.length];

    @BeforeEach
    void seed() {
        for (int i = 0; i < LOGINS.length; i++) {
            data.user(LOGINS[i], "USER");
            authors[i] = data.author("взаимно", "блокируемый " + i, "", FULL_NAME + " " + i);
        }
    }

    @Test
    void toggleReturnsNewStateAndStoresFullName() {
        String login = LOGINS[0];
        long authorId = authors[0];

        assertTrue(favoriteAuthorService.toggleFavoriteByAuthorId(login, authorId, FULL_NAME));
        assertEquals(FULL_NAME, oneString(
                "select full_name from favorite_author where username = ? and book_author_id = ?", login, authorId));

        assertFalse(favoriteAuthorService.toggleFavoriteByAuthorId(login, authorId, FULL_NAME));
        assertEquals(0L, favoritesOf(login, authorId));
    }

    /**
     * Двойной клик и пара вкладок переключают один статус одновременно, рядом —
     * переключения других пользователей. Раньше каждый запрос сначала читал «не в избранном»
     * и затем вставлял запись — все, кроме первого, падали на уникальном индексе uc_favorite_author
     */
    @Test
    void parallelTogglesLeaveAtMostOneRow() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(THREADS);
        try {
            for (int round = 0; round < ROUNDS; round++) {
                jdbcTemplate.update("delete from favorite_author where username in (?, ?)", LOGINS[0], LOGINS[1]);
                CountDownLatch start = new CountDownLatch(1);
                List<Future<Boolean>> toggles = new ArrayList<>();
                for (int i = 0; i < THREADS; i++) {
                    String login = LOGINS[i % LOGINS.length];
                    long authorId = authors[(i / LOGINS.length) % authors.length];
                    toggles.add(executor.submit(() -> {
                        start.await();
                        return favoriteAuthorService.toggleFavoriteByAuthorId(login, authorId, FULL_NAME);
                    }));
                }
                start.countDown();

                for (Future<Boolean> toggle : toggles) {
                    // Исключение сервиса (уникальный индекс, взаимная блокировка) всплывёт здесь
                    toggle.get(1, TimeUnit.MINUTES);
                }
                for (String login : LOGINS) {
                    for (long authorId : authors) {
                        assertTrue(favoritesOf(login, authorId) <= 1,
                                "Дубль записи избранного в раунде " + round + ": " + login + " / " + authorId);
                    }
                }
            }
        } finally {
            executor.shutdownNow();
        }
    }

    private long favoritesOf(String login, long authorId) {
        return oneLong("select count(*) from favorite_author where username = ? and book_author_id = ?", login, authorId);
    }
}
