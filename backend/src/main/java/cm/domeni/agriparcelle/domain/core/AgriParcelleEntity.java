package cm.domeni.agriparcelle.domain.core;

import java.io.Serializable;

public interface AgriParcelleEntity<ID extends Serializable> {

  ID getId();

  void setId(ID id);

  boolean isDeleted();

  void markAsDeleted();

  void markAsNotDeleted();
}
