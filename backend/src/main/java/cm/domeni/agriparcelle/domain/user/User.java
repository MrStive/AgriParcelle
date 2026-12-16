package cm.domeni.agriparcelle.domain.user;

import cm.domeni.agriparcelle.domain.core.SoftDeleteJpaEntity;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.FieldNameConstants;
import org.hibernate.annotations.SQLRestriction;
import org.jspecify.annotations.Nullable;

@FieldNameConstants
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "t_user")
@SQLRestriction("c_deleted = false")
public class User extends SoftDeleteJpaEntity<UserId> {

  @EmbeddedId
  @AttributeOverride(name = "value", column = @Column(name = "c_id", length = 36))
  private UserId id = new UserId();

  @Column(name = "c_full_name", length = 120)
  private @Nullable String fullName;

  @Embedded
  @AttributeOverride(name = "value", column = @Column(name = "c_email", length = 255))
  private UserEmail email;

  @Column(name = "c_phone", length = 32)
  private @Nullable String phone;

  @Column(name = "c_password_hash", nullable = false, length = 255)
  private String passwordHash;

  @Enumerated(EnumType.STRING)
  @Column(name = "c_role", nullable = false, length = 32)
  private UserRole role;

  @Embedded
  @AttributeOverride(name = "value", column = @Column(name = "c_farm_id", length = 36))
  private @Nullable FarmId farmId;

  @Column(name = "c_created_at", nullable = false)
  private Instant createdAt;

  @Builder
  public User(
      @Nullable UserId id,
      @Nullable String fullName,
      UserEmail email,
      @Nullable String phone,
      String passwordHash,
      UserRole role,
      @Nullable FarmId farmId,
      Instant createdAt) {
    this.id = id != null ? id : new UserId();
    this.fullName = fullName;
    this.email = email;
    this.phone = phone;
    this.passwordHash = passwordHash;
    this.role = role;
    this.farmId = farmId;
    this.createdAt = createdAt;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof User user)) {
      return false;
    }
    return Objects.equals(id, user.id);
  }

  @Override
  public int hashCode() {
    return Objects.hashCode(id);
  }
}
