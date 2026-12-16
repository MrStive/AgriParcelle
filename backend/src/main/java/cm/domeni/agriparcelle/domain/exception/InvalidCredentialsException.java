package cm.domeni.agriparcelle.domain.exception;

public class InvalidCredentialsException extends DomainException {
  public static final String CODE = "AGRIPARCELLE-401-001";

  public InvalidCredentialsException(String message) {
    super(CODE, message);
  }

  public InvalidCredentialsException() {
    this("invalid email or password");
  }
}
