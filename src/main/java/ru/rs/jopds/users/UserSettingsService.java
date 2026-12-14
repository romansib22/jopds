package ru.rs.jopds.users;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Настройки пользователей: фильтр языков поиска
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserSettingsService {

    private final UserSettingsRepository userSettingsRepository;

    /** Настройки пользователя; записи ещё нет — создаётся со всеми языками */
    @Transactional
    public UserSettings getOrCreate(String userLogin) {
        return userSettingsRepository.findByUserLogin(userLogin)
                .orElseGet(() -> userSettingsRepository.save(UserSettings.builder().userLogin(userLogin).build()));
    }

    /** Сохраняет фильтр языков: неотмеченный в форме язык выключен */
    @Transactional
    public void saveSettings(String userLogin, boolean searchRussian, boolean searchEnglish,
                             boolean searchOtherLanguages) {
        UserSettings settings = getOrCreate(userLogin);
        settings.setSearchRussian(searchRussian);
        settings.setSearchEnglish(searchEnglish);
        settings.setSearchOtherLanguages(searchOtherLanguages);
        log.info("Настройки пользователя {} сохранены: русский={}, английский={}, другие={}",
                userLogin, searchRussian, searchEnglish, searchOtherLanguages);
    }

    /** Настройки пользователя, если они сохранялись */
    public Optional<UserSettings> getSettings(String userLogin) {
        return userSettingsRepository.findByUserLogin(userLogin);
    }
}
