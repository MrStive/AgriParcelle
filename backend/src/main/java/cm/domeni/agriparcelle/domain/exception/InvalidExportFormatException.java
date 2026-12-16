package cm.domeni.agriparcelle.domain.exception;

public class InvalidExportFormatException extends DomainException {
  public static final String CODE = "AGRIPARCELLE-400-008";

  public InvalidExportFormatException(String message) {
    super(CODE, message);
  }
}
