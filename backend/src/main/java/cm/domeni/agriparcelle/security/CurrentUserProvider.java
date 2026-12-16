package cm.domeni.agriparcelle.security;

import cm.domeni.agriparcelle.domain.exception.ForbiddenOperationException;
import cm.domeni.agriparcelle.domain.user.UserRole;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

@Component
public class CurrentUserProvider {

  public Optional<CurrentUser> getCurrentUser() {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)
        || !authentication.isAuthenticated()) {
      return Optional.empty();
    }

    Jwt jwt = jwtAuthentication.getToken();
    String subject = jwt.getSubject();
    String role = jwt.getClaimAsString("role");
    if (subject == null || subject.isBlank() || role == null || role.isBlank()) {
      throw new ForbiddenOperationException("token does not carry the required identity claims");
    }

    try {
      UUID userId = UUID.fromString(subject);
      UUID farmId = parseFarmId(jwt.getClaimAsString("farm_id"));
      String email = Optional.ofNullable(jwt.getClaimAsString("email")).orElse("");
      return Optional.of(new CurrentUser(userId, email, UserRole.valueOf(role), farmId));
    } catch (IllegalArgumentException exception) {
      throw new ForbiddenOperationException("token identity claims are malformed");
    }
  }

  public CurrentUser requireCurrentUser() {
    return getCurrentUser()
        .orElseThrow(() -> new ForbiddenOperationException("an authenticated user is required"));
  }

  private @Nullable UUID parseFarmId(@Nullable String farmId) {
    if (farmId == null || farmId.isBlank()) {
      return null;
    }
    return UUID.fromString(farmId);
  }
}
