package cm.domeni.agriparcelle.api;

import cm.domeni.agriparcelle.service.FarmService;
import cm.domeni.generated.agriparcelle.api.FarmApi;
import cm.domeni.generated.agriparcelle.dto.CreateFarmDTO;
import cm.domeni.generated.agriparcelle.dto.CreationResponseDTO;
import cm.domeni.generated.agriparcelle.dto.FarmDTO;
import cm.domeni.generated.agriparcelle.dto.UpdateFarmDTO;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class FarmResource implements FarmApi {
  private final FarmService farmService;

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','AGRONOME','SUPERVISEUR','ADMIN')")
  public ResponseEntity<List<FarmDTO>> fetchAllFarms() {
    return ResponseEntity.ok(farmService.fetchAllFarms());
  }

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','ADMIN')")
  public ResponseEntity<CreationResponseDTO> createFarm(CreateFarmDTO createFarmDTO) {
    UUID createdFarmId = farmService.createFarm(createFarmDTO);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(new CreationResponseDTO().newId(createdFarmId));
  }

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','AGRONOME','SUPERVISEUR','ADMIN')")
  public ResponseEntity<FarmDTO> fetchFarmById(UUID farmId) {
    return ResponseEntity.ok(farmService.getFarm(farmId));
  }

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','ADMIN')")
  public ResponseEntity<FarmDTO> updateFarm(UUID farmId, UpdateFarmDTO updateFarmDTO) {
    return ResponseEntity.ok(farmService.updateFarm(farmId, updateFarmDTO));
  }

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','ADMIN')")
  public ResponseEntity<Void> deleteFarm(UUID farmId) {
    farmService.deleteFarm(farmId);
    return ResponseEntity.noContent().build();
  }
}
