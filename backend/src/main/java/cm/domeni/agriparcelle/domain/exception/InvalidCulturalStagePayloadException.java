package cm.domeni.agriparcelle.domain.exception;

public class InvalidCulturalStagePayloadException extends DomainException {
  public static final String CODE = "AGRIPARCELLE-400-005";

  public InvalidCulturalStagePayloadException(String message) {
    super(CODE, message);
  }
}
