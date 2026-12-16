package cm.domeni.agriparcelle.domain.user;

import java.util.Optional;

public interface RefreshTokenRepository {

  RefreshToken save(RefreshToken value);

  Optional<RefreshToken> findByTokenHash(String tokenHash);
}
