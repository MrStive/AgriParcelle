package cm.domeni.agriparcelle.domain.parcel.impl;

import cm.domeni.agriparcelle.domain.exception.InvalidParcelGeometryException;
import cm.domeni.agriparcelle.domain.parcel.Parcel;
import cm.domeni.agriparcelle.domain.parcel.ParcelMetrics;
import cm.domeni.agriparcelle.domain.parcel.ParcelName;
import cm.domeni.agriparcelle.domain.parcel.ParcelRepository;
import cm.domeni.agriparcelle.domain.parcel.ParcelUpdateData;
import cm.domeni.agriparcelle.domain.parcel.ParcelUpdater;
import java.math.BigDecimal;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class ParcelUpdaterImpl implements ParcelUpdater {

  private final ParcelRepository parcelRepository;

  @Override
  public Parcel update(Parcel parcel, ParcelUpdateData data) {
    if (data.name() != null) {
      parcel.setName(new ParcelName(data.name()));
    }
    if (data.cropType() != null) {
      parcel.setCropType(data.cropType());
    }
    if (data.status() != null) {
      parcel.setStatus(data.status());
    }
    if (data.soilType() != null) {
      parcel.setSoilType(data.soilType());
    }
    if (data.boundary() != null) {
      ParcelMetrics metrics = parcelRepository.calculateMetrics(data.boundary());
      if (metrics.areaHectares() == null
          || metrics.areaHectares().compareTo(BigDecimal.ZERO) <= 0) {
        throw new InvalidParcelGeometryException("parcel boundary polygon area must be positive");
      }
      parcel.setBoundary(data.boundary());
      parcel.setAreaHectares(metrics.areaHectares());
      parcel.setPerimeterM(metrics.perimeterM());
    }
    return parcelRepository.save(parcel);
  }

  @Override
  public void delete(Parcel parcel) {
    parcel.markAsDeleted();
    parcelRepository.save(parcel);
  }
}
