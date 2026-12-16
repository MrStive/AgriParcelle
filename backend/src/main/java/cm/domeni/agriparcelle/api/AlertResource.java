package cm.domeni.agriparcelle.api;

import cm.domeni.agriparcelle.service.FarmAlertService;
import cm.domeni.generated.agriparcelle.api.AlertApi;
import cm.domeni.generated.agriparcelle.dto.StageAlertDTO;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AlertResource implements AlertApi {

  private final FarmAlertService farmAlertService;

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','AGRONOME','SUPERVISEUR','ADMIN')")
  public ResponseEntity<List<StageAlertDTO>> fetchFarmAlerts(
      UUID farmId, @Nullable Integer horizonDays) {
    return ResponseEntity.ok(farmAlertService.fetchFarmAlerts(farmId, horizonDays));
  }
}
