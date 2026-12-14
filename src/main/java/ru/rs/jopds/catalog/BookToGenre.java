package ru.rs.jopds.catalog;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import jakarta.persistence.*;

@Entity
@Table(name = "book_to_genre")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BookToGenre {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "book_id")
    private Long bookId;
    @Column(name = "genre_id")
    private String genreId;
}
