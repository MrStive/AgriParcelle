package cm.domeni.agriparcelle.service;

import cm.domeni.agriparcelle.domain.exception.InvalidFarmPayloadException;
import cm.domeni.agriparcelle.domain.farm.Farm;
import cm.domeni.agriparcelle.domain.farm.FarmData;
import cm.domeni.agriparcelle.domain.farm.FarmFactory;
import cm.domeni.agriparcelle.domain.farm.FarmFetcher;
import cm.domeni.agriparcelle.domain.farm.FarmUpdater;
import cm.domeni.agriparcelle.domain.user.UserId;
import cm.domeni.agriparcelle.security.CurrentUser;
import cm.domeni.agriparcelle.security.TenantContext;
import cm.domeni.agriparcelle.service.mapper.FarmMapper;
import cm.domeni.generated.agriparcelle.dto.CreateFarmDTO;
import cm.domeni.generated.agriparcelle.dto.FarmDTO;
import cm.domeni.generated.agriparcelle.dto.UpdateFarmDTO;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class FarmService {
  private final FarmFactory farmFactory;
  private final FarmFetcher farmFetcher;
  private final FarmUpdater farmUpdater;
  private final FarmMapper farmMapper;
  private final TenantContext tenantContext;

  @Transactional(readOnly = true)
  public List<FarmDTO> fetchAllFarms() {
    CurrentUser user = tenantContext.currentUser();
    List<Farm> farms =
        switch (user.role()) {
          case ADMIN -> farmFetcher.loadAllFarms();
          case EXPLOITANT -> farmFetcher.loadFarmsByOwner(new UserId(user.userId()));
          case AGRONOME, SUPERVISEUR ->
              user.farmId() == null ? List.of() : List.of(farmFetcher.getById(user.farmId()));
        };
    return farms.stream().map(farmMapper::map).toList();
  }

  @Transactional(readOnly = true)
  public FarmDTO getFarm(UUID farmId) {
    Farm farm = farmFetcher.getById(farmId);
    tenantContext.assertCanRead(farm);
    return farmMapper.map(farm);
  }

  @Transactional
  public UUID createFarm(CreateFarmDTO request) {
    CurrentUser user = tenantContext.currentUser();
    FarmData data = validate(farmMapper.map(request));
    Farm farm = farmFactory.create(data, new UserId(user.userId()));
    return farm.getId().toUUID();
  }

  @Transactional
  public FarmDTO updateFarm(UUID farmId, UpdateFarmDTO request) {
    Farm farm = farmFetcher.getById(farmId);
    tenantContext.assertCanWrite(farm);
    FarmData data = farmMapper.map(request);
    if (data == null) {
      throw new InvalidFarmPayloadException("update farm payload is required");
    }
    if (data.name() != null && data.name().isBlank()) {
      throw new InvalidFarmPayloadException("farm name must not be blank");
    }
    return farmMapper.map(farmUpdater.update(farm, data));
  }

  @Transactional
  public void deleteFarm(UUID farmId) {
    Farm farm = farmFetcher.getById(farmId);
    tenantContext.assertCanWrite(farm);
    farmUpdater.delete(farm);
  }

  private FarmData validate(@Nullable FarmData data) {
    if (data == null || data.name() == null || data.name().isBlank()) {
      throw new InvalidFarmPayloadException("farm name is required");
    }
    if (data.areaHectares() != null && data.areaHectares().compareTo(BigDecimal.ZERO) < 0) {
      throw new InvalidFarmPayloadException("farm area must not be negative");
    }
    return data;
  }
}
