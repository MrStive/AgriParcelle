package cm.domeni.agriparcelle.service.mapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cm.domeni.agriparcelle.domain.exception.InvalidParcelGeometryException;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.parcel.CropType;
import cm.domeni.agriparcelle.domain.parcel.Parcel;
import cm.domeni.agriparcelle.domain.parcel.ParcelData;
import cm.domeni.agriparcelle.domain.parcel.ParcelId;
import cm.domeni.agriparcelle.domain.parcel.ParcelName;
import cm.domeni.agriparcelle.domain.parcel.ParcelStatus;
import cm.domeni.agriparcelle.domain.parcel.ParcelUpdateData;
import cm.domeni.agriparcelle.domain.parcel.SoilType;
import cm.domeni.generated.agriparcelle.dto.CreateParcelDTO;
import cm.domeni.generated.agriparcelle.dto.CropTypeDTO;
import cm.domeni.generated.agriparcelle.dto.GeoJsonPolygonDTO;
import cm.domeni.generated.agriparcelle.dto.ParcelDTO;
import cm.domeni.generated.agriparcelle.dto.ParcelPropertiesDTO;
import cm.domeni.generated.agriparcelle.dto.ParcelStatusDTO;
import cm.domeni.generated.agriparcelle.dto.SoilTypeDTO;
import cm.domeni.generated.agriparcelle.dto.UpdateParcelDTO;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.mapstruct.factory.Mappers;

class ParcelMapperTest {

  private static final GeometryFactory GEOMETRY_FACTORY =
      new GeometryFactory(new PrecisionModel(), 4326);

  private final ParcelMapper parcelMapper = Mappers.getMapper(ParcelMapper.class);

  @Test
  void mapCreateParcelDtoShouldReturnParcelDataWithGeometryAndCropType() {
    // Given
    UUID farmId = UUID.randomUUID();
    CreateParcelDTO input =
        new CreateParcelDTO()
            .name("Parcelle Manguier")
            .farmId(farmId)
            .cropType(CropTypeDTO.MAIZE)
            .areaHectares(218.5)
            .perimeterM(5960.0)
            .soilType(SoilTypeDTO.FERRALSOL)
            .boundary(geojson());

    // When
    ParcelData result = parcelMapper.map(input);

    // Then
    assertThat(result).isNotNull();
    assertThat(result.name()).isEqualTo("Parcelle Manguier");
    assertThat(result.farmId()).isEqualTo(new FarmId(farmId));
    assertThat(result.cropType()).isEqualTo(CropType.MAIZE);
    assertThat(result.areaHectares()).isEqualByComparingTo("218.5");
    assertThat(result.perimeterM()).isEqualByComparingTo("5960.0");
    assertThat(result.soilType()).isEqualTo(SoilType.FERRALSOL);
    assertThat(result.boundary()).isNotNull();
    assertThat(result.boundary().getSRID()).isEqualTo(4326);
    assertThat(result.boundary().isValid()).isTrue();
  }

  @Test
  void mapCreateParcelDtoWhenInputIsNullShouldReturnNull() {
    assertThat(parcelMapper.map((CreateParcelDTO) null)).isNull();
  }

  @Test
  void mapCreateParcelDtoWhenPolygonIsNotClosedShouldThrowInvalidParcelGeometryException() {
    CreateParcelDTO input =
        new CreateParcelDTO()
            .name("Open ring")
            .cropType(CropTypeDTO.CASSAVA)
            .boundary(
                new GeoJsonPolygonDTO()
                    .type(GeoJsonPolygonDTO.TypeEnum.POLYGON)
                    .coordinates(
                        List.of(
                            List.of(
                                List.of(11.49, 3.86),
                                List.of(11.505, 3.86),
                                List.of(11.505, 3.872),
                                List.of(11.49, 3.872)))));

    assertThatThrownBy(() -> parcelMapper.map(input))
        .isInstanceOf(InvalidParcelGeometryException.class)
        .hasMessageContaining("not closed");
  }

