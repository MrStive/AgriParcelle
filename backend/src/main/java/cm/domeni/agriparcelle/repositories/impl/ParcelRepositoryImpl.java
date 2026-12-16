package cm.domeni.agriparcelle.repositories.impl;

import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.parcel.Parcel;
import cm.domeni.agriparcelle.domain.parcel.ParcelId;
import cm.domeni.agriparcelle.domain.parcel.ParcelMetrics;
import cm.domeni.agriparcelle.domain.parcel.ParcelRepository;
import cm.domeni.agriparcelle.repositories.ParcelSpringRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.locationtech.jts.geom.Polygon;

@RequiredArgsConstructor
public class ParcelRepositoryImpl implements ParcelRepository {
  private final ParcelSpringRepository parcelSpringRepository;

  @Override
  public Parcel save(Parcel value) {
    return parcelSpringRepository.save(value);
  }

  @Override
  public List<Parcel> findAll() {
    return new ArrayList<>(parcelSpringRepository.findAll());
  }

  @Override
  public List<Parcel> findByFarmId(FarmId farmId) {
    return parcelSpringRepository.findByFarmId(farmId);
  }

  @Override
  public Optional<Parcel> loadParcel(ParcelId parcelId) {
    return parcelSpringRepository.findById(parcelId);
  }

  @Override
  public Optional<Parcel> loadParcelForFarm(ParcelId parcelId, FarmId farmId) {
    return parcelSpringRepository.findByIdAndFarmId(parcelId, farmId);
  }

  @Override
  public ParcelMetrics calculateMetrics(Polygon boundary) {
    List<Object[]> rows = parcelSpringRepository.calculateMetrics(boundary.toText());
    if (rows.isEmpty()) {
      throw new IllegalStateException("PostGIS did not return parcel metrics");
    }
    Object[] row = rows.get(0);
    if (row.length < 2 || row[0] == null || row[1] == null) {
      throw new IllegalStateException("PostGIS returned incomplete parcel metrics");
    }
    return new ParcelMetrics(toBigDecimal(row[0]), toBigDecimal(row[1]));
  }

  @Override
  public Optional<ParcelId> findOverlappingParcelId(
      FarmId farmId, Polygon boundary, @Nullable ParcelId excludedParcelId) {
    List<String> ids =
        excludedParcelId == null
            ? parcelSpringRepository.findOverlappingParcelIds(farmId.getValue(), boundary.toText())
            : parcelSpringRepository.findOverlappingParcelIdsExcluding(
                farmId.getValue(), boundary.toText(), excludedParcelId.getValue());
    if (ids.isEmpty()) {
      return Optional.empty();
    }
    return Optional.of(new ParcelId(UUID.fromString(ids.get(0))));
  }

  private static BigDecimal toBigDecimal(Object value) {
    if (value instanceof BigDecimal bigDecimal) {
      return bigDecimal;
    }
    return new BigDecimal(value.toString());
  }
}
