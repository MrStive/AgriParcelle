package cm.domeni.agriparcelle.domain.exception;

public class CropNotFoundException extends DomainException {
  public static final String CODE = "AGRIPARCELLE-404-004";

  public CropNotFoundException(String message) {
    super(CODE, message);
  }

  public CropNotFoundException() {
    this("crop not found");
  }
}
