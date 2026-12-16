package cm.domeni.agriparcelle.domain.user;

import java.util.Optional;

public interface UserRepository {

  User save(User value);

  Optional<User> loadUser(UserId userId);

  Optional<User> findByEmail(String email);

  Optional<User> findByPhone(String phone);
}
