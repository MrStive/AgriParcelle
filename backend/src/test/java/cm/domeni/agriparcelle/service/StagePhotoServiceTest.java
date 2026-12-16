package cm.domeni.agriparcelle.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import cm.domeni.agriparcelle.domain.crop.CropCycle;
import cm.domeni.agriparcelle.domain.crop.CropCycleId;
import cm.domeni.agriparcelle.domain.crop.CulturalStage;
import cm.domeni.agriparcelle.domain.crop.CulturalStageId;
import cm.domeni.agriparcelle.domain.crop.StagePhoto;
import cm.domeni.agriparcelle.domain.crop.StagePhotoRepository;
import cm.domeni.agriparcelle.domain.exception.InvalidStagePhotoException;
import cm.domeni.agriparcelle.domain.exception.StagePhotoLimitExceededException;
import cm.domeni.agriparcelle.domain.exception.StagePhotoTooLargeException;
import cm.domeni.agriparcelle.domain.exception.StorageUnavailableException;
import cm.domeni.agriparcelle.domain.exception.UnsupportedStagePhotoFormatException;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.parcel.Parcel;
import cm.domeni.agriparcelle.domain.parcel.ParcelId;
import cm.domeni.agriparcelle.domain.storage.ObjectStorage;
import cm.domeni.agriparcelle.service.CulturalStageService.ScopedStage;
import cm.domeni.agriparcelle.service.mapper.CropMapper;
import cm.domeni.generated.agriparcelle.dto.StagePhotoDTO;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class StagePhotoServiceTest {

  private static final Clock FIXED_CLOCK =
      Clock.fixed(Instant.parse("2026-12-15T10:00:00Z"), ZoneOffset.UTC);

  @Mock private CulturalStageService culturalStageService;
  @Mock private StagePhotoRepository stagePhotoRepository;
  @Mock private ObjectStorage objectStorage;

  private StagePhotoService stagePhotoService;
  private final CropMapper cropMapper = Mappers.getMapper(CropMapper.class);

  @BeforeEach
  void setUp() {
    stagePhotoService =
        new StagePhotoService(
            culturalStageService,
            stagePhotoRepository,
            Optional.of(objectStorage),
            cropMapper,
            FIXED_CLOCK);
  }

  @Test
  void uploadPhotoShouldAcceptValidJpegPngAndWebp() {
    UUID stageId = UUID.randomUUID();
    ScopedStage scoped = scopedStage(stageId);
    given(culturalStageService.resolveScopedStageWithParcel(stageId)).willReturn(scoped);
    given(stagePhotoRepository.countByCulturalStageId(scoped.stage().getId())).willReturn(0L);
    given(stagePhotoRepository.save(any(StagePhoto.class)))
        .willAnswer(invocation -> invocation.getArgument(0));

    MockMultipartFile webp =
        new MockMultipartFile(
            "file",
            "leaf.webp",
            "image/webp",
            new byte[] {'R', 'I', 'F', 'F', 12, 0, 0, 0, 'W', 'E', 'B', 'P', 1, 2});

    StagePhotoDTO dto =
        stagePhotoService.uploadPhoto(
            stageId, webp, 3.8667, 11.5167, "2026-12-15T08:30:00Z", "Feuille saine");

    assertThat(dto.getContentType()).isEqualTo("image/webp");
    assertThat(dto.getStorageKey()).endsWith(".webp");
    assertThat(dto.getLatitude()).isEqualTo(3.8667);
    assertThat(dto.getLongitude()).isEqualTo(11.5167);
    assertThat(dto.getCaption()).isEqualTo("Feuille saine");
  }

  @Test
  void uploadPhotoWhenSpoofedMimeTypeOrUnsupportedShouldThrow415() {
    UUID stageId = UUID.randomUUID();
    given(culturalStageService.resolveScopedStageWithParcel(stageId))
        .willReturn(scopedStage(stageId));

    MockMultipartFile spoofed =
        new MockMultipartFile(
            "file", "fake.jpg", "image/jpeg", "not-a-jpeg".getBytes(StandardCharsets.UTF_8));

    assertThatThrownBy(
            () -> stagePhotoService.uploadPhoto(stageId, spoofed, null, null, null, null))
        .isInstanceOf(UnsupportedStagePhotoFormatException.class);
    verifyNoInteractions(objectStorage);
  }

  @Test
  void uploadPhotoWhenLargerThanFiveMbShouldThrow413() {
    UUID stageId = UUID.randomUUID();
    given(culturalStageService.resolveScopedStageWithParcel(stageId))
        .willReturn(scopedStage(stageId));

    byte[] oversized = new byte[(int) StagePhotoService.MAX_PHOTO_SIZE_BYTES + 1];
    oversized[0] = (byte) 0xFF;
    oversized[1] = (byte) 0xD8;
    oversized[2] = (byte) 0xFF;
    MockMultipartFile largeFile =
        new MockMultipartFile("file", "huge.jpg", "image/jpeg", oversized);

    assertThatThrownBy(
            () -> stagePhotoService.uploadPhoto(stageId, largeFile, null, null, null, null))
        .isInstanceOf(StagePhotoTooLargeException.class);
    verifyNoInteractions(objectStorage);
  }

  @Test
  void uploadPhotoWhenStageAlreadyHasFivePhotosShouldThrow409() {
    UUID stageId = UUID.randomUUID();
    ScopedStage scoped = scopedStage(stageId);
    given(culturalStageService.resolveScopedStageWithParcel(stageId)).willReturn(scoped);
    given(stagePhotoRepository.countByCulturalStageId(scoped.stage().getId())).willReturn(5L);

    MockMultipartFile jpeg =
        new MockMultipartFile(
            "file",
            "sixth.jpg",
            "image/jpeg",
            new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00});

    assertThatThrownBy(() -> stagePhotoService.uploadPhoto(stageId, jpeg, null, null, null, null))
        .isInstanceOf(StagePhotoLimitExceededException.class);
    verifyNoInteractions(objectStorage);
  }

  @Test
  void uploadPhotoWhenOnlyLatitudeProvidedShouldThrow400() {
    UUID stageId = UUID.randomUUID();
    given(culturalStageService.resolveScopedStageWithParcel(stageId))
        .willReturn(scopedStage(stageId));

    MockMultipartFile jpeg =
        new MockMultipartFile(
            "file",
            "gps.jpg",
            "image/jpeg",
            new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0});

    assertThatThrownBy(() -> stagePhotoService.uploadPhoto(stageId, jpeg, 3.85, null, null, null))
        .isInstanceOf(InvalidStagePhotoException.class)
        .hasMessageContaining("together");
    verifyNoInteractions(objectStorage);
  }

  @Test
  void uploadPhotoShouldSanitizePathTraversalAndControlCharactersInFilename() {
    UUID stageId = UUID.randomUUID();
    ScopedStage scoped = scopedStage(stageId);
    given(culturalStageService.resolveScopedStageWithParcel(stageId)).willReturn(scoped);
    given(stagePhotoRepository.countByCulturalStageId(scoped.stage().getId())).willReturn(0L);
    given(stagePhotoRepository.save(any(StagePhoto.class)))
        .willAnswer(invocation -> invocation.getArgument(0));

    MockMultipartFile maliciousName =
        new MockMultipartFile(
            "file",
            "../../etc/passwd\r\n..photo\0.jpg",
            "image/jpeg",
            new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0});

    StagePhotoDTO dto =
        stagePhotoService.uploadPhoto(stageId, maliciousName, null, null, null, null);

    assertThat(dto.getOriginalFilename()).isEqualTo("passwdphoto.jpg");
    assertThat(dto.getStorageKey()).doesNotContain("passwd");
    assertThat(dto.getStorageKey()).endsWith(".jpg");
  }

  @Test
  void uploadPhotoWhenStorageIsDisabledShouldThrow503() {
    StagePhotoService disabledService =
        new StagePhotoService(
            culturalStageService, stagePhotoRepository, Optional.empty(), cropMapper, FIXED_CLOCK);
    UUID stageId = UUID.randomUUID();
    given(culturalStageService.resolveScopedStageWithParcel(stageId))
        .willReturn(scopedStage(stageId));

    MockMultipartFile jpeg =
        new MockMultipartFile(
            "file", "photo.jpg", "image/jpeg", new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});

    assertThatThrownBy(() -> disabledService.uploadPhoto(stageId, jpeg, null, null, null, null))
        .isInstanceOf(StorageUnavailableException.class);
  }

  private ScopedStage scopedStage(UUID stageId) {
    CulturalStage stage = CulturalStage.builder().id(new CulturalStageId(stageId)).build();
    CropCycle cycle = CropCycle.builder().id(new CropCycleId(UUID.randomUUID())).build();
    Parcel parcel =
        Parcel.builder()
            .id(new ParcelId(UUID.randomUUID()))
            .farmId(new FarmId(UUID.randomUUID()))
            .build();
    return new ScopedStage(stage, cycle, parcel);
  }
}
