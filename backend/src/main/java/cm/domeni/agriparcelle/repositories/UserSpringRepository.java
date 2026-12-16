package cm.domeni.agriparcelle.repositories;

import cm.domeni.agriparcelle.domain.user.User;
import cm.domeni.agriparcelle.domain.user.UserId;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserSpringRepository extends JpaRepository<User, UserId> {

  @Query("select u from User u where lower(u.email.value) = lower(:email)")
  Optional<User> findByEmail(@Param("email") String email);

  @Query("select u from User u where u.phone = :phone")
  Optional<User> findByPhone(@Param("phone") String phone);
}
