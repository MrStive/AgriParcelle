package cm.domeni.agriparcelle.api;

import cm.domeni.agriparcelle.service.CropCycleService;
import cm.domeni.generated.agriparcelle.api.CropCycleApi;
import cm.domeni.generated.agriparcelle.dto.CreateCropCycleDTO;
import cm.domeni.generated.agriparcelle.dto.CropCycleDTO;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class CropCycleResource implements CropCycleApi {

  private final CropCycleService cropCycleService;

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','AGRONOME','ADMIN')")
  public ResponseEntity<CropCycleDTO> createCropCycle(
      UUID parcelId, CreateCropCycleDTO createCropCycleDTO) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(cropCycleService.createCropCycle(parcelId, createCropCycleDTO));
  }

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','AGRONOME','SUPERVISEUR','ADMIN')")
  public ResponseEntity<List<CropCycleDTO>> fetchCropCyclesByParcel(UUID parcelId) {
    return ResponseEntity.ok(cropCycleService.fetchCropCyclesByParcel(parcelId));
  }

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','AGRONOME','SUPERVISEUR','ADMIN')")
  public ResponseEntity<CropCycleDTO> fetchCropCycleById(UUID cycleId) {
    return ResponseEntity.ok(cropCycleService.getCropCycleById(cycleId));
  }
}
