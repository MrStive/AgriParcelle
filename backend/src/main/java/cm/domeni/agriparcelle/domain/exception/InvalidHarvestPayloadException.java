package cm.domeni.agriparcelle.domain.exception;

public class InvalidHarvestPayloadException extends DomainException {
  public static final String CODE = "AGRIPARCELLE-400-007";

  public InvalidHarvestPayloadException(String message) {
    super(CODE, message);
  }
}
