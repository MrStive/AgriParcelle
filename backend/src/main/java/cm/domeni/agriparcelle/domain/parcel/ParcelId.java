package cm.domeni.agriparcelle.domain.parcel;

import jakarta.persistence.Embeddable;
import java.io.Serializable;
import java.util.UUID;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NonNull;

@Embeddable
@Getter
@EqualsAndHashCode
public class ParcelId implements Serializable {
  private String value;

  public ParcelId(@NonNull UUID value) {
    this.value = value.toString();
  }

  public ParcelId() {
    this.value = UUID.randomUUID().toString();
  }

  public UUID toUUID() {
    return UUID.fromString(value);
  }
}
