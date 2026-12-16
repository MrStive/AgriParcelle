package cm.domeni.agriparcelle.domain.crop;

import cm.domeni.agriparcelle.domain.core.SoftDeleteJpaEntity;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.math.BigDecimal;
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
@Table(name = "t_cultural_stage")
@SQLRestriction("c_deleted = false")
public class CulturalStage extends SoftDeleteJpaEntity<CulturalStageId> {

  @EmbeddedId
  @AttributeOverride(name = "value", column = @Column(name = "c_id", length = 36))
  private CulturalStageId id = new CulturalStageId();

  @Embedded
  @AttributeOverride(name = "value", column = @Column(name = "c_crop_cycle_id", length = 36))
  private CropCycleId cropCycleId;

  @Column(name = "c_code", length = 8)
  private @Nullable String code;

  @Column(name = "c_name", nullable = false, length = 120)
  private String name;

  @Column(name = "c_stage_order", nullable = false)
  private int stageOrder;

  @Column(name = "c_start_date")
  private @Nullable LocalDate startDate;

  @Column(name = "c_end_date")
  private @Nullable LocalDate endDate;

  @Column(name = "c_performed_date")
  private @Nullable LocalDate performedDate;

  @Enumerated(EnumType.STRING)
  @Column(name = "c_status", nullable = false, length = 32)
  private CulturalStageStatus status;

  @Column(name = "c_notes", length = 500)
  private @Nullable String notes;

  @Column(name = "c_labor_person_days", precision = 8, scale = 2)
  private @Nullable BigDecimal laborPersonDays;

  @Column(name = "c_cost", precision = 12, scale = 2)
  private @Nullable BigDecimal cost;

  @Builder
  public CulturalStage(
      @Nullable CulturalStageId id,
      CropCycleId cropCycleId,
      @Nullable String code,
      String name,
      int stageOrder,
      @Nullable LocalDate startDate,
      @Nullable LocalDate endDate,
      @Nullable LocalDate performedDate,
      CulturalStageStatus status,
      @Nullable String notes,
      @Nullable BigDecimal laborPersonDays,
      @Nullable BigDecimal cost) {
    this.id = id != null ? id : new CulturalStageId();
    this.cropCycleId = cropCycleId;
    this.code = code;
    this.name = name;
    this.stageOrder = stageOrder;
    this.startDate = startDate;
    this.endDate = endDate;
    this.performedDate = performedDate;
    this.status = status;
    this.notes = notes;
    this.laborPersonDays = laborPersonDays;
    this.cost = cost;
  }

  public void setCode(@Nullable String code) {
    this.code = code;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof CulturalStage culturalStage)) {
      return false;
    }
    return Objects.equals(id, culturalStage.id);
  }

  @Override
  public int hashCode() {
    return Objects.hashCode(id);
  }
}
