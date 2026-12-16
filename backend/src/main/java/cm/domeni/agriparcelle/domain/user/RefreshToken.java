package cm.domeni.agriparcelle.domain.user;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.FieldNameConstants;
import org.hibernate.annotations.SQLRestriction;

@FieldNameConstants
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "t_refresh_token")
@SQLRestriction("c_deleted = false")
public class RefreshToken {

  @EmbeddedId
  @AttributeOverride(name = "value", column = @Column(name = "c_id", length = 36))
  private RefreshTokenId id = new RefreshTokenId();

  @Embedded
  @AttributeOverride(name = "value", column = @Column(name = "c_user_id", length = 36))
  private UserId userId;

  @Column(name = "c_token_hash", nullable = false, length = 64)
  private String tokenHash;

  @Column(name = "c_expires_at", nullable = false)
  private Instant expiresAt;

  @Column(name = "c_revoked", nullable = false)
  private boolean revoked;

  @Column(name = "c_created_at", nullable = false)
  private Instant createdAt;

  @Builder
  public RefreshToken(
      RefreshTokenId id,
      UserId userId,
      String tokenHash,
      Instant expiresAt,
      boolean revoked,
      Instant createdAt) {
    this.id = id != null ? id : new RefreshTokenId();
    this.userId = userId;
    this.tokenHash = tokenHash;
    this.expiresAt = expiresAt;
    this.revoked = revoked;
    this.createdAt = createdAt;
  }

  public boolean isExpired(Instant now) {
    return !expiresAt.isAfter(now);
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof RefreshToken refreshToken)) {
      return false;
    }
    return Objects.equals(id, refreshToken.id);
  }

  @Override
  public int hashCode() {
    return Objects.hashCode(id);
  }
}
