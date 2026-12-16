package cm.domeni.agriparcelle.service;

import cm.domeni.agriparcelle.domain.crop.StagePhoto;
import cm.domeni.agriparcelle.domain.crop.StagePhotoId;
import cm.domeni.agriparcelle.domain.crop.StagePhotoRepository;
import cm.domeni.agriparcelle.domain.exception.InvalidStagePhotoException;
import cm.domeni.agriparcelle.domain.exception.StagePhotoLimitExceededException;
import cm.domeni.agriparcelle.domain.exception.StagePhotoTooLargeException;
import cm.domeni.agriparcelle.domain.exception.StorageUnavailableException;
import cm.domeni.agriparcelle.domain.exception.UnsupportedStagePhotoFormatException;
import cm.domeni.agriparcelle.domain.storage.ObjectStorage;
import cm.domeni.agriparcelle.service.CulturalStageService.ScopedStage;
import cm.domeni.agriparcelle.service.mapper.CropMapper;
import cm.domeni.generated.agriparcelle.dto.StagePhotoDTO;
import java.io.IOException;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class StagePhotoService {

  public static final int MAX_PHOTOS_PER_STAGE = 5;
  public static final long MAX_PHOTO_SIZE_BYTES = 5L * 1024L * 1024L;

  private final CulturalStageService culturalStageService;
  private final StagePhotoRepository stagePhotoRepository;
  private final Optional<ObjectStorage> objectStorage;
  private final CropMapper cropMapper;
  private final Clock clock;

  @Transactional
  public StagePhotoDTO uploadPhoto(
      UUID stageId,
      @Nullable MultipartFile file,
      @Nullable Double latitude,
      @Nullable Double longitude,
      @Nullable String takenAt,
      @Nullable String caption) {
    ScopedStage scoped = culturalStageService.resolveScopedStageWithParcel(stageId);
    ObjectStorage storage =
        objectStorage.orElseThrow(
            () -> new StorageUnavailableException("object storage is disabled"));

    if (file == null || file.isEmpty()) {
      throw new InvalidStagePhotoException("photo file is required and must not be empty");
    }
    if (file.getSize() > MAX_PHOTO_SIZE_BYTES) {
      throw new StagePhotoTooLargeException("photo exceeds the 5 MB limit");
    }

    byte[] bytes;
    try {
      bytes = file.getBytes();
    } catch (IOException exception) {
      throw new InvalidStagePhotoException("unable to read uploaded photo content");
    }
    if (bytes.length == 0) {
      throw new InvalidStagePhotoException("photo file must not be empty");
    }
    if (bytes.length > MAX_PHOTO_SIZE_BYTES) {
      throw new StagePhotoTooLargeException("photo exceeds the 5 MB limit");
    }

    ImageFormat format = detectAndValidateFormat(file.getContentType(), bytes);
    validateCoordinates(latitude, longitude);
    Instant captureInstant = parseTakenAt(takenAt);
    String normalizedCaption = validateCaption(caption);

    long existingCount = stagePhotoRepository.countByCulturalStageId(scoped.stage().getId());
    if (existingCount >= MAX_PHOTOS_PER_STAGE) {
      throw new StagePhotoLimitExceededException(
          "maximum of " + MAX_PHOTOS_PER_STAGE + " photos per cultural stage reached");
    }

    StagePhotoId photoId = new StagePhotoId(UUID.randomUUID());
    String farmId = scoped.parcel().getFarmId().getValue();
    String storageKey =
        "farms/"
            + farmId
            + "/stages/"
            + scoped.stage().getId().getValue()
            + "/"
            + photoId.getValue()
            + format.extension();

    storage.put(storageKey, bytes, format.mimeType());

    Instant uploadedAt = Instant.now(clock);
    StagePhoto saved =
        stagePhotoRepository.save(
            StagePhoto.builder()
                .id(photoId)
                .culturalStageId(scoped.stage().getId())
                .storageKey(storageKey)
                .contentType(format.mimeType())
                .sizeBytes((long) bytes.length)
                .originalFilename(sanitizeFilename(file.getOriginalFilename()))
                .latitude(latitude)
                .longitude(longitude)
                .takenAt(captureInstant)
                .uploadedAt(uploadedAt)
                .caption(normalizedCaption)
                .build());
    return cropMapper.map(saved);
  }

  private ImageFormat detectAndValidateFormat(@Nullable String rawContentType, byte[] bytes) {
    if (rawContentType == null || rawContentType.isBlank()) {
      throw new UnsupportedStagePhotoFormatException(
          "photo content type is required (JPEG, PNG or WebP)");
    }
    String mime = rawContentType.split(";")[0].trim().toLowerCase(Locale.ROOT);
    return switch (mime) {
      case "image/jpeg" -> {
        if (!isJpeg(bytes)) {
          throw new UnsupportedStagePhotoFormatException("file content is not a valid JPEG image");
        }
        yield ImageFormat.JPEG;
      }
      case "image/png" -> {
        if (!isPng(bytes)) {
          throw new UnsupportedStagePhotoFormatException("file content is not a valid PNG image");
        }
        yield ImageFormat.PNG;
      }
      case "image/webp" -> {
        if (!isWebp(bytes)) {
          throw new UnsupportedStagePhotoFormatException("file content is not a valid WebP image");
        }
        yield ImageFormat.WEBP;
      }
      default ->
          throw new UnsupportedStagePhotoFormatException(
              "unsupported photo format: only JPEG, PNG and WebP are accepted");
    };
  }

  private static boolean isJpeg(byte[] bytes) {
    return bytes.length >= 3
        && (bytes[0] & 0xFF) == 0xFF
        && (bytes[1] & 0xFF) == 0xD8
        && (bytes[2] & 0xFF) == 0xFF;
  }

  private static boolean isPng(byte[] bytes) {
    return bytes.length >= 8
        && (bytes[0] & 0xFF) == 0x89
        && bytes[1] == 0x50
        && bytes[2] == 0x4E
        && bytes[3] == 0x47
        && bytes[4] == 0x0D
        && bytes[5] == 0x0A
        && bytes[6] == 0x1A
        && bytes[7] == 0x0A;
  }

  private static boolean isWebp(byte[] bytes) {
    return bytes.length >= 12
        && bytes[0] == 'R'
        && bytes[1] == 'I'
        && bytes[2] == 'F'
        && bytes[3] == 'F'
        && bytes[8] == 'W'
        && bytes[9] == 'E'
        && bytes[10] == 'B'
        && bytes[11] == 'P';
  }

  private static void validateCoordinates(@Nullable Double latitude, @Nullable Double longitude) {
    if ((latitude == null) != (longitude == null)) {
      throw new InvalidStagePhotoException("latitude and longitude must be provided together");
    }
    if (latitude != null && longitude != null) {
      if (!Double.isFinite(latitude)
          || !Double.isFinite(longitude)
          || latitude < -90.0
          || latitude > 90.0
          || longitude < -180.0
          || longitude > 180.0) {
        throw new InvalidStagePhotoException(
            "GPS coordinates must be valid WGS84 latitude [-90, 90] and longitude [-180, 180]");
      }
    }
  }

  private Instant parseTakenAt(@Nullable String takenAt) {
    if (takenAt == null || takenAt.isBlank()) {
      return Instant.now(clock);
    }
    String trimmed = takenAt.trim();
    try {
      return Instant.parse(trimmed);
    } catch (DateTimeParseException ignored) {
      try {
        return OffsetDateTime.parse(trimmed).toInstant();
      } catch (DateTimeParseException exception) {
        throw new InvalidStagePhotoException("takenAt must be a valid ISO-8601 timestamp");
      }
    }
  }

  private static @Nullable String validateCaption(@Nullable String caption) {
    if (caption == null || caption.isBlank()) {
      return null;
    }
    String trimmed = caption.trim();
    if (trimmed.length() > 255) {
      throw new InvalidStagePhotoException("caption must not exceed 255 characters");
    }
    return trimmed;
  }

  private static @Nullable String sanitizeFilename(@Nullable String originalFilename) {
    if (originalFilename == null || originalFilename.isBlank()) {
      return null;
    }
    String normalized = originalFilename.replaceAll("\\p{Cntrl}", "").replace('\\', '/').trim();
    int slashIdx = normalized.lastIndexOf('/');
    String baseName = slashIdx >= 0 ? normalized.substring(slashIdx + 1) : normalized;
    baseName = baseName.replace("..", "").trim();
    if (baseName.isEmpty() || ".".equals(baseName)) {
      return null;
    }
    return baseName.length() > 255 ? baseName.substring(0, 255) : baseName;
  }

  private enum ImageFormat {
    JPEG("image/jpeg", ".jpg"),
    PNG("image/png", ".png"),
    WEBP("image/webp", ".webp");

    private final String mimeType;
    private final String extension;

    ImageFormat(String mimeType, String extension) {
      this.mimeType = mimeType;
      this.extension = extension;
    }

    String mimeType() {
      return mimeType;
    }

    String extension() {
      return extension;
    }
  }
}
