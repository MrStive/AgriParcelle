package cm.domeni.agriparcelle.domain.harvest;

import cm.domeni.agriparcelle.domain.core.SoftDeleteJpaEntity;
import cm.domeni.agriparcelle.domain.crop.CropCycleId;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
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
import org.jspecify.annotations.Nullable;

@FieldNameConstants
@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "t_harvest")
@SQLRestriction("c_deleted = false")
public class Harvest extends SoftDeleteJpaEntity<HarvestId> {

  @EmbeddedId
  @AttributeOverride(name = "value", column = @Column(name = "c_id", length = 36))
  private HarvestId id = new HarvestId();

  @Embedded
  @AttributeOverride(name = "value", column = @Column(name = "c_crop_cycle_id", length = 36))
  private CropCycleId cropCycleId;

  @Column(name = "c_harvest_date", nullable = false)
  private LocalDate harvestDate;

  @Column(name = "c_quantity_kg", nullable = false, precision = 12, scale = 3)
  private BigDecimal quantityKg;

  @Column(name = "c_sorting_loss_kg", nullable = false, precision = 12, scale = 3)
  private BigDecimal sortingLossKg = BigDecimal.ZERO;

  @Column(name = "c_net_weight_kg", nullable = false, precision = 12, scale = 3)
  private BigDecimal netWeightKg;

  @Column(name = "c_quality_grade", length = 16)
  private @Nullable String qualityGrade;

  @Column(name = "c_notes", length = 500)
  private @Nullable String notes;

  @Column(name = "c_created_at", nullable = false)
  private Instant createdAt;

  @Builder
  public Harvest(
      @Nullable HarvestId id,
      CropCycleId cropCycleId,
      LocalDate harvestDate,
      BigDecimal quantityKg,
      @Nullable BigDecimal sortingLossKg,
      @Nullable BigDecimal netWeightKg,
      @Nullable String qualityGrade,
      @Nullable String notes,
      Instant createdAt) {
    this.id = id != null ? id : new HarvestId();
    this.cropCycleId = cropCycleId;
    this.harvestDate = harvestDate;
    this.quantityKg = quantityKg;
    this.sortingLossKg = sortingLossKg != null ? sortingLossKg : BigDecimal.ZERO;
    this.netWeightKg =
        netWeightKg != null
            ? netWeightKg
            : (quantityKg != null ? quantityKg.subtract(this.sortingLossKg) : BigDecimal.ZERO);
    this.qualityGrade = qualityGrade;
    this.notes = notes;
    this.createdAt = createdAt;
  }

  public BigDecimal getGrossWeightKg() {
    return quantityKg;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof Harvest harvest)) {
      return false;
    }
    return Objects.equals(id, harvest.id);
  }

  @Override
  public int hashCode() {
    return Objects.hashCode(id);
  }
}
