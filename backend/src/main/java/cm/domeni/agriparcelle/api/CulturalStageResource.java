package cm.domeni.agriparcelle.api;

import cm.domeni.agriparcelle.service.CulturalStageService;
import cm.domeni.agriparcelle.service.StagePhotoService;
import cm.domeni.generated.agriparcelle.api.CulturalStageApi;
import cm.domeni.generated.agriparcelle.dto.CreateCulturalStageDTO;
import cm.domeni.generated.agriparcelle.dto.CulturalStageDTO;
import cm.domeni.generated.agriparcelle.dto.StagePhotoDTO;
import cm.domeni.generated.agriparcelle.dto.UpdateCulturalStageDTO;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequiredArgsConstructor
public class CulturalStageResource implements CulturalStageApi {

  private final CulturalStageService culturalStageService;
  private final StagePhotoService stagePhotoService;

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','AGRONOME','ADMIN')")
  public ResponseEntity<CulturalStageDTO> createCulturalStage(
      UUID cycleId, CreateCulturalStageDTO createCulturalStageDTO) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(culturalStageService.createStage(cycleId, createCulturalStageDTO));
  }

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','AGRONOME','SUPERVISEUR','ADMIN')")
  public ResponseEntity<CulturalStageDTO> fetchCulturalStageById(UUID stageId) {
    return ResponseEntity.ok(culturalStageService.getStageById(stageId));
  }

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','AGRONOME','ADMIN')")
  public ResponseEntity<CulturalStageDTO> patchCulturalStage(
      UUID stageId, UpdateCulturalStageDTO updateCulturalStageDTO) {
    return ResponseEntity.ok(culturalStageService.patchStage(stageId, updateCulturalStageDTO));
  }

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','AGRONOME','ADMIN')")
  public ResponseEntity<StagePhotoDTO> uploadStagePhoto(
      UUID stageId,
      MultipartFile file,
      @Nullable Double latitude,
      @Nullable Double longitude,
      @Nullable String takenAt,
      @Nullable String caption) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(stagePhotoService.uploadPhoto(stageId, file, latitude, longitude, takenAt, caption));
  }
}
