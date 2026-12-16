package cm.domeni.agriparcelle.domain.exception;

public class UnsupportedStagePhotoFormatException extends DomainException {
  public static final String CODE = "AGRIPARCELLE-415-001";

  public UnsupportedStagePhotoFormatException(String message) {
    super(CODE, message);
  }
}
