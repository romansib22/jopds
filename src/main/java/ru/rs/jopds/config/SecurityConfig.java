package ru.rs.jopds.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.AnyRequestMatcher;

/**
 * Конфигурация Spring Security для авторизации
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /** Всё, к чему обращаются скрипты страниц */
    private static final PathPatternRequestMatcher API = PathPatternRequestMatcher.withDefaults().matcher("/api/**");

    /**
     * Настройка фильтра безопасности
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            // CSRF защищает и REST API. Формы отдают токен скрытым полем, скрипты
            // страниц — заголовком X-XSRF-TOKEN со значением cookie XSRF-TOKEN
            // (см. static/js/common.js)
            .csrf(csrf -> csrf
                .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                .csrfTokenRequestHandler(new OrCsrfTokenRequestAttributeHandler()))
            .authorizeHttpRequests(auth -> auth
                // Страница ошибки должна открываться и тому, у кого сессия истекла, —
                // иначе вместо ошибки он получает перенаправление на страницу входа
                .requestMatchers("/login", "/error", "/favicon.png", "/favicon.ico", "/css/**", "/js/**").permitAll()
                // Администрирование и переимпорт каталога — только для админов
                .requestMatchers("/admin/**", "/api/inpx/**").hasRole("ADMIN")
                .requestMatchers("/api/**").authenticated() // API требует аутентификации
                .anyRequest().authenticated()
            )
            .exceptionHandling(exceptions -> exceptions
                // Не вошедшему API отвечает 401, а не перенаправлением на страницу входа.
                // Страницам — явное перенаправление: без совпавшего правила срабатывает
                // первое зарегистрированное, то есть 401 доставался бы и страницам
                .defaultAuthenticationEntryPointFor(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED), API)
                .defaultAuthenticationEntryPointFor(new LoginUrlAuthenticationEntryPoint("/login"), AnyRequestMatcher.INSTANCE))
            .formLogin(form -> form
                .loginPage("/login")
                .defaultSuccessUrl("/", true)
                .permitAll()
            )
            .logout(logout -> logout
                .logoutSuccessUrl("/login?logout")
                .permitAll()
            );

        return http.build();
    }

    /**
     * Кодировщик паролей
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
