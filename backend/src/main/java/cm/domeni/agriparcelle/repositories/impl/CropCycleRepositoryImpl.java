package cm.domeni.agriparcelle.repositories.impl;

import cm.domeni.agriparcelle.domain.crop.CropCycle;
import cm.domeni.agriparcelle.domain.crop.CropCycleId;
import cm.domeni.agriparcelle.domain.crop.CropCycleRepository;
import cm.domeni.agriparcelle.domain.parcel.ParcelId;
import cm.domeni.agriparcelle.repositories.CropCycleSpringRepository;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class CropCycleRepositoryImpl implements CropCycleRepository {
  private final CropCycleSpringRepository cropCycleSpringRepository;

  @Override
  public CropCycle save(CropCycle value) {
    return cropCycleSpringRepository.save(value);
  }

  @Override
  public List<CropCycle> findByParcelId(ParcelId parcelId) {
    return cropCycleSpringRepository.findByParcelId(parcelId);
  }

  @Override
  public List<CropCycle> findByParcelIds(Collection<ParcelId> parcelIds) {
    if (parcelIds.isEmpty()) {
      return List.of();
    }
    return cropCycleSpringRepository.findByParcelIds(parcelIds);
  }

  @Override
  public List<CropCycle> findByIds(Collection<CropCycleId> ids) {
    if (ids.isEmpty()) {
      return List.of();
    }
    return cropCycleSpringRepository.findAllById(ids);
  }

  @Override
  public Optional<CropCycle> loadCropCycle(CropCycleId cropCycleId) {
    return cropCycleSpringRepository.findById(cropCycleId);
  }
}
