package cm.domeni.agriparcelle.domain.exception;

public class InvalidParcelPayloadException extends DomainException {
  public static final String CODE = "AGRIPARCELLE-400-002";

  public InvalidParcelPayloadException(String message) {
    super(CODE, message);
  }

  public InvalidParcelPayloadException() {
    this("invalid parcel payload");
  }
}
