package cm.domeni.agriparcelle.domain.parcel;

import cm.domeni.agriparcelle.domain.farm.FarmId;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.locationtech.jts.geom.Polygon;

public interface ParcelFetcher {

  List<Parcel> loadAllParcels();

  List<Parcel> loadParcelsByFarm(FarmId farmId);

  Parcel getById(UUID parcelId);

  Parcel getByIdForFarm(UUID parcelId, FarmId farmId);

  Optional<ParcelId> findOverlappingParcelId(
      FarmId farmId, Polygon boundary, @Nullable ParcelId excludedParcelId);
}
