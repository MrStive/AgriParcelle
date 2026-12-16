package cm.domeni.agriparcelle.domain.parcel.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;

import cm.domeni.agriparcelle.domain.exception.InvalidParcelGeometryException;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.parcel.CropType;
import cm.domeni.agriparcelle.domain.parcel.Parcel;
import cm.domeni.agriparcelle.domain.parcel.ParcelData;
import cm.domeni.agriparcelle.domain.parcel.ParcelMetrics;
import cm.domeni.agriparcelle.domain.parcel.ParcelRepository;
import cm.domeni.agriparcelle.domain.parcel.ParcelStatus;
import cm.domeni.agriparcelle.domain.parcel.SoilType;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ParcelFactoryImplTest {

  private static final Instant NOW = Instant.parse("2026-01-15T10:00:00Z");
  private static final GeometryFactory GEOMETRY_FACTORY =
      new GeometryFactory(new PrecisionModel(), 4326);

  @Mock private ParcelRepository parcelRepository;

  @Test
  void createShouldBuildAndPersistParcelFromParcelData() {
    // Given
    Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    ParcelFactoryImpl parcelFactory = new ParcelFactoryImpl(parcelRepository, clock);
    FarmId farmId = new FarmId(UUID.randomUUID());
    Polygon boundary = square();
    ParcelData input =
        ParcelData.builder()
            .name("Parcelle Manguier")
            .farmId(farmId)
            .cropType(CropType.MAIZE)
            .soilType(SoilType.FERRALSOL)
            .boundary(boundary)
            .build();
    Parcel persistedParcel = new Parcel();
    given(parcelRepository.calculateMetrics(boundary))
        .willReturn(new ParcelMetrics(new BigDecimal("218.5000"), new BigDecimal("5960.00")));
    given(parcelRepository.save(any(Parcel.class))).willReturn(persistedParcel);

    // When
    Parcel result = parcelFactory.create(input);

    // Then
    assertThat(result).isSameAs(persistedParcel);

    ArgumentCaptor<Parcel> parcelCaptor = ArgumentCaptor.forClass(Parcel.class);
    then(parcelRepository).should().save(parcelCaptor.capture());

    Parcel parcelToSave = parcelCaptor.getValue();
    assertThat(parcelToSave.getId()).isNotNull();
    assertThat(parcelToSave.getId().getValue()).isNotBlank();
    assertThat(parcelToSave.getName()).isNotNull();
    assertThat(parcelToSave.getName().getValue()).isEqualTo("Parcelle Manguier");
    assertThat(parcelToSave.getFarmId()).isEqualTo(farmId);
    assertThat(parcelToSave.getCropType()).isEqualTo(CropType.MAIZE);
    assertThat(parcelToSave.getSoilType()).isEqualTo(SoilType.FERRALSOL);
    assertThat(parcelToSave.getStatus()).isEqualTo(ParcelStatus.ACTIVE);
    assertThat(parcelToSave.getAreaHectares()).isEqualByComparingTo("218.5000");
    assertThat(parcelToSave.getPerimeterM()).isEqualByComparingTo("5960.00");
    assertThat(parcelToSave.getBoundary()).isEqualTo(boundary);
    assertThat(parcelToSave.getCreatedAt()).isEqualTo(NOW);
  }

  @Test
  void createWhenComputedAreaIsNotPositiveShouldThrowInvalidParcelGeometryException() {
    Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    ParcelFactoryImpl parcelFactory = new ParcelFactoryImpl(parcelRepository, clock);
    Polygon boundary = square();
    ParcelData input =
        ParcelData.builder()
            .name("Parcelle Minuscule")
            .farmId(new FarmId(UUID.randomUUID()))
            .cropType(CropType.MAIZE)
            .boundary(boundary)
            .build();
    given(parcelRepository.calculateMetrics(boundary))
        .willReturn(new ParcelMetrics(BigDecimal.ZERO, BigDecimal.ZERO));

    assertThatThrownBy(() -> parcelFactory.create(input))
        .isInstanceOf(InvalidParcelGeometryException.class)
        .hasMessage("parcel boundary polygon area must be positive");

    then(parcelRepository).should(never()).save(any(Parcel.class));
  }

  private Polygon square() {
    return GEOMETRY_FACTORY.createPolygon(
        new Coordinate[] {
          new Coordinate(11.49, 3.86),
          new Coordinate(11.505, 3.86),
          new Coordinate(11.505, 3.872),
          new Coordinate(11.49, 3.872),
          new Coordinate(11.49, 3.86)
        });
  }
}