  @Test
  void mapCreateParcelDtoWhenPolygonIsSelfIntersectingShouldThrowInvalidParcelGeometryException() {
    CreateParcelDTO input =
        new CreateParcelDTO()
            .name("Bow tie")
            .cropType(CropTypeDTO.MAIZE)
            .boundary(
                new GeoJsonPolygonDTO()
                    .type(GeoJsonPolygonDTO.TypeEnum.POLYGON)
                    .coordinates(
                        List.of(
                            List.of(
                                List.of(0.0, 0.0),
                                List.of(2.0, 2.0),
                                List.of(2.0, 0.0),
                                List.of(0.0, 2.0),
                                List.of(0.0, 0.0)))));

    assertThatThrownBy(() -> parcelMapper.map(input))
        .isInstanceOf(InvalidParcelGeometryException.class)
        .hasMessageContaining("invalid");
  }

  @Test
  void mapCreateParcelDtoWhenRingHasFewerThanFourPositionsShouldThrowException() {
    CreateParcelDTO input =
        new CreateParcelDTO()
            .name("Too few points")
            .cropType(CropTypeDTO.MAIZE)
            .boundary(
                new GeoJsonPolygonDTO()
                    .type(GeoJsonPolygonDTO.TypeEnum.POLYGON)
                    .coordinates(
                        List.of(
                            List.of(
                                List.of(11.49, 3.86),
                                List.of(11.50, 3.86),
                                List.of(11.49, 3.86)))));

    assertThatThrownBy(() -> parcelMapper.map(input))
        .isInstanceOf(InvalidParcelGeometryException.class)
        .hasMessageContaining("at least 4 positions");
  }

  @Test
  void mapCreateParcelDtoWhenCoordinatesAreOutOfWgs84RangeShouldThrowException() {
    CreateParcelDTO input =
        new CreateParcelDTO()
            .name("Out of range")
            .cropType(CropTypeDTO.MAIZE)
            .boundary(
                new GeoJsonPolygonDTO()
                    .type(GeoJsonPolygonDTO.TypeEnum.POLYGON)
                    .coordinates(
                        List.of(
                            List.of(
                                List.of(181.0, 3.86),
                                List.of(182.0, 3.86),
                                List.of(182.0, -91.0),
                                List.of(181.0, -91.0),
                                List.of(181.0, 3.86)))));

    assertThatThrownBy(() -> parcelMapper.map(input))
        .isInstanceOf(InvalidParcelGeometryException.class)
        .hasMessageContaining("WGS84");
  }

  @Test
  void mapCreateParcelDtoWhenPolygonHasInteriorHoleShouldMapShellAndHole() {
    GeoJsonPolygonDTO withHole =
        new GeoJsonPolygonDTO()
            .type(GeoJsonPolygonDTO.TypeEnum.POLYGON)
            .coordinates(
                List.of(
                    List.of(
                        List.of(11.40, 3.80),
                        List.of(11.50, 3.80),
                        List.of(11.50, 3.90),
                        List.of(11.40, 3.90),
                        List.of(11.40, 3.80)),
                    List.of(
                        List.of(11.42, 3.82),
                        List.of(11.42, 3.84),
                        List.of(11.44, 3.84),
                        List.of(11.44, 3.82),
                        List.of(11.42, 3.82))));
    CreateParcelDTO input =
        new CreateParcelDTO().name("Avec clairière").cropType(CropTypeDTO.COCOA).boundary(withHole);

    ParcelData result = parcelMapper.map(input);

    assertThat(result).isNotNull();
    assertThat(result.boundary()).isNotNull();
    assertThat(result.boundary().getNumInteriorRing()).isEqualTo(1);
    assertThat(result.boundary().isValid()).isTrue();
  }

  @Test
  void mapUpdateParcelDtoShouldMapFieldsAndBoundary() {
    UpdateParcelDTO updateDto =
        new UpdateParcelDTO()
            .name("Parcelle Modifiée")
            .cropType(CropTypeDTO.COFFEE)
            .status(ParcelStatusDTO.FALLOW)
            .soilType(SoilTypeDTO.VOLCANIC)
            .boundary(geojson());

    ParcelUpdateData result = parcelMapper.map(updateDto);

    assertThat(result).isNotNull();
    assertThat(result.name()).isEqualTo("Parcelle Modifiée");
    assertThat(result.cropType()).isEqualTo(CropType.COFFEE);
    assertThat(result.status()).isEqualTo(ParcelStatus.FALLOW);
    assertThat(result.soilType()).isEqualTo(SoilType.VOLCANIC);
    assertThat(result.boundary()).isNotNull();
    assertThat(result.boundary().getSRID()).isEqualTo(4326);
  }

