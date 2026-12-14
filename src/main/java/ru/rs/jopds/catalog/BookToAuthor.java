package ru.rs.jopds.catalog;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import jakarta.persistence.*;

@Entity
@Table(name = "book_to_author")
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BookToAuthor {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "book_id")
    private Long bookId;
    @Column(name = "author_id")
    private Long authorId;
}
