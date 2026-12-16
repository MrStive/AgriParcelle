package cm.domeni.agriparcelle.domain.user;

import java.util.Optional;

public interface UserFetcher {

  User getById(UserId userId);

  Optional<User> findByEmail(String email);
}
