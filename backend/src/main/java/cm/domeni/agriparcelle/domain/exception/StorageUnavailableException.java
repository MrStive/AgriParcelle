package cm.domeni.agriparcelle.domain.exception;

public class StorageUnavailableException extends DomainException {
  public static final String CODE = "AGRIPARCELLE-503-001";

  public StorageUnavailableException(String message) {
    super(CODE, message);
  }
}
