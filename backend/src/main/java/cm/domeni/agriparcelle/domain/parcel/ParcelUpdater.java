package cm.domeni.agriparcelle.domain.parcel;

public interface ParcelUpdater {

  Parcel update(Parcel parcel, ParcelUpdateData data);

  void delete(Parcel parcel);
}
