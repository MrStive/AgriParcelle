package cm.domeni.agriparcelle.domain.exception;

public class InvalidRefreshTokenException extends DomainException {
  public static final String CODE = "AGRIPARCELLE-401-002";

  public InvalidRefreshTokenException(String message) {
    super(CODE, message);
  }

  public InvalidRefreshTokenException() {
    this("refresh token is invalid, revoked or expired");
  }
}
