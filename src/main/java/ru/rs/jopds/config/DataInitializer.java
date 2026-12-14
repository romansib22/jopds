package ru.rs.jopds.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import ru.rs.jopds.users.Role;
import ru.rs.jopds.users.RoleRepository;
import ru.rs.jopds.users.UserRepository;
import ru.rs.jopds.users.UserService;

/**
 * Инициализация начальных данных (пользователь admin).
 * Роли USER и ADMIN создаёт миграция V15
 */
@Slf4j
@Component
@Order(0)
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private static final String ADMIN_LOGIN = "admin";

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserService userService;
    private final AdminProperties adminProperties;

    @Override
    public void run(String... args) {
        createAdminUser();
    }

    /** Пользователь admin создаётся на первом старте — пока в базе нет ни одного пользователя */
    private void createAdminUser() {
        if (userRepository.count() > 0) {
            return;
        }
        Role adminRole = roleRepository.findByName("ADMIN")
                .orElseThrow(() -> new IllegalStateException("Роль ADMIN не найдена"));
        String adminPassword = adminProperties.getDefaultPassword();
        userService.createUser(ADMIN_LOGIN, adminPassword, adminRole.getId(), "Администратор системы");

        log.info("Создан пользователь admin с паролем из конфигурации");
        if (AdminProperties.DEFAULT_PASSWORD.equals(adminPassword)) {
            log.warn("Пользователь admin создан с паролем по умолчанию: "
                    + "смените его в настройках или задайте ADMIN_DEFAULT_PASSWORD");
        }
    }
}
