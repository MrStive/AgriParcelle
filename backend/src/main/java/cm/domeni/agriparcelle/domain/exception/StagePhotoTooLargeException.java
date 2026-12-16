package cm.domeni.agriparcelle.domain.exception;

public class StagePhotoTooLargeException extends DomainException {
  public static final String CODE = "AGRIPARCELLE-413-001";

  public StagePhotoTooLargeException(String message) {
    super(CODE, message);
  }
}
