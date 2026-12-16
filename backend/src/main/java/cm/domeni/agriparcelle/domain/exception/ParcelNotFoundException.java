package cm.domeni.agriparcelle.domain.exception;

public class ParcelNotFoundException extends DomainException {
  public static final String CODE = "AGRIPARCELLE-404-001";

  public ParcelNotFoundException(String message) {
    super(CODE, message);
  }

  public ParcelNotFoundException() {
    this("parcel not found");
  }
}
