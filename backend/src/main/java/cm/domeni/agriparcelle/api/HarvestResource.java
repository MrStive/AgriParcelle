package cm.domeni.agriparcelle.api;

import cm.domeni.agriparcelle.service.HarvestYieldService;
import cm.domeni.generated.agriparcelle.api.HarvestApi;
import cm.domeni.generated.agriparcelle.dto.CreateHarvestDTO;
import cm.domeni.generated.agriparcelle.dto.CycleYieldDTO;
import cm.domeni.generated.agriparcelle.dto.HarvestDTO;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class HarvestResource implements HarvestApi {

  private final HarvestYieldService harvestYieldService;

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','AGRONOME','ADMIN')")
  public ResponseEntity<HarvestDTO> createHarvest(UUID cycleId, CreateHarvestDTO createHarvestDTO) {
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(harvestYieldService.createHarvest(cycleId, createHarvestDTO));
  }

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','AGRONOME','SUPERVISEUR','ADMIN')")
  public ResponseEntity<CycleYieldDTO> fetchCycleYield(UUID cycleId) {
    return ResponseEntity.ok(harvestYieldService.getCycleYield(cycleId));
  }
}
