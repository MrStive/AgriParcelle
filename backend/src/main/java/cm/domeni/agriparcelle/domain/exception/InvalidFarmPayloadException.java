package cm.domeni.agriparcelle.domain.exception;

public class InvalidFarmPayloadException extends DomainException {
  public static final String CODE = "AGRIPARCELLE-400-003";

  public InvalidFarmPayloadException(String message) {
    super(CODE, message);
  }

  public InvalidFarmPayloadException() {
    this("invalid farm payload");
  }
}
