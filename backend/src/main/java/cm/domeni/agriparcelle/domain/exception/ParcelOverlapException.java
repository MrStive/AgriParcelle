package cm.domeni.agriparcelle.domain.exception;

import java.util.UUID;

public class ParcelOverlapException extends DomainException {
  public static final String CODE = "AGRIPARCELLE-409-001";

  private final UUID conflictingParcelId;

  public ParcelOverlapException(UUID conflictingParcelId) {
    super(CODE, "parcel overlaps existing parcel " + conflictingParcelId);
    this.conflictingParcelId = conflictingParcelId;
  }

  public UUID getConflictingParcelId() {
    return conflictingParcelId;
  }
}
