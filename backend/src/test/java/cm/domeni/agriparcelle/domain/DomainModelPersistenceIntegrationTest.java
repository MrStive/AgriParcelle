package cm.domeni.agriparcelle.domain;

import static org.assertj.core.api.Assertions.assertThat;

import cm.domeni.agriparcelle.domain.crop.Crop;
import cm.domeni.agriparcelle.domain.crop.CropCycle;
import cm.domeni.agriparcelle.domain.crop.CropCycleId;
import cm.domeni.agriparcelle.domain.crop.CropCycleRepository;
import cm.domeni.agriparcelle.domain.crop.CropCycleStatus;
import cm.domeni.agriparcelle.domain.crop.CropId;
import cm.domeni.agriparcelle.domain.crop.CropRepository;
import cm.domeni.agriparcelle.domain.crop.CulturalStage;
import cm.domeni.agriparcelle.domain.crop.CulturalStageId;
import cm.domeni.agriparcelle.domain.crop.CulturalStageRepository;
import cm.domeni.agriparcelle.domain.crop.CulturalStageStatus;
import cm.domeni.agriparcelle.domain.crop.StageInput;
import cm.domeni.agriparcelle.domain.crop.StageInputId;
import cm.domeni.agriparcelle.domain.crop.StageInputRepository;
import cm.domeni.agriparcelle.domain.crop.StageInputType;
import cm.domeni.agriparcelle.domain.crop.StagePhoto;
import cm.domeni.agriparcelle.domain.crop.StagePhotoId;
import cm.domeni.agriparcelle.domain.crop.StagePhotoRepository;
import cm.domeni.agriparcelle.domain.farm.Farm;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.farm.FarmName;
import cm.domeni.agriparcelle.domain.farm.FarmRepository;
import cm.domeni.agriparcelle.domain.harvest.Harvest;
import cm.domeni.agriparcelle.domain.harvest.HarvestId;
import cm.domeni.agriparcelle.domain.harvest.HarvestRepository;
import cm.domeni.agriparcelle.domain.parcel.CropType;
import cm.domeni.agriparcelle.domain.parcel.Parcel;
import cm.domeni.agriparcelle.domain.parcel.ParcelId;
import cm.domeni.agriparcelle.domain.parcel.ParcelName;
import cm.domeni.agriparcelle.domain.parcel.ParcelRepository;
import cm.domeni.agriparcelle.domain.parcel.ParcelStatus;
import cm.domeni.agriparcelle.domain.parcel.SoilType;
import cm.domeni.agriparcelle.domain.user.User;
import cm.domeni.agriparcelle.domain.user.UserEmail;
import cm.domeni.agriparcelle.domain.user.UserId;
import cm.domeni.agriparcelle.domain.user.UserRepository;
import cm.domeni.agriparcelle.domain.user.UserRole;
import cm.domeni.agriparcelle.support.AbstractPostgisIntegrationTest;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;

class DomainModelPersistenceIntegrationTest extends AbstractPostgisIntegrationTest {
  private static final GeometryFactory GEOMETRY_FACTORY =
      new GeometryFactory(new PrecisionModel(), 4326);

  @Autowired private UserRepository userRepository;
  @Autowired private FarmRepository farmRepository;
  @Autowired private ParcelRepository parcelRepository;
  @Autowired private CropRepository cropRepository;
  @Autowired private CropCycleRepository cropCycleRepository;
  @Autowired private CulturalStageRepository culturalStageRepository;
  @Autowired private StageInputRepository stageInputRepository;
  @Autowired private StagePhotoRepository stagePhotoRepository;
  @Autowired private HarvestRepository harvestRepository;
  @Autowired private EntityManager entityManager;

