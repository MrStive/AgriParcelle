package cm.domeni.agriparcelle.domain.exception;

public class UserNotFoundException extends DomainException {
  public static final String CODE = "AGRIPARCELLE-404-003";

  public UserNotFoundException(String message) {
    super(CODE, message);
  }

  public UserNotFoundException() {
    this("user not found");
  }
}
