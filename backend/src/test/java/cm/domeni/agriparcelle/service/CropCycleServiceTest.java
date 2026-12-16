package cm.domeni.agriparcelle.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.times;

import cm.domeni.agriparcelle.domain.crop.Crop;
import cm.domeni.agriparcelle.domain.crop.CropCycle;
import cm.domeni.agriparcelle.domain.crop.CropCycleRepository;
import cm.domeni.agriparcelle.domain.crop.CropId;
import cm.domeni.agriparcelle.domain.crop.CropRepository;
import cm.domeni.agriparcelle.domain.crop.CulturalStage;
import cm.domeni.agriparcelle.domain.crop.CulturalStageRepository;
import cm.domeni.agriparcelle.domain.crop.StageInputRepository;
import cm.domeni.agriparcelle.domain.crop.StagePhotoRepository;
import cm.domeni.agriparcelle.domain.exception.InvalidCropCyclePayloadException;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.parcel.Parcel;
import cm.domeni.agriparcelle.domain.parcel.ParcelFetcher;
import cm.domeni.agriparcelle.domain.parcel.ParcelId;
import cm.domeni.agriparcelle.security.TenantContext;
import cm.domeni.agriparcelle.service.mapper.CropMapper;
import cm.domeni.generated.agriparcelle.dto.CreateCropCycleDTO;
import cm.domeni.generated.agriparcelle.dto.CropCycleDTO;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class CropCycleServiceTest {

  private static final Clock FIXED_CLOCK =
      Clock.fixed(Instant.parse("2026-03-10T08:00:00Z"), ZoneOffset.UTC);

  @Mock private CropRepository cropRepository;
  @Mock private CropCycleRepository cropCycleRepository;
  @Mock private CulturalStageRepository culturalStageRepository;
  @Mock private StageInputRepository stageInputRepository;
  @Mock private StagePhotoRepository stagePhotoRepository;
  @Mock private ParcelFetcher parcelFetcher;
  @Mock private TenantContext tenantContext;

  private CropCycleService cropCycleService;

  @BeforeEach
  void setUp() {
    CropMapper mapper = Mappers.getMapper(CropMapper.class);
    cropCycleService =
        new CropCycleService(
            cropRepository,
            cropCycleRepository,
            culturalStageRepository,
            stageInputRepository,
            stagePhotoRepository,
            parcelFetcher,
            tenantContext,
            mapper,
            FIXED_CLOCK);
  }

  @Test
  void createCropCycleShouldDefaultSownAreaToParcelAreaAndGenerateSevenStages() {
    UUID parcelId = UUID.randomUUID();
    UUID cropId = UUID.randomUUID();
    UUID farmId = UUID.randomUUID();

    Parcel parcel =
        Parcel.builder()
            .id(new ParcelId(parcelId))
            .farmId(new FarmId(farmId))
            .areaHectares(new BigDecimal("4.5000"))
            .build();
    Crop crop =
        Crop.builder()
            .id(new CropId(cropId))
            .code("MAIS")
            .name("Maïs")
            .variety("CMS 8704")
            .cycleDays(120)
            .theoreticalYieldKgPerHa(new BigDecimal("4500.00"))
            .build();

    given(tenantContext.isAdmin()).willReturn(false);
    given(tenantContext.requireFarmId()).willReturn(new FarmId(farmId));
    given(parcelFetcher.getByIdForFarm(parcelId, new FarmId(farmId))).willReturn(parcel);
    given(cropRepository.loadCrop(new CropId(cropId))).willReturn(Optional.of(crop));
    given(cropCycleRepository.save(any(CropCycle.class)))
        .willAnswer(invocation -> invocation.getArgument(0));
    given(culturalStageRepository.save(any(CulturalStage.class)))
        .willAnswer(invocation -> invocation.getArgument(0));

    CreateCropCycleDTO request =
        new CreateCropCycleDTO()
            .cropId(cropId)
            .season("GRANDE_SAISON_2026")
            .startDate(LocalDate.of(2026, 3, 1));

    CropCycleDTO result = cropCycleService.createCropCycle(parcelId, request);

    assertThat(result.getParcelId()).isEqualTo(parcelId);
    assertThat(result.getCropId()).isEqualTo(cropId);
    assertThat(result.getVariety()).isEqualTo("CMS 8704");
    assertThat(result.getSownAreaHa()).isEqualTo(4.5);
    assertThat(result.getYieldTargetKgPerHa()).isEqualTo(4500.0);
    assertThat(result.getExpectedYieldKg()).isEqualTo(20250.0);
    assertThat(result.getEndDate()).isEqualTo(LocalDate.of(2026, 6, 29));
    assertThat(result.getStages()).hasSize(7);
    then(culturalStageRepository).should(times(7)).save(any(CulturalStage.class));
  }

  @Test
  void createCropCycleWhenSownAreaExceedsParcelAreaShouldThrow400() {
    UUID parcelId = UUID.randomUUID();
    UUID cropId = UUID.randomUUID();
    Parcel parcel =
        Parcel.builder().id(new ParcelId(parcelId)).areaHectares(new BigDecimal("2.0000")).build();
    Crop crop = Crop.builder().id(new CropId(cropId)).name("Maïs").cycleDays(120).build();

    given(tenantContext.isAdmin()).willReturn(true);
    given(parcelFetcher.getById(parcelId)).willReturn(parcel);
    given(cropRepository.loadCrop(new CropId(cropId))).willReturn(Optional.of(crop));

    CreateCropCycleDTO request =
        new CreateCropCycleDTO()
            .cropId(cropId)
            .season("SAISON_A")
            .startDate(LocalDate.of(2026, 3, 1))
            .sownAreaHa(2.5);

    assertThatThrownBy(() -> cropCycleService.createCropCycle(parcelId, request))
        .isInstanceOf(InvalidCropCyclePayloadException.class)
        .hasMessageContaining("parcel area");
  }
}
