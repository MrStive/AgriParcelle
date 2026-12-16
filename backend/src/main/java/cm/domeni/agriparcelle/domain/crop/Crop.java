package cm.domeni.agriparcelle.domain.crop;

import cm.domeni.agriparcelle.domain.core.SoftDeleteJpaEntity;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.math.BigDecimal;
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
@Table(name = "t_crop")
@SQLRestriction("c_deleted = false")
public class Crop extends SoftDeleteJpaEntity<CropId> {

  @EmbeddedId
  @AttributeOverride(name = "value", column = @Column(name = "c_id", length = 36))
  private CropId id = new CropId();

  @Column(name = "c_code", length = 32)
  private String code;

  @Column(name = "c_name", nullable = false, length = 120)
  private String name;

  @Column(name = "c_variety", length = 120)
  private String variety;

  @Column(name = "c_family", length = 120)
  private String family;

  @Column(name = "c_cycle_days")
  private Integer cycleDays;

  @Column(name = "c_theoretical_yield_kg_ha", precision = 12, scale = 2)
  private BigDecimal theoreticalYieldKgPerHa;

  @Column(name = "c_description", length = 500)
  private String description;

  @Builder
  public Crop(
      CropId id,
      String code,
      String name,
      String variety,
      String family,
      Integer cycleDays,
      BigDecimal theoreticalYieldKgPerHa,
      String description) {
    this.id = id != null ? id : new CropId();
    this.code = code;
    this.name = name;
    this.variety = variety;
    this.family = family;
    this.cycleDays = cycleDays;
    this.theoreticalYieldKgPerHa = theoreticalYieldKgPerHa;
    this.description = description;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof Crop crop)) {
      return false;
    }
    return Objects.equals(id, crop.id);
  }

  @Override
  public int hashCode() {
    return Objects.hashCode(id);
  }
}
