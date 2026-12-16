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
import java.time.Instant;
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
@Table(name = "t_stage_input")
@SQLRestriction("c_deleted = false")
public class StageInput extends SoftDeleteJpaEntity<StageInputId> {

  @EmbeddedId
  @AttributeOverride(name = "value", column = @Column(name = "c_id", length = 36))
  private StageInputId id = new StageInputId();

  @Embedded
  @AttributeOverride(name = "value", column = @Column(name = "c_cultural_stage_id", length = 36))
  private CulturalStageId culturalStageId;

  @Enumerated(EnumType.STRING)
  @Column(name = "c_type", nullable = false, length = 32)
  private StageInputType type;

  @Column(name = "c_product_name", length = 120)
  private String productName;

  @Column(name = "c_quantity", precision = 12, scale = 3)
  private BigDecimal quantity;

  @Column(name = "c_unit", length = 16)
  private String unit;

  @Column(name = "c_applied_at")
  private Instant appliedAt;

  @Column(name = "c_cost", precision = 12, scale = 2)
  private BigDecimal cost;

  @Builder
  public StageInput(
      StageInputId id,
      CulturalStageId culturalStageId,
      StageInputType type,
      String productName,
      BigDecimal quantity,
      String unit,
      Instant appliedAt,
      BigDecimal cost) {
    this.id = id != null ? id : new StageInputId();
    this.culturalStageId = culturalStageId;
    this.type = type;
    this.productName = productName;
    this.quantity = quantity;
    this.unit = unit;
    this.appliedAt = appliedAt;
    this.cost = cost;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof StageInput stageInput)) {
      return false;
    }
    return Objects.equals(id, stageInput.id);
  }

  @Override
  public int hashCode() {
    return Objects.hashCode(id);
  }
}
