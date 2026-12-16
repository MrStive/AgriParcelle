package cm.domeni.agriparcelle.domain.crop;

import cm.domeni.agriparcelle.domain.core.SoftDeleteJpaEntity;
import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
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
@Table(name = "t_stage_photo")
@SQLRestriction("c_deleted = false")
public class StagePhoto extends SoftDeleteJpaEntity<StagePhotoId> {

  @EmbeddedId
  @AttributeOverride(name = "value", column = @Column(name = "c_id", length = 36))
  private StagePhotoId id = new StagePhotoId();

  @Embedded
  @AttributeOverride(name = "value", column = @Column(name = "c_cultural_stage_id", length = 36))
  private CulturalStageId culturalStageId;

  @Column(name = "c_storage_key", nullable = false, length = 255)
  private String storageKey;

  @Column(name = "c_content_type", length = 100)
  private String contentType;

  @Column(name = "c_size_bytes")
  private Long sizeBytes;

  @Column(name = "c_original_filename", length = 255)
  private String originalFilename;

  @Column(name = "c_latitude")
  private Double latitude;

  @Column(name = "c_longitude")
  private Double longitude;

  @Column(name = "c_taken_at")
  private Instant takenAt;

  @Column(name = "c_uploaded_at")
  private Instant uploadedAt;

  @Column(name = "c_caption", length = 255)
  private String caption;

  @Builder
  public StagePhoto(
      StagePhotoId id,
      CulturalStageId culturalStageId,
      String storageKey,
      String contentType,
      Long sizeBytes,
      String originalFilename,
      Double latitude,
      Double longitude,
      Instant takenAt,
      Instant uploadedAt,
      String caption) {
    this.id = id != null ? id : new StagePhotoId();
    this.culturalStageId = culturalStageId;
    this.storageKey = storageKey;
    this.contentType = contentType;
    this.sizeBytes = sizeBytes;
    this.originalFilename = originalFilename;
    this.latitude = latitude;
    this.longitude = longitude;
    this.takenAt = takenAt;
    this.uploadedAt = uploadedAt;
    this.caption = caption;
  }

  @Override
  public boolean equals(Object o) {
    if (this == o) {
      return true;
    }
    if (!(o instanceof StagePhoto stagePhoto)) {
      return false;
    }
    return Objects.equals(id, stagePhoto.id);
  }

  @Override
  public int hashCode() {
    return Objects.hashCode(id);
  }
}
