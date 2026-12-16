package cm.domeni.agriparcelle.domain.crop;

import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.UUID;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NonNull;

@Embeddable
@Getter
@EqualsAndHashCode
public class CulturalStageId implements Serializable {
  private String value;

  public CulturalStageId(@NonNull UUID value) {
    this.value = value.toString();
  }

  public CulturalStageId() {
    this.value = UUID.randomUUID().toString();
  }

  public UUID toUUID() {
    return UUID.fromString(value);
  }
}
