package ru.rs.jopds.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.util.StringUtils;

import java.util.function.Supplier;

/**
 * Обработчик CSRF-токена для страниц, которые ходят в REST API скриптами
 * (см. документацию Spring Security, раздел про одностраничные приложения).
 *
 * Токен, пришедший заголовком (скрипт взял его из cookie XSRF-TOKEN), сверяется
 * как есть; токен из параметра формы — в XOR-маске, как его отдала страница.
 * Одна маска на оба канала не годится: маскированное значение из cookie браузер
 * прислать не сможет, а немаскированное в заголовке не пройдёт проверку.
 */
final class OrCsrfTokenRequestAttributeHandler extends CsrfTokenRequestAttributeHandler {

    private final XorCsrfTokenRequestAttributeHandler delegate = new XorCsrfTokenRequestAttributeHandler();

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response, Supplier<CsrfToken> csrfToken) {
        // В шаблоне токен всегда маскированный (защита от BREACH)
        delegate.handle(request, response, csrfToken);
        // Токен загружается сразу: cookie XSRF-TOKEN выставляется любым ответом,
        // а не только страницей с формой, взявшей значение токена из шаблона
        csrfToken.get();
    }

    @Override
    public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken csrfToken) {
        String headerValue = request.getHeader(csrfToken.getHeaderName());
        return StringUtils.hasText(headerValue)
                ? super.resolveCsrfTokenValue(request, csrfToken)
                : delegate.resolveCsrfTokenValue(request, csrfToken);
    }
}
