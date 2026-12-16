package cm.domeni.agriparcelle.domain.exception;

public class AccountAlreadyExistsException extends DomainException {
  public static final String CODE = "AGRIPARCELLE-409-002";

  public AccountAlreadyExistsException(String message) {
    super(CODE, message);
  }
}
