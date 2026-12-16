package cm.domeni.agriparcelle.domain.parcel.impl;

import cm.domeni.agriparcelle.domain.exception.ParcelNotFoundException;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.parcel.Parcel;
import cm.domeni.agriparcelle.domain.parcel.ParcelFetcher;
import cm.domeni.agriparcelle.domain.parcel.ParcelId;
import cm.domeni.agriparcelle.domain.parcel.ParcelRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.locationtech.jts.geom.Polygon;

@RequiredArgsConstructor
public class ParcelFetcherImpl implements ParcelFetcher {

  private final ParcelRepository parcelRepository;

  @Override
  public List<Parcel> loadAllParcels() {
    return parcelRepository.findAll();
  }

  @Override
  public List<Parcel> loadParcelsByFarm(FarmId farmId) {
    return parcelRepository.findByFarmId(farmId);
  }

  @Override
  public Parcel getById(UUID parcelId) {
    return parcelRepository
        .loadParcel(new ParcelId(parcelId))
        .orElseThrow(ParcelNotFoundException::new);
  }

  @Override
  public Parcel getByIdForFarm(UUID parcelId, FarmId farmId) {
    return parcelRepository
        .loadParcelForFarm(new ParcelId(parcelId), farmId)
        .orElseThrow(ParcelNotFoundException::new);
  }

  @Override
  public Optional<ParcelId> findOverlappingParcelId(
      FarmId farmId, Polygon boundary, @Nullable ParcelId excludedParcelId) {
    return parcelRepository.findOverlappingParcelId(farmId, boundary, excludedParcelId);
  }
}
