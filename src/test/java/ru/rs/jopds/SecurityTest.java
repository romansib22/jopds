package ru.rs.jopds;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import ru.rs.jopds.importing.ScanStatusService;
import ru.rs.jopds.support.AbstractIntegrationTest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Границы доступа к REST API: CSRF-токен для запросов скриптов, переимпорт каталога
 * только для администратора, не вошедшему — 401 вместо страницы входа
 */
class SecurityTest extends AbstractIntegrationTest {

    private static final String LOGIN = "security-reader";

    @Autowired
    private ScanStatusService scanStatusService;

    private MockHttpSession user;

    @BeforeEach
    void signIn() throws Exception {
        data.user(LOGIN, "USER");
        user = login(LOGIN, LOGIN);
    }

    /** Скрипты страниц отправляют токен из cookie XSRF-TOKEN заголовком — как static/js/common.js */
    @Test
    void apiPostRequiresCsrfTokenOfThePage() throws Exception {
        MockHttpSession admin = adminSession();
        Cookie token = pageToken(admin, "/").cookie();
        // Cookie открыта скриптам страницы и действует на всём приложении
        assertFalse(token.isHttpOnly());
        assertEquals("/", token.getPath());

        // Флаг сканирования занят: запрос, дошедший до контроллера, получает 409
        assertTrue(scanStatusService.tryStartScan());
        try {
            mockMvc.perform(post("/api/inpx/import").session(admin).cookie(token)
                            .header("X-XSRF-TOKEN", token.getValue()))
                    .andExpect(status().isConflict());
            mockMvc.perform(post("/api/inpx/import").session(admin))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post("/api/inpx/import").session(admin).cookie(token)
                            .header("X-XSRF-TOKEN", "не тот токен"))
                    .andExpect(status().isForbidden());
        } finally {
            scanStatusService.completeError("Отменено тестом");
        }
    }

    @Test
    void favoriteToggleRequiresCsrfToken() throws Exception {
        long authorId = data.author("секьюрити", "", "", "Секьюрити Тест");
        String body = "{\"bookAuthorId\": %d, \"fullName\": \"Секьюрити Тест\"}".formatted(authorId);

        mockMvc.perform(post("/api/favorite-authors/toggle-by-id").session(user)
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        assertEquals(0L, oneLong("select count(*) from favorite_author where book_author_id = ?", authorId));

        mockMvc.perform(apiPost(user, "/api/favorite-authors/toggle-by-id")
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk());
        assertEquals(1L, oneLong("select count(*) from favorite_author where book_author_id = ?", authorId));
    }

    /** Переимпорт каталога заменяет его целиком — это дело администратора */
    @Test
    void catalogImportIsForAdminsOnly() throws Exception {
        assertTrue(scanStatusService.tryStartScan());
        try {
            mockMvc.perform(apiPost(user, "/api/inpx/import"))
                    .andExpect(status().isForbidden());
        } finally {
            scanStatusService.completeError("Отменено тестом");
        }
        mockMvc.perform(get("/api/inpx/import/status").session(user))
                .andExpect(status().isForbidden());
    }

    /** Не вошедшему скрипты получают 401, а не HTML страницы входа */
    @Test
    void anonymousGetsUnauthorizedFromApi() throws Exception {
        for (String path : new String[]{"/api/books/annotation?bookId=1", "/api/inpx/import/status",
                "/api/favorite-authors/check-by-id?bookAuthorId=1"}) {
            mockMvc.perform(get(path))
                    .andExpect(status().isUnauthorized());
        }
        Cookie token = pageToken(null, "/login").cookie();
        mockMvc.perform(post("/api/inpx/import").cookie(token).header("X-XSRF-TOKEN", token.getValue()))
                .andExpect(status().isUnauthorized());
    }

    /** Эндпоинты /api/inpx, которые интерфейс не вызывал, удалены вместе с кодом за ними */
    @Test
    void unusedInpxEndpointsAreGone() throws Exception {
        MockHttpSession admin = adminSession();
        for (String path : new String[]{"/api/inpx/catalog", "/api/inpx/read", "/api/inpx/books",
                "/api/inpx/books/search", "/api/inpx/books/count"}) {
            mockMvc.perform(get(path).session(admin))
                    .andExpect(status().isNotFound());
        }
        mockMvc.perform(apiPost(admin, "/api/inpx/import-from-path"))
                .andExpect(status().isNotFound());
    }
}