  @Test
  void mapParcelShouldReturnParcelDtoWithGeoJsonBoundary() {
    // Given
    UUID expectedId = UUID.randomUUID();
    UUID farmId = UUID.randomUUID();
    Instant createdAt = Instant.parse("2026-01-15T10:00:00Z");
    Parcel input = new Parcel();
    input.setId(new ParcelId(expectedId));
    input.setName(new ParcelName("Parcelle Nkolbisson"));
    input.setFarmId(new FarmId(farmId));
    input.setCropType(CropType.COCOA);
    input.setStatus(ParcelStatus.ACTIVE);
    input.setAreaHectares(new BigDecimal("142.25"));
    input.setPerimeterM(new BigDecimal("5320.00"));
    input.setSoilType(SoilType.HYDROMORPHIC);
    input.setBoundary(square());
    input.setCreatedAt(createdAt);

    // When
    ParcelDTO result = parcelMapper.map(input);
    ParcelPropertiesDTO properties = parcelMapper.mapProperties(input);

    // Then
    assertThat(result).isNotNull();
    assertThat(result.getId()).isEqualTo(expectedId);
    assertThat(result.getName()).isEqualTo("Parcelle Nkolbisson");
    assertThat(result.getFarmId()).isEqualTo(farmId);
    assertThat(result.getCropType()).isEqualTo(CropTypeDTO.COCOA);
    assertThat(result.getStatus()).isEqualTo(ParcelStatusDTO.ACTIVE);
    assertThat(result.getAreaHectares()).isEqualTo(142.25);
    assertThat(result.getPerimeterM()).isEqualTo(5320.0);
    assertThat(result.getSoilType()).isEqualTo(SoilTypeDTO.HYDROMORPHIC);
    assertThat(result.getBoundary()).isNotNull();
    assertThat(result.getBoundary().getType()).isEqualTo(GeoJsonPolygonDTO.TypeEnum.POLYGON);
    assertThat(result.getBoundary().getCoordinates()).hasSize(1);
    assertThat(result.getBoundary().getCoordinates().get(0)).hasSize(5);
    assertThat(result.getCreatedAt()).isEqualTo(LocalDateTime.ofInstant(createdAt, ZoneOffset.UTC));

    assertThat(properties).isNotNull();
    assertThat(properties.getId()).isEqualTo(expectedId);
    assertThat(properties.getName()).isEqualTo("Parcelle Nkolbisson");
    assertThat(properties.getFarmId()).isEqualTo(farmId);
    assertThat(properties.getCropType()).isEqualTo(CropTypeDTO.COCOA);
    assertThat(properties.getStatus()).isEqualTo(ParcelStatusDTO.ACTIVE);
    assertThat(properties.getAreaHectares()).isEqualTo(142.25);
    assertThat(properties.getPerimeterM()).isEqualTo(5320.0);
    assertThat(properties.getSoilType()).isEqualTo(SoilTypeDTO.HYDROMORPHIC);
  }

  @Test
  void mapParcelWhenNameIsNullShouldReturnDtoWithNullName() {
    // Given
    Parcel input = new Parcel();
    input.setId(new ParcelId(UUID.randomUUID()));
    input.setName(null);

    // When
    ParcelDTO result = parcelMapper.map(input);

    // Then
    assertThat(result).isNotNull();
    assertThat(result.getName()).isNull();
  }

  private GeoJsonPolygonDTO geojson() {
    return new GeoJsonPolygonDTO()
        .type(GeoJsonPolygonDTO.TypeEnum.POLYGON)
        .coordinates(
            List.of(
                List.of(
                    List.of(11.49, 3.86),
                    List.of(11.505, 3.86),
                    List.of(11.505, 3.872),
                    List.of(11.49, 3.872),
                    List.of(11.49, 3.86))));
  }

  private Polygon square() {
    return GEOMETRY_FACTORY.createPolygon(
        new Coordinate[] {
          new Coordinate(11.52, 3.88),
          new Coordinate(11.534, 3.88),
          new Coordinate(11.534, 3.892),
          new Coordinate(11.52, 3.892),
          new Coordinate(11.52, 3.88)
        });
  }
}
