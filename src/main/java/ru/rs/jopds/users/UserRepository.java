package ru.rs.jopds.users;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository для работы с пользователями
 */
@Repository
public interface UserRepository extends JpaRepository<User, String> {

    boolean existsByLogin(String login);

    /** Данные активного пользователя для входа: хеш пароля и название роли */
    @Query("select u.password as password, r.name as roleName from User u join Role r on r.id = u.roleId "
            + "where u.login = :login and u.isActive = true")
    Optional<LoginView> findActiveLogin(@Param("login") String login);

    /** Строки страницы администрирования — без хеша пароля */
    @Query("select new ru.rs.jopds.users.UserRow(u.login, u.roleId, r.name, u.description, u.isActive) "
            + "from User u join Role r on r.id = u.roleId order by u.login")
    List<UserRow> findUserRows();

    /** Проекция {@link #findActiveLogin(String)} */
    interface LoginView {

        String getPassword();

        String getRoleName();
    }
}
