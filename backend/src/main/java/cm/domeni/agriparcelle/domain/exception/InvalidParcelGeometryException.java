package cm.domeni.agriparcelle.domain.exception;

public class InvalidParcelGeometryException extends DomainException {
  public static final String CODE = "AGRIPARCELLE-422-001";

  public InvalidParcelGeometryException(String message) {
    super(CODE, message);
  }

  public InvalidParcelGeometryException(String message, Throwable cause) {
    super(CODE, message, cause);
  }
}
