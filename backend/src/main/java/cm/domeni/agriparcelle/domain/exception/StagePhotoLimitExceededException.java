package cm.domeni.agriparcelle.domain.exception;

public class StagePhotoLimitExceededException extends DomainException {
  public static final String CODE = "AGRIPARCELLE-409-002";

  public StagePhotoLimitExceededException(String message) {
    super(CODE, message);
  }
}
