package ru.rs.jopds.users;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import jakarta.persistence.*;

/**
 * Настройки пользователя (фильтры поиска)
 */
@Entity
@Table(name = "user_settings")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserSettings {
    
    @Id
    @Column(name = "user_login", length = 100)
    private String userLogin;

    @Column(name = "search_russian")
    @Builder.Default
    private Boolean searchRussian = true;
    
    @Column(name = "search_english")
    @Builder.Default
    private Boolean searchEnglish = true;
    
    @Column(name = "search_other_languages")
    @Builder.Default
    private Boolean searchOtherLanguages = true;
}
