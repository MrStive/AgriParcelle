package cm.domeni.agriparcelle.repositories;

import cm.domeni.agriparcelle.domain.user.RefreshToken;
import cm.domeni.agriparcelle.domain.user.RefreshTokenId;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RefreshTokenSpringRepository extends JpaRepository<RefreshToken, RefreshTokenId> {

  Optional<RefreshToken> findByTokenHash(String tokenHash);
}
