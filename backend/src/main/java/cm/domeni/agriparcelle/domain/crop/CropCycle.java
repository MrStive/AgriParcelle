package cm.domeni.agriparcelle.domain.crop;

import cm.domeni.agriparcelle.domain.core.SoftDeleteJpaEntity;
import cm.domeni.agriparcelle.domain.parcel.ParcelId;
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
import java.time.LocalDate;
import java.util.Objects;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.FieldNameConstants;
import org.hibernate.annotations.SQLRestriction;

@FieldNameConstants
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "t_crop_cycle")
@SQLRestriction("c_deleted = false")
public class CropCycle extends SoftDeleteJpaEntity<CropCycleId> {

  @EmbeddedId
  @AttributeOverride(name = "value", column = @Column(name = "c_id", length = 36))
  private CropCycleId id = new CropCycleId();

  @Embedded
  @AttributeOverride(name = "value", column = @Column(name = "c_parcel_id", length = 36))
  private ParcelId parcelId;

  @Embedded
  @AttributeOverride(name = "value", column = @Column(name = "c_crop_id", length = 36))
  private CropId cropId;

  @Column(name = "c_label", length = 120)
  private String label;

  @Column(name = "c_variety", length = 120)
  private String variety;

  @Column(name = "c_season", length = 32)
  private String season;

  @Column(name = "c_start_date", nullable = false)
  private LocalDate startDate;

  @Column(name = "c_end_date")
  private LocalDate endDate;

  @Enumerated(EnumType.STRING)
  @Column(name = "c_status", nullable = false, length = 32)
  private CropCycleStatus status;

  @Column(name = "c_sown_area_ha", precision = 12, scale = 4)
  private BigDecimal sownAreaHa;

  @Column(name = "c_yield_target_kg_ha", precision = 12, scale = 2)
  private BigDecimal yieldTargetKgPerHa;

  @Column(name = "c_expected_yield_kg", precision = 12, scale = 3)
  private BigDecimal expectedYieldKg;

  @Column(name = "c_created_at", nullable = false)
  private Instant createdAt;

  @Builder
  public CropCycle(
      CropCycleId id,
      ParcelId parcelId,
      CropId cropId,
      String label,
      String variety,
      String season,
      LocalDate startDate,
      LocalDate endDate,
      CropCycleStatus status,
      BigDecimal sownAreaHa,
      BigDecimal yieldTargetKgPerHa,
      BigDecimal expectedYieldKg,
      Instant createdAt) {
    this.id = id != null ? id : new CropCycleId();
    this.parcelId = parcelId;
    this.cropId = cropId;
    this.label = label;
    this.variety = variety;
    this.season = season;
    this.startDate = startDate;
    this.endDate = endDate;
    this.status = status;
    this.sownAreaHa = sownAreaHa;
    this.yieldTargetKgPerHa = yieldTargetKgPerHa;
    this.expectedYieldKg = expectedYieldKg;
    this.createdAt = createdAt;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof CropCycle cropCycle)) {
      return false;
    }
    return Objects.equals(id, cropCycle.id);
  }

  @Override
  public int hashCode() {
    return Objects.hashCode(id);
  }
}
