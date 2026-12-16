package cm.domeni.agriparcelle.service;

import cm.domeni.agriparcelle.domain.crop.Crop;
import cm.domeni.agriparcelle.domain.crop.CropId;
import cm.domeni.agriparcelle.domain.crop.CropRepository;
import cm.domeni.agriparcelle.domain.exception.CropNotFoundException;
import cm.domeni.agriparcelle.service.mapper.CropMapper;
import cm.domeni.generated.agriparcelle.dto.CropDTO;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class CropService {

  private final CropRepository cropRepository;
  private final CropMapper cropMapper;

  @Transactional(readOnly = true)
  public List<CropDTO> fetchAllCrops() {
    return cropRepository.findAll().stream().map(cropMapper::map).toList();
  }

  @Transactional(readOnly = true)
  public CropDTO getCropById(UUID cropId) {
    Crop crop = cropRepository.loadCrop(new CropId(cropId)).orElseThrow(CropNotFoundException::new);
    return cropMapper.map(crop);
  }
}
