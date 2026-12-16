package cm.domeni.agriparcelle.domain.parcel;

import cm.domeni.agriparcelle.domain.core.SoftDeleteJpaEntity;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Objects;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.FieldNameConstants;
import org.hibernate.annotations.SQLRestriction;
import org.locationtech.jts.geom.Polygon;

@FieldNameConstants
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "t_parcel")
@SQLRestriction("c_deleted = false")
public class Parcel extends SoftDeleteJpaEntity<ParcelId> {

  @EmbeddedId
  @AttributeOverride(name = "value", column = @Column(name = "c_id", length = 36))
  private ParcelId id = new ParcelId();

  @Embedded
  @AttributeOverride(name = "value", column = @Column(name = "c_name", length = 120))
  private ParcelName name;

  @Embedded
  @AttributeOverride(name = "value", column = @Column(name = "c_farm_id", length = 36))
  private FarmId farmId;

  @Enumerated(EnumType.STRING)
  @Column(name = "c_crop_type", nullable = false, length = 32)
  private CropType cropType;

  @Enumerated(EnumType.STRING)
  @Column(name = "c_status", nullable = false, length = 32)
  private ParcelStatus status;

  @Column(name = "c_area_hectares", nullable = false, precision = 12, scale = 4)
  private BigDecimal areaHectares;

  @Column(name = "c_perimeter_m", precision = 14, scale = 2)
  private BigDecimal perimeterM;

  @Enumerated(EnumType.STRING)
  @Column(name = "c_soil_type", length = 32)
  private SoilType soilType;

  @Column(name = "c_boundary", nullable = false, columnDefinition = "geometry(Polygon,4326)")
  private Polygon boundary;

  @Column(name = "c_created_at", nullable = false)
  private Instant createdAt;

  @Builder
  public Parcel(
      ParcelId id,
      ParcelName name,
      FarmId farmId,
      CropType cropType,
      ParcelStatus status,
      BigDecimal areaHectares,
      BigDecimal perimeterM,
      SoilType soilType,
      Polygon boundary,
      Instant createdAt) {
    this.id = id != null ? id : new ParcelId();
    this.name = name;
    this.farmId = farmId;
    this.cropType = cropType;
    this.status = status;
    this.areaHectares = areaHectares;
    this.perimeterM = perimeterM;
    this.soilType = soilType;
    this.boundary = boundary;
    this.createdAt = createdAt;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof Parcel parcel)) {
      return false;
    }
    return Objects.equals(id, parcel.id);
  }

  @Override
  public int hashCode() {
    return Objects.hashCode(id);
  }
}
