package cm.domeni.agriparcelle.domain.parcel.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import cm.domeni.agriparcelle.domain.exception.InvalidParcelGeometryException;
import cm.domeni.agriparcelle.domain.parcel.CropType;
import cm.domeni.agriparcelle.domain.parcel.Parcel;
import cm.domeni.agriparcelle.domain.parcel.ParcelId;
import cm.domeni.agriparcelle.domain.parcel.ParcelMetrics;
import cm.domeni.agriparcelle.domain.parcel.ParcelName;
import cm.domeni.agriparcelle.domain.parcel.ParcelRepository;
import cm.domeni.agriparcelle.domain.parcel.ParcelStatus;
import cm.domeni.agriparcelle.domain.parcel.ParcelUpdateData;
import cm.domeni.agriparcelle.domain.parcel.SoilType;
import java.math.BigDecimal;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ParcelUpdaterImplTest {

  private static final GeometryFactory GEOMETRY_FACTORY =
      new GeometryFactory(new PrecisionModel(), 4326);

  @Mock private ParcelRepository parcelRepository;

  @InjectMocks private ParcelUpdaterImpl parcelUpdater;

  @Test
  void updateMetadataWithoutBoundaryShouldNotRecalculateMetrics() {
    Parcel parcel = existingParcel();
    ParcelUpdateData data =
        ParcelUpdateData.builder()
            .name("Parcelle Renommée")
            .cropType(CropType.COCOA)
            .status(ParcelStatus.FALLOW)
            .soilType(SoilType.HYDROMORPHIC)
            .build();
    given(parcelRepository.save(parcel)).willReturn(parcel);

    Parcel updated = parcelUpdater.update(parcel, data);

    assertThat(updated.getName().getValue()).isEqualTo("Parcelle Renommée");
    assertThat(updated.getCropType()).isEqualTo(CropType.COCOA);
    assertThat(updated.getStatus()).isEqualTo(ParcelStatus.FALLOW);
    assertThat(updated.getSoilType()).isEqualTo(SoilType.HYDROMORPHIC);
    assertThat(updated.getAreaHectares()).isEqualByComparingTo("10.0000");
    assertThat(updated.getPerimeterM()).isEqualByComparingTo("1200.00");
    then(parcelRepository).should(never()).calculateMetrics(any());
    then(parcelRepository).should().save(parcel);
  }

  @Test
  void updateWithBoundaryShouldRecalculateMetricsAndPersist() {
    Parcel parcel = existingParcel();
    Polygon newBoundary = square(11.55, 3.90);
    ParcelUpdateData data = ParcelUpdateData.builder().boundary(newBoundary).build();
    given(parcelRepository.calculateMetrics(newBoundary))
        .willReturn(new ParcelMetrics(new BigDecimal("123.4567"), new BigDecimal("4444.00")));
    given(parcelRepository.save(parcel)).willReturn(parcel);

    Parcel updated = parcelUpdater.update(parcel, data);

    assertThat(updated.getBoundary()).isEqualTo(newBoundary);
    assertThat(updated.getAreaHectares()).isEqualByComparingTo("123.4567");
    assertThat(updated.getPerimeterM()).isEqualByComparingTo("4444.00");
    then(parcelRepository).should().calculateMetrics(newBoundary);
    then(parcelRepository).should().save(parcel);
  }

  @Test
  void updateWithBoundaryWhenComputedAreaIsNotPositiveShouldThrowInvalidParcelGeometryException() {
    Parcel parcel = existingParcel();
    Polygon newBoundary = square(11.55, 3.90);
    ParcelUpdateData data = ParcelUpdateData.builder().boundary(newBoundary).build();
    given(parcelRepository.calculateMetrics(newBoundary))
        .willReturn(new ParcelMetrics(BigDecimal.ZERO, BigDecimal.ZERO));

    assertThatThrownBy(() -> parcelUpdater.update(parcel, data))
        .isInstanceOf(InvalidParcelGeometryException.class)
        .hasMessage("parcel boundary polygon area must be positive");

    then(parcelRepository).should(never()).save(any());
  }

  @Test
  void deleteShouldMarkParcelAsDeletedAndSave() {
    Parcel parcel = existingParcel();
    given(parcelRepository.save(parcel)).willReturn(parcel);

    parcelUpdater.delete(parcel);

    assertThat(parcel.isDeleted()).isTrue();
    then(parcelRepository).should().save(parcel);
  }

  private Parcel existingParcel() {
    return Parcel.builder()
        .id(new ParcelId(UUID.randomUUID()))
        .name(new ParcelName("Parcelle Initiale"))
        .cropType(CropType.MAIZE)
        .status(ParcelStatus.ACTIVE)
        .areaHectares(new BigDecimal("10.0000"))
        .perimeterM(new BigDecimal("1200.00"))
        .soilType(SoilType.FERRALSOL)
        .boundary(square(11.49, 3.86))
        .build();
  }

  private Polygon square(double minLon, double minLat) {
    return GEOMETRY_FACTORY.createPolygon(
        new Coordinate[] {
          new Coordinate(minLon, minLat),
          new Coordinate(minLon + 0.01, minLat),
          new Coordinate(minLon + 0.01, minLat + 0.01),
          new Coordinate(minLon, minLat + 0.01),
          new Coordinate(minLon, minLat)
        });
  }
}
