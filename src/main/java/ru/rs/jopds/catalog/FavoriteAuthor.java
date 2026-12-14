package ru.rs.jopds.catalog;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import jakarta.persistence.*;

/**
 * Entity для хранения избранных авторов пользователя
 */
@Entity
@Table(name = "favorite_author")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FavoriteAuthor {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "book_author_id", nullable = false)
    private Long bookAuthorId;

    @Column(name = "username", nullable = false, length = 100)
    private String username;

    @Column(name = "full_name", length = 500)
    private String fullName;
}
