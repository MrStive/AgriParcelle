package cm.domeni.agriparcelle.service.mapper;

import cm.domeni.agriparcelle.domain.exception.InvalidParcelGeometryException;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.parcel.Parcel;
import cm.domeni.agriparcelle.domain.parcel.ParcelData;
import cm.domeni.agriparcelle.domain.parcel.ParcelId;
import cm.domeni.agriparcelle.domain.parcel.ParcelName;
import cm.domeni.agriparcelle.domain.parcel.ParcelUpdateData;
import cm.domeni.generated.agriparcelle.dto.CreateParcelDTO;
import cm.domeni.generated.agriparcelle.dto.GeoJsonPolygonDTO;
import cm.domeni.generated.agriparcelle.dto.ParcelDTO;
import cm.domeni.generated.agriparcelle.dto.ParcelPropertiesDTO;
import cm.domeni.generated.agriparcelle.dto.UpdateParcelDTO;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.LineString;
import org.locationtech.jts.geom.LinearRing;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.locationtech.jts.operation.valid.IsValidOp;
import org.locationtech.jts.operation.valid.TopologyValidationError;
import org.mapstruct.BeanMapping;
import org.mapstruct.InjectionStrategy;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring", injectionStrategy = InjectionStrategy.CONSTRUCTOR)
public interface ParcelMapper {
  GeometryFactory GEOMETRY_FACTORY = new GeometryFactory(new PrecisionModel(), 4326);

  @BeanMapping(ignoreByDefault = true)
  @Mapping(target = "name", source = "name")
  @Mapping(target = "cropType", source = "cropType")
  @Mapping(target = "areaHectares", source = "areaHectares")
  @Mapping(target = "perimeterM", source = "perimeterM")
  @Mapping(target = "soilType", source = "soilType")
  @Mapping(target = "boundary", source = "boundary")
  @Mapping(target = "farmId", source = "farmId")
  @Nullable ParcelData map(@Nullable CreateParcelDTO parcelDTO);

  @BeanMapping(ignoreByDefault = true)
  @Mapping(target = "name", source = "name")
  @Mapping(target = "cropType", source = "cropType")
  @Mapping(target = "status", source = "status")
  @Mapping(target = "soilType", source = "soilType")
  @Mapping(target = "boundary", source = "boundary")
  @Nullable ParcelUpdateData map(@Nullable UpdateParcelDTO parcelDTO);

  @BeanMapping(ignoreByDefault = true)
  @Mapping(target = "id", source = "id")
  @Mapping(target = "name", source = "name")
  @Mapping(target = "farmId", source = "farmId")
  @Mapping(target = "cropType", source = "cropType")
  @Mapping(target = "status", source = "status")
  @Mapping(target = "areaHectares", source = "areaHectares")
  @Mapping(target = "perimeterM", source = "perimeterM")
  @Mapping(target = "soilType", source = "soilType")
  @Mapping(target = "boundary", source = "boundary")
  @Mapping(target = "createdAt", source = "createdAt")
  ParcelDTO map(Parcel parcel);

  @BeanMapping(ignoreByDefault = true)
  @Mapping(target = "id", source = "id")
  @Mapping(target = "name", source = "name")
  @Mapping(target = "farmId", source = "farmId")
  @Mapping(target = "cropType", source = "cropType")
  @Mapping(target = "status", source = "status")
  @Mapping(target = "areaHectares", source = "areaHectares")
  @Mapping(target = "perimeterM", source = "perimeterM")
  @Mapping(target = "soilType", source = "soilType")
  @Mapping(target = "createdAt", source = "createdAt")
  ParcelPropertiesDTO mapProperties(Parcel parcel);

  default @Nullable UUID map(@Nullable ParcelId value) {
    return Optional.ofNullable(value).map(ParcelId::toUUID).orElse(null);
  }

  default @Nullable UUID map(@Nullable FarmId value) {
    return Optional.ofNullable(value).map(FarmId::toUUID).orElse(null);
  }

  default @Nullable FarmId map(@Nullable UUID value) {
    return Optional.ofNullable(value).map(FarmId::new).orElse(null);
  }

  default @Nullable String map(@Nullable ParcelName value) {
    return Optional.ofNullable(value).map(ParcelName::getValue).orElse(null);
  }

  default @Nullable BigDecimal map(@Nullable Double value) {
    return Optional.ofNullable(value).map(BigDecimal::valueOf).orElse(null);
  }

