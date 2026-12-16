package cm.domeni.agriparcelle.domain.exception;

public class ForbiddenOperationException extends DomainException {
  public static final String CODE = "AGRIPARCELLE-403-001";

  public ForbiddenOperationException(String message) {
    super(CODE, message);
  }

  public ForbiddenOperationException() {
    this("operation is not allowed for the current user");
  }
}
