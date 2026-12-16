package cm.domeni.agriparcelle.security;

import cm.domeni.agriparcelle.domain.user.UserRole;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public record CurrentUser(UUID userId, String email, UserRole role, @Nullable UUID farmId) {

  public boolean isAdmin() {
    return role == UserRole.ADMIN;
  }
}
