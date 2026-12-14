package ru.rs.jopds.users;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Учётные записи: создание, роли, включение входа, смена пароля.
 * Недопустимые данные сервис описывает IllegalArgumentException — его текст показывается пользователю
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserService {

    private static final Sort ROLES_BY_ID = Sort.by("id");

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserSettingsService userSettingsService;
    private final PasswordEncoder passwordEncoder;

    /**
     * Создаёт пользователя с настройками поиска по умолчанию (все языки).
     * Пароль берётся как есть: этой же функцией создаётся admin при первом старте
     *
     * @throws IllegalArgumentException логин занят или роли не существует
     */
    @Transactional
    public void createUser(String login, String password, Long roleId, String description) {
        if (userRepository.existsByLogin(login)) {
            throw new IllegalArgumentException("Пользователь с логином " + login + " уже существует");
        }
        userRepository.save(User.builder()
                .login(login)
                .password(passwordEncoder.encode(password))
                .roleId(requireRole(roleId).getId())
                .description(description)
                .isActive(true)
                .build());
        userSettingsService.getOrCreate(login);
        log.info("Создан пользователь: {}", login);
    }

    /** Строки списка пользователей страницы администрирования — без хеша пароля */
    public List<UserRow> getUsers() {
        return userRepository.findUserRows();
    }

    public List<Role> getRoles() {
        return roleRepository.findAll(ROLES_BY_ID);
    }

    /** Меняет роль пользователя */
    @Transactional
    public void updateRole(String login, Long roleId) {
        requireUser(login).setRoleId(requireRole(roleId).getId());
    }

    /** Включает или выключает вход пользователю */
    @Transactional
    public void setActive(String login, boolean active) {
        requireUser(login).setIsActive(active);
        log.info("Пользователь {} {}", login, active ? "активирован" : "деактивирован");
    }

    /**
     * Меняет пароль: старый должен совпадать, новый — соответствовать {@link PasswordPolicy}
     *
     * @throws IllegalArgumentException неверен старый пароль или новый слишком короткий
     */
    @Transactional
    public void changePassword(String login, String oldPassword, String newPassword) {
        User user = requireUser(login);
        if (oldPassword == null || !passwordEncoder.matches(oldPassword, user.getPassword())) {
            throw new IllegalArgumentException("Неверный старый пароль");
        }
        if (!PasswordPolicy.isStrongEnough(newPassword)) {
            throw new IllegalArgumentException(PasswordPolicy.MESSAGE);
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        log.info("Пароль пользователя {} изменен", login);
    }

    private User requireUser(String login) {
        return userRepository.findById(login)
                .orElseThrow(() -> new IllegalArgumentException("Пользователь не найден"));
    }

    private Role requireRole(Long roleId) {
        return roleRepository.findById(roleId)
                .orElseThrow(() -> new IllegalArgumentException("Роль с ID " + roleId + " не найдена"));
    }
}
