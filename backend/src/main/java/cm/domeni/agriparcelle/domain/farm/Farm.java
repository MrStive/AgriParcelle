package cm.domeni.agriparcelle.domain.farm;

import cm.domeni.agriparcelle.domain.core.SoftDeleteJpaEntity;
import cm.domeni.agriparcelle.domain.user.UserId;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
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
@Table(name = "t_farm")
@SQLRestriction("c_deleted = false")
public class Farm extends SoftDeleteJpaEntity<FarmId> {

  @EmbeddedId
  @AttributeOverride(name = "value", column = @Column(name = "c_id", length = 36))
  private FarmId id = new FarmId();

  @Embedded
  @AttributeOverride(name = "value", column = @Column(name = "c_owner_id", length = 36))
  private UserId ownerId;

  @Embedded
  @AttributeOverride(name = "value", column = @Column(name = "c_name", length = 120))
  private FarmName name;

  @Column(name = "c_description", length = 500)
  private String description;

  @Column(name = "c_region", length = 120)
  private String region;

  @Column(name = "c_city", length = 120)
  private String city;

  @Column(name = "c_area_ha", precision = 12, scale = 4)
  private BigDecimal areaHectares;

  @Column(name = "c_created_at", nullable = false)
  private Instant createdAt;

  @Builder
  public Farm(
      FarmId id,
      UserId ownerId,
      FarmName name,
      String description,
      String region,
      String city,
      BigDecimal areaHectares,
      Instant createdAt) {
    this.id = id != null ? id : new FarmId();
    this.ownerId = ownerId;
    this.name = name;
    this.description = description;
    this.region = region;
    this.city = city;
    this.areaHectares = areaHectares;
    this.createdAt = createdAt;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof Farm farm)) {
      return false;
    }
    return Objects.equals(id, farm.id);
  }

  @Override
  public int hashCode() {
    return Objects.hashCode(id);
  }
}
