package cm.domeni.agriparcelle.domain.farm;

import cm.domeni.agriparcelle.domain.user.UserId;

public interface FarmFactory {

  Farm create(FarmData farmData, UserId ownerId);
}
