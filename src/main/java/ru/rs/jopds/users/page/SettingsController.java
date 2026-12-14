package ru.rs.jopds.users.page;

import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import ru.rs.jopds.users.UserSettingsService;

import java.util.Map;

/**
 * Контроллер для настроек пользователя
 */
@Controller
@RequestMapping("/settings")
@RequiredArgsConstructor
public class SettingsController {

    /** Сообщения об итогах действий, после которых пользователь возвращается на страницу настроек */
    private static final Map<String, String> SUCCESS_MESSAGES = Map.of(
            "saved", "Настройки успешно сохранены",
            "password_changed", "Пароль успешно изменен");

    private final UserSettingsService userSettingsService;

    /**
     * Страница настроек пользователя
     */
    @GetMapping
    public String settingsPage(@RequestParam(required = false) String success,
                               Authentication authentication,
                               Model model) {
        model.addAttribute("settings", userSettingsService.getOrCreate(authentication.getName()));
        model.addAttribute("success", success == null ? null : SUCCESS_MESSAGES.get(success));
        return "settings";
    }

    /**
     * Сохранение настроек поиска
     */
    @PostMapping("/search-filters")
    public String saveSearchFilters(
            Authentication authentication,
            @RequestParam(defaultValue = "false") boolean searchRussian,
            @RequestParam(defaultValue = "false") boolean searchEnglish,
            @RequestParam(defaultValue = "false") boolean searchOtherLanguages) {
        // Неотмеченный чекбокс не отправляется — значит, язык выключен
        userSettingsService.saveSettings(authentication.getName(), searchRussian, searchEnglish, searchOtherLanguages);
        return "redirect:/settings?success=saved";
    }
}
