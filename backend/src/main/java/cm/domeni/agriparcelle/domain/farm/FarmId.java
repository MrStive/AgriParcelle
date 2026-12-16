package cm.domeni.agriparcelle.domain.farm;

import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.UUID;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NonNull;

@Embeddable
@Getter
@EqualsAndHashCode
public class FarmId implements Serializable {
  private String value;

  public FarmId(@NonNull UUID value) {
    this.value = value.toString();
  }

  public FarmId() {
    this.value = UUID.randomUUID().toString();
  }

  public UUID toUUID() {
    return UUID.fromString(value);
  }
}
