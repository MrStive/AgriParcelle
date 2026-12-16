package cm.domeni.agriparcelle.domain.harvest;

import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.UUID;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NonNull;

@Embeddable
@Getter
@EqualsAndHashCode
public class HarvestId implements Serializable {
  private String value;

  public HarvestId(@NonNull UUID value) {
    this.value = value.toString();
  }

  public HarvestId() {
    this.value = UUID.randomUUID().toString();
  }

  public UUID toUUID() {
    return UUID.fromString(value);
  }
}
