package cm.domeni.agriparcelle.domain.user;

import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.UUID;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NonNull;

@Embeddable
@Getter
@EqualsAndHashCode
public class RefreshTokenId implements Serializable {
  private String value;

  public RefreshTokenId(@NonNull UUID value) {
    this.value = value.toString();
  }

  public RefreshTokenId() {
    this.value = UUID.randomUUID().toString();
  }

  public UUID toUUID() {
    return UUID.fromString(value);
  }
}
