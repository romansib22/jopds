-- Индекс по полному имени автора и начальные роли.
--
-- idx_full_name — поиск и навигация авторов идут по full_name (LIKE 'префикс%'
-- и поиск по частям имени), а индекса по колонке не было: каждый такой запрос
-- просматривал таблицу book_author целиком. Каталог при импорте переносится в эту
-- таблицу вместе со структурой (CREATE TABLE ... LIKE переносит и индексы), так что
-- при переимпорте индекс остаётся на месте.
--
-- Роли USER и ADMIN нужны приложению с первого запуска: пользователь admin создаётся
-- с ролью ADMIN, роль при входе читается по role_id. Раньше роли создавал
-- DataInitializer при старте; теперь это часть схемы, как справочник жанров (V9).
--
-- Идемпотентность: индекс — IF NOT EXISTS, как в V8/V13; роль добавляется только той
-- базы, где её нет (на базе, где роли создавал DataInitializer, они уже есть).

CREATE INDEX IF NOT EXISTS idx_full_name ON book_author(full_name);

INSERT INTO roles (name, description)
SELECT 'USER', 'Обычный пользователь'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'USER');

INSERT INTO roles (name, description)
SELECT 'ADMIN', 'Администратор'
WHERE NOT EXISTS (SELECT 1 FROM roles WHERE name = 'ADMIN');
