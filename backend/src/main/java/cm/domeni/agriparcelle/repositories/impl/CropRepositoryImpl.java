package cm.domeni.agriparcelle.repositories.impl;

import cm.domeni.agriparcelle.domain.crop.Crop;
import cm.domeni.agriparcelle.domain.crop.CropId;
import cm.domeni.agriparcelle.domain.crop.CropRepository;
import cm.domeni.agriparcelle.repositories.CropSpringRepository;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class CropRepositoryImpl implements CropRepository {
  private final CropSpringRepository cropSpringRepository;

  @Override
  public Crop save(Crop value) {
    return cropSpringRepository.save(value);
  }

  @Override
  public List<Crop> findAll() {
    return new ArrayList<>(cropSpringRepository.findAllByOrderByNameAsc());
  }

  @Override
  public Optional<Crop> loadCrop(CropId cropId) {
    return cropSpringRepository.findById(cropId);
  }
}