  @Test
  @Transactional
  void shouldPersistAndReloadTheNineDomainTables() {
    UUID userId = UUID.randomUUID();
    UserId domainUserId = new UserId(userId);
    userRepository.save(
        User.builder()
            .id(domainUserId)
            .email(new UserEmail("domain-" + userId + "@agriparcelle.cm"))
            .phone("+237699000111")
            .passwordHash("$argon2id$placeholder")
            .role(UserRole.EXPLOITANT)
            .createdAt(Instant.now())
            .build());

    UUID farmId = UUID.randomUUID();
    FarmId domainFarmId = new FarmId(farmId);
    farmRepository.save(
        Farm.builder()
            .id(domainFarmId)
            .ownerId(domainUserId)
            .name(new FarmName("Ferme Domaine Test"))
            .description("Exploitation de test de persistance")
            .region("Centre")
            .city("Yaoundé")
            .areaHectares(new BigDecimal("48.2500"))
            .createdAt(Instant.now())
            .build());

    UUID parcelId = UUID.randomUUID();
    ParcelId domainParcelId = new ParcelId(parcelId);
    parcelRepository.save(
        Parcel.builder()
            .id(domainParcelId)
            .name(new ParcelName("Parcelle Domaine Test"))
            .farmId(domainFarmId)
            .cropType(CropType.MAIZE)
            .status(ParcelStatus.ACTIVE)
            .areaHectares(new BigDecimal("6.5000"))
            .perimeterM(new BigDecimal("1040.00"))
            .soilType(SoilType.FERRALSOL)
            .boundary(square())
            .createdAt(Instant.now())
            .build());

    UUID cropId = UUID.randomUUID();
    CropId domainCropId = new CropId(cropId);
    cropRepository.save(
        Crop.builder()
            .id(domainCropId)
            .name("Maïs Domaine")
            .variety("Jaune")
            .family("Poaceae")
            .cycleDays(110)
            .description("Variété de test")
            .build());

    UUID cropCycleId = UUID.randomUUID();
    CropCycleId domainCropCycleId = new CropCycleId(cropCycleId);
    cropCycleRepository.save(
        CropCycle.builder()
            .id(domainCropCycleId)
            .parcelId(domainParcelId)
            .cropId(domainCropId)
            .label("Campagne Domaine 2026")
            .startDate(LocalDate.of(2026, 3, 1))
            .endDate(LocalDate.of(2026, 7, 15))
            .status(CropCycleStatus.IN_PROGRESS)
            .expectedYieldKg(new BigDecimal("3200.500"))
            .createdAt(Instant.now())
            .build());

    UUID stageId = UUID.randomUUID();
    CulturalStageId domainStageId = new CulturalStageId(stageId);
    culturalStageRepository.save(
        CulturalStage.builder()
            .id(domainStageId)
            .cropCycleId(domainCropCycleId)
            .name("Semis Domaine")
            .stageOrder(1)
            .startDate(LocalDate.of(2026, 3, 1))
            .endDate(LocalDate.of(2026, 3, 8))
            .status(CulturalStageStatus.COMPLETED)
            .notes("Semis de test")
            .build());

    UUID inputId = UUID.randomUUID();
    stageInputRepository.save(
        StageInput.builder()
            .id(new StageInputId(inputId))
            .culturalStageId(domainStageId)
            .type(StageInputType.FERTILIZER)
            .productName("NPK Domaine")
            .quantity(new BigDecimal("120.000"))
            .unit("kg")
            .appliedAt(Instant.parse("2026-03-02T08:00:00Z"))
            .cost(new BigDecimal("95000.00"))
            .build());

    UUID photoId = UUID.randomUUID();
    stagePhotoRepository.save(
        StagePhoto.builder()
            .id(new StagePhotoId(photoId))
            .culturalStageId(domainStageId)
            .storageKey("parcels/" + parcelId + "/semis.jpg")
            .contentType("image/jpeg")
            .takenAt(Instant.parse("2026-03-02T09:00:00Z"))
            .caption("Photo de test")
            .build());

    UUID harvestId = UUID.randomUUID();
    HarvestId domainHarvestId = new HarvestId(harvestId);
    harvestRepository.save(
        Harvest.builder()
            .id(domainHarvestId)
            .cropCycleId(domainCropCycleId)
            .harvestDate(LocalDate.of(2026, 7, 10))
            .quantityKg(new BigDecimal("1500.750"))
            .qualityGrade("A")
            .notes("Récolte de test")
            .createdAt(Instant.now())
            .build());

    entityManager.flush();
    entityManager.clear();

    User reloadedUser = userRepository.loadUser(domainUserId).orElseThrow();
    assertThat(reloadedUser.getEmail().getValue()).startsWith("domain-");
    assertThat(reloadedUser.getRole()).isEqualTo(UserRole.EXPLOITANT);
    assertThat(reloadedUser.getPhone()).isEqualTo("+237699000111");
    assertThat(reloadedUser.getPasswordHash()).isEqualTo("$argon2id$placeholder");

    Farm reloadedFarm = farmRepository.loadFarm(domainFarmId).orElseThrow();
    assertThat(reloadedFarm.getName().getValue()).isEqualTo("Ferme Domaine Test");
    assertThat(reloadedFarm.getOwnerId()).isEqualTo(domainUserId);
    assertThat(reloadedFarm.getAreaHectares()).isEqualByComparingTo("48.25");
    assertThat(farmRepository.findByOwnerId(domainUserId))
        .extracting(Farm::getId)
        .contains(domainFarmId);

    Parcel reloadedParcel = parcelRepository.loadParcel(domainParcelId).orElseThrow();
    assertThat(reloadedParcel.getName().getValue()).isEqualTo("Parcelle Domaine Test");
    assertThat(reloadedParcel.getFarmId()).isEqualTo(domainFarmId);
    assertThat(reloadedParcel.getPerimeterM()).isEqualByComparingTo("1040.00");
    assertThat(reloadedParcel.getSoilType()).isEqualTo(SoilType.FERRALSOL);
    assertThat(reloadedParcel.getBoundary().getSRID()).isEqualTo(4326);
    assertThat(reloadedParcel.getBoundary().getArea()).isGreaterThan(0.0);
    assertThat(parcelRepository.findByFarmId(domainFarmId))
        .extracting(Parcel::getId)
        .contains(domainParcelId);

    Crop reloadedCrop = cropRepository.loadCrop(domainCropId).orElseThrow();
    assertThat(reloadedCrop.getName()).isEqualTo("Maïs Domaine");
    assertThat(reloadedCrop.getCycleDays()).isEqualTo(110);

    CropCycle reloadedCycle = cropCycleRepository.loadCropCycle(domainCropCycleId).orElseThrow();
    assertThat(reloadedCycle.getParcelId()).isEqualTo(domainParcelId);
    assertThat(reloadedCycle.getCropId()).isEqualTo(domainCropId);
    assertThat(reloadedCycle.getStatus()).isEqualTo(CropCycleStatus.IN_PROGRESS);
    assertThat(reloadedCycle.getExpectedYieldKg()).isEqualByComparingTo("3200.5");
    assertThat(cropCycleRepository.findByParcelId(domainParcelId))
        .extracting(CropCycle::getId)
        .contains(domainCropCycleId);

    CulturalStage reloadedStage =
        culturalStageRepository.loadCulturalStage(domainStageId).orElseThrow();
    assertThat(reloadedStage.getName()).isEqualTo("Semis Domaine");
    assertThat(reloadedStage.getStageOrder()).isEqualTo(1);
    assertThat(reloadedStage.getCropCycleId()).isEqualTo(domainCropCycleId);
    assertThat(reloadedStage.getStatus()).isEqualTo(CulturalStageStatus.COMPLETED);
    assertThat(culturalStageRepository.findByCropCycleId(domainCropCycleId))
        .extracting(CulturalStage::getId)
        .contains(domainStageId);

    assertThat(stageInputRepository.findByCulturalStageId(domainStageId))
        .singleElement()
        .satisfies(
            input -> {
              assertThat(input.getId().toUUID()).isEqualTo(inputId);
              assertThat(input.getType()).isEqualTo(StageInputType.FERTILIZER);
              assertThat(input.getQuantity()).isEqualByComparingTo("120.000");
              assertThat(input.getAppliedAt()).isEqualTo(Instant.parse("2026-03-02T08:00:00Z"));
            });

    assertThat(stagePhotoRepository.findByCulturalStageId(domainStageId))
        .singleElement()
        .satisfies(
            photo -> {
              assertThat(photo.getId().toUUID()).isEqualTo(photoId);
              assertThat(photo.getStorageKey()).isEqualTo("parcels/" + parcelId + "/semis.jpg");
              assertThat(photo.getContentType()).isEqualTo("image/jpeg");
            });

    Harvest reloadedHarvest = harvestRepository.loadHarvest(domainHarvestId).orElseThrow();
    assertThat(reloadedHarvest.getQuantityKg()).isEqualByComparingTo("1500.75");
    assertThat(reloadedHarvest.getQualityGrade()).isEqualTo("A");
    assertThat(reloadedHarvest.getCropCycleId()).isEqualTo(domainCropCycleId);
    assertThat(harvestRepository.findByCropCycleId(domainCropCycleId))
        .extracting(Harvest::getId)
        .contains(domainHarvestId);
  }

  private Polygon square() {
    return GEOMETRY_FACTORY.createPolygon(
        new Coordinate[] {
          new Coordinate(11.49, 3.86),
          new Coordinate(11.505, 3.86),
          new Coordinate(11.505, 3.872),
          new Coordinate(11.49, 3.872),
          new Coordinate(11.49, 3.86)
        });
  }
}