  default @Nullable Double map(@Nullable BigDecimal value) {
    return Optional.ofNullable(value).map(BigDecimal::doubleValue).orElse(null);
  }

  default @Nullable LocalDateTime map(@Nullable Instant value) {
    return Optional.ofNullable(value)
        .map(instant -> LocalDateTime.ofInstant(instant, ZoneOffset.UTC))
        .orElse(null);
  }

  default @Nullable Polygon map(@Nullable GeoJsonPolygonDTO value) {
    if (value == null) {
      return null;
    }
    if (value.getType() != GeoJsonPolygonDTO.TypeEnum.POLYGON) {
      throw new InvalidParcelGeometryException("parcel boundary type must be Polygon");
    }
    List<List<List<Double>>> rings = value.getCoordinates();
    if (rings == null || rings.isEmpty()) {
      throw new InvalidParcelGeometryException("parcel boundary must contain at least one ring");
    }

    Polygon polygon;
    try {
      LinearRing shell = GEOMETRY_FACTORY.createLinearRing(toLinearRing(rings.get(0)));
      LinearRing[] holes = new LinearRing[rings.size() - 1];
      for (int index = 1; index < rings.size(); index++) {
        holes[index - 1] = GEOMETRY_FACTORY.createLinearRing(toLinearRing(rings.get(index)));
      }
      polygon = GEOMETRY_FACTORY.createPolygon(shell, holes);
    } catch (IllegalArgumentException exception) {
      throw new InvalidParcelGeometryException(
          "parcel boundary polygon is invalid: " + exception.getMessage(), exception);
    }
    if (polygon.isEmpty()) {
      throw new InvalidParcelGeometryException("parcel boundary polygon is empty");
    }
    IsValidOp validity = new IsValidOp(polygon);
    if (!validity.isValid()) {
      TopologyValidationError error = validity.getValidationError();
      String reason = error == null ? "invalid topology" : error.getMessage();
      throw new InvalidParcelGeometryException("parcel boundary polygon is invalid: " + reason);
    }
    if (polygon.getArea() <= 0.0) {
      throw new InvalidParcelGeometryException("parcel boundary polygon must have a positive area");
    }
    return polygon;
  }

  default @Nullable GeoJsonPolygonDTO map(@Nullable Polygon value) {
    if (value == null || value.isEmpty()) {
      return null;
    }

    List<List<List<Double>>> rings = new ArrayList<>();
    rings.add(toRing(value.getExteriorRing()));
    for (int index = 0; index < value.getNumInteriorRing(); index++) {
      rings.add(toRing(value.getInteriorRingN(index)));
    }

    return new GeoJsonPolygonDTO().type(GeoJsonPolygonDTO.TypeEnum.POLYGON).coordinates(rings);
  }

  default Coordinate[] toLinearRing(List<List<Double>> ring) {
    if (ring == null || ring.size() < 4) {
      throw new InvalidParcelGeometryException(
          "parcel boundary linear ring must contain at least 4 positions");
    }

    List<Coordinate> points = new ArrayList<>(ring.size());
    for (List<Double> position : ring) {
      if (position == null
          || position.size() < 2
          || position.get(0) == null
          || position.get(1) == null) {
        throw new InvalidParcelGeometryException(
            "parcel boundary positions must contain longitude and latitude");
      }
      double longitude = position.get(0);
      double latitude = position.get(1);
      if (!Double.isFinite(longitude)
          || !Double.isFinite(latitude)
          || longitude < -180.0
          || longitude > 180.0
          || latitude < -90.0
          || latitude > 90.0) {
        throw new InvalidParcelGeometryException(
            "parcel boundary positions must be valid WGS84 longitude/latitude values");
      }
      points.add(new Coordinate(longitude, latitude));
    }

    Coordinate first = points.get(0);
    Coordinate last = points.get(points.size() - 1);
    if (Double.compare(first.getX(), last.getX()) != 0
        || Double.compare(first.getY(), last.getY()) != 0) {
      throw new InvalidParcelGeometryException("parcel boundary linear ring is not closed");
    }
    return points.toArray(new Coordinate[0]);
  }

  default List<List<Double>> toRing(LineString ring) {
    return Arrays.stream(ring.getCoordinates())
        .map(coordinate -> List.of(coordinate.x, coordinate.y))
        .toList();
  }
}
