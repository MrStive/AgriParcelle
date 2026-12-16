package cm.domeni.agriparcelle.domain.exception;

public class InvalidCropCyclePayloadException extends DomainException {
  public static final String CODE = "AGRIPARCELLE-400-004";

  public InvalidCropCyclePayloadException(String message) {
    super(CODE, message);
  }
}
