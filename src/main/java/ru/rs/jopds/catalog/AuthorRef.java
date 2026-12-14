package ru.rs.jopds.catalog;

/**
 * Автор, как его получают страницы: в списках авторов (поиск, навигация по алфавиту)
 * и на карточке книги.
 *
 * @param authorId  ID автора каталога; null, если автор не найден в каталоге — имя показывается без ссылки
 * @param fullName  полное имя: «Фамилия Имя Отчество»
 * @param bookCount сколько у автора книг; заполнен только в списках авторов
 */
public record AuthorRef(Long authorId, String fullName, Integer bookCount) {
}
