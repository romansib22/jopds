package ru.rs.jopds.users.page;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import ru.rs.jopds.users.PasswordPolicy;
import ru.rs.jopds.users.UserService;

/**
 * Контроллер для администрирования пользователей
 *
 * Итог операции сообщается flash-атрибутами: сообщение показывается на странице один раз
 * и не уносится в адрес, как это было с redirect:/admin?error=...
 */
@Controller
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminController {

    private final UserService userService;

    /** Версия сборки есть в jar; в запуске из IDE её нет */
    private final ObjectProvider<BuildProperties> buildProperties;

    /**
     * Страница администрирования
     */
    @GetMapping
    public String adminPage(Authentication authentication, Model model) {
        model.addAttribute("users", userService.getUsers());
        model.addAttribute("roles", userService.getRoles());
        // Имя текущего пользователя — шаблон не даёт деактивировать самого себя
        model.addAttribute("currentUserLogin", authentication.getName());
        model.addAttribute("appVersion", appVersion());
        model.addAttribute("passwordMinLength", PasswordPolicy.MIN_LENGTH);
        return "admin";
    }

    /**
     * Создание нового пользователя
     */
    @PostMapping("/users/create")
    public String createUser(@Valid @ModelAttribute CreateUserForm form, RedirectAttributes attributes) {
        return apply(attributes, "Пользователь успешно создан",
                () -> userService.createUser(form.login(), form.password(), form.roleId(), form.description()));
    }

    /**
     * Обновление роли пользователя
     */
    @PostMapping("/users/{login}/role")
    public String updateUserRole(@PathVariable String login, @Valid @ModelAttribute RoleForm form,
                                 RedirectAttributes attributes) {
        return apply(attributes, "Роль пользователя обновлена", () -> userService.updateRole(login, form.roleId()));
    }

    /**
     * Деактивация пользователя
     */
    @PostMapping("/users/{login}/deactivate")
    public String deactivateUser(Authentication authentication, @PathVariable String login, RedirectAttributes attributes) {
        // Пользователь не может деактивировать сам себя
        if (authentication.getName().equals(login)) {
            attributes.addFlashAttribute("error", "Нельзя деактивировать самого себя");
            return "redirect:/admin";
        }

        return apply(attributes, "Пользователь деактивирован", () -> userService.setActive(login, false));
    }

    /**
     * Активация пользователя
     */
    @PostMapping("/users/{login}/activate")
    public String activateUser(@PathVariable String login, RedirectAttributes attributes) {
        return apply(attributes, "Пользователь активирован", () -> userService.setActive(login, true));
    }

    /**
     * Выполняет действие и сообщает его итог на странице администрирования.
     * Недопустимые данные сервис описывает IllegalArgumentException — его текст
     * показывается пользователю; непредвиденные ошибки не перехватываются
     */
    private static String apply(RedirectAttributes attributes, String successMessage, Runnable action) {
        try {
            action.run();
            attributes.addFlashAttribute("success", successMessage);
        } catch (IllegalArgumentException e) {
            attributes.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin";
    }

    /** Форма не прошла проверку: сообщение — тем же баннером, что и итог действия */
    @ExceptionHandler(BindException.class)
    public String invalidForm(BindException e, RedirectAttributes attributes) {
        attributes.addFlashAttribute("error", e.getBindingResult().getAllErrors().get(0).getDefaultMessage());
        return "redirect:/admin";
    }

    /** Версия приложения из META-INF/build-info.properties; без неё — «dev» */
    private String appVersion() {
        BuildProperties build = buildProperties.getIfAvailable();
        return build != null ? build.getVersion() : "dev";
    }
}
