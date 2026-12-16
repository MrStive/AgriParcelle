package cm.domeni.agriparcelle.domain.exception;

public class FarmNotFoundException extends DomainException {
  public static final String CODE = "AGRIPARCELLE-404-002";

  public FarmNotFoundException(String message) {
    super(CODE, message);
  }

  public FarmNotFoundException() {
    this("farm not found");
  }
}
