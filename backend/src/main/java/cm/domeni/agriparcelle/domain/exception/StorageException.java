package cm.domeni.agriparcelle.domain.exception;

public class StorageException extends DomainException {
  public static final String CODE = "AGRIPARCELLE-500-002";

  public StorageException(String message) {
    super(CODE, message);
  }

  public StorageException(String message, Throwable cause) {
    super(CODE, message, cause);
  }
}
