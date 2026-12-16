package cm.domeni.agriparcelle.domain.exception;

public class CropCycleNotFoundException extends DomainException {
  public static final String CODE = "AGRIPARCELLE-404-005";

  public CropCycleNotFoundException(String message) {
    super(CODE, message);
  }

  public CropCycleNotFoundException() {
    this("crop cycle not found");
  }
}
