package cm.domeni.agriparcelle.domain.farm;

public interface FarmUpdater {

  Farm update(Farm farm, FarmData farmData);

  void delete(Farm farm);
}
