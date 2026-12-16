package cm.domeni.agriparcelle.domain.exception;

public class InvalidStagePhotoException extends DomainException {
  public static final String CODE = "AGRIPARCELLE-400-006";

  public InvalidStagePhotoException(String message) {
    super(CODE, message);
  }
}
