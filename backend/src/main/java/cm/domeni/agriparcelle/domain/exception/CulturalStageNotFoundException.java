package cm.domeni.agriparcelle.domain.exception;

public class CulturalStageNotFoundException extends DomainException {
  public static final String CODE = "AGRIPARCELLE-404-006";

  public CulturalStageNotFoundException(String message) {
    super(CODE, message);
  }

  public CulturalStageNotFoundException() {
    this("cultural stage not found");
  }
}
