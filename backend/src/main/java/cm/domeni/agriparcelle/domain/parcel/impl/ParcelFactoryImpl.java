package cm.domeni.agriparcelle.domain.parcel.impl;

import cm.domeni.agriparcelle.domain.exception.InvalidParcelGeometryException;
import cm.domeni.agriparcelle.domain.parcel.Parcel;
import cm.domeni.agriparcelle.domain.parcel.ParcelData;
import cm.domeni.agriparcelle.domain.parcel.ParcelFactory;
import cm.domeni.agriparcelle.domain.parcel.ParcelId;
import cm.domeni.agriparcelle.domain.parcel.ParcelMetrics;
import cm.domeni.agriparcelle.domain.parcel.ParcelName;
import cm.domeni.agriparcelle.domain.parcel.ParcelRepository;
import cm.domeni.agriparcelle.domain.parcel.ParcelStatus;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class ParcelFactoryImpl implements ParcelFactory {
  private final ParcelRepository parcelRepository;
  private final Clock clock;

  @Override
  public Parcel create(ParcelData parcelData) {
    ParcelMetrics metrics = parcelRepository.calculateMetrics(parcelData.boundary());
    if (metrics.areaHectares() == null || metrics.areaHectares().compareTo(BigDecimal.ZERO) <= 0) {
      throw new InvalidParcelGeometryException("parcel boundary polygon area must be positive");
    }
    return parcelRepository.save(
        Parcel.builder()
            .id(new ParcelId(UUID.randomUUID()))
            .name(new ParcelName(parcelData.name()))
            .farmId(parcelData.farmId())
            .cropType(parcelData.cropType())
            .status(ParcelStatus.ACTIVE)
            .areaHectares(metrics.areaHectares())
            .perimeterM(metrics.perimeterM())
            .soilType(parcelData.soilType())
            .boundary(parcelData.boundary())
            .createdAt(Instant.now(clock))
            .build());
  }
}
