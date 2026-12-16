package cm.domeni.agriparcelle.api;

import cm.domeni.agriparcelle.service.ParcelService;
import cm.domeni.generated.agriparcelle.api.ParcelApi;
import cm.domeni.generated.agriparcelle.dto.CreateParcelDTO;
import cm.domeni.generated.agriparcelle.dto.CreationResponseDTO;
import cm.domeni.generated.agriparcelle.dto.GeoJsonFeatureCollectionDTO;
import cm.domeni.generated.agriparcelle.dto.ParcelDTO;
import cm.domeni.generated.agriparcelle.dto.UpdateParcelDTO;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class ParcelResource implements ParcelApi {
  private final ParcelService parcelService;

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','AGRONOME','ADMIN')")
  public ResponseEntity<CreationResponseDTO> createParcel(CreateParcelDTO createParcelDTO) {
    UUID createdParcelId = parcelService.createParcel(createParcelDTO);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(new CreationResponseDTO().newId(createdParcelId));
  }

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','AGRONOME','ADMIN')")
  public ResponseEntity<CreationResponseDTO> createParcelInFarm(
      UUID farmId, CreateParcelDTO createParcelDTO) {
    UUID createdParcelId = parcelService.createParcelInFarm(farmId, createParcelDTO);
    return ResponseEntity.status(HttpStatus.CREATED)
        .body(new CreationResponseDTO().newId(createdParcelId));
  }

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','AGRONOME','SUPERVISEUR','ADMIN')")
  public ResponseEntity<List<ParcelDTO>> fetchAllParcels() {
    return ResponseEntity.ok(parcelService.fetchAllParcels());
  }

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','AGRONOME','SUPERVISEUR','ADMIN')")
  public ResponseEntity<GeoJsonFeatureCollectionDTO> fetchParcelsByFarm(UUID farmId) {
    return ResponseEntity.ok(parcelService.fetchParcelsByFarm(farmId));
  }

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','AGRONOME','SUPERVISEUR','ADMIN')")
  public ResponseEntity<ParcelDTO> fetchParcelById(UUID parcelId) {
    return ResponseEntity.ok(parcelService.getByParcelId(parcelId));
  }

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','AGRONOME','ADMIN')")
  public ResponseEntity<ParcelDTO> patchParcel(UUID parcelId, UpdateParcelDTO updateParcelDTO) {
    return ResponseEntity.ok(parcelService.patchParcel(parcelId, updateParcelDTO));
  }

  @Override
  @PreAuthorize("hasAnyRole('EXPLOITANT','AGRONOME','ADMIN')")
  public ResponseEntity<Void> deleteParcel(UUID parcelId) {
    parcelService.deleteParcel(parcelId);
    return ResponseEntity.noContent().build();
  }
}
