package cm.domeni.agriparcelle.api;

import cm.domeni.agriparcelle.service.CropService;
import cm.domeni.generated.agriparcelle.api.CropApi;
import cm.domeni.generated.agriparcelle.dto.CropDTO;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class CropResource implements CropApi {

  private final CropService cropService;

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','AGRONOME','SUPERVISEUR','ADMIN')")
  public ResponseEntity<List<CropDTO>> fetchAllCrops() {
    return ResponseEntity.ok(cropService.fetchAllCrops());
  }

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','AGRONOME','SUPERVISEUR','ADMIN')")
  public ResponseEntity<CropDTO> fetchCropById(UUID cropId) {
    return ResponseEntity.ok(cropService.getCropById(cropId));
  }
}
