package cm.domeni.agriparcelle.service;

import cm.domeni.agriparcelle.domain.exception.InvalidParcelGeometryException;
import cm.domeni.agriparcelle.domain.exception.InvalidParcelPayloadException;
import cm.domeni.agriparcelle.domain.exception.ParcelOverlapException;
import cm.domeni.agriparcelle.domain.farm.Farm;
import cm.domeni.agriparcelle.domain.farm.FarmFetcher;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.parcel.Parcel;
import cm.domeni.agriparcelle.domain.parcel.ParcelData;
import cm.domeni.agriparcelle.domain.parcel.ParcelFactory;
import cm.domeni.agriparcelle.domain.parcel.ParcelFetcher;
import cm.domeni.agriparcelle.domain.parcel.ParcelId;
import cm.domeni.agriparcelle.domain.parcel.ParcelUpdateData;
import cm.domeni.agriparcelle.domain.parcel.ParcelUpdater;
import cm.domeni.agriparcelle.security.CurrentUser;
import cm.domeni.agriparcelle.security.TenantContext;
import cm.domeni.agriparcelle.service.mapper.ParcelMapper;
import cm.domeni.generated.agriparcelle.dto.CreateParcelDTO;
import cm.domeni.generated.agriparcelle.dto.GeoJsonFeatureCollectionDTO;
import cm.domeni.generated.agriparcelle.dto.GeoJsonFeatureDTO;
import cm.domeni.generated.agriparcelle.dto.ParcelDTO;
import cm.domeni.generated.agriparcelle.dto.UpdateParcelDTO;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.locationtech.jts.geom.Polygon;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ParcelService {
  private static final int WGS84_SRID = 4326;

  private final ParcelFactory parcelFactory;
  private final ParcelFetcher parcelFetcher;
  private final ParcelUpdater parcelUpdater;
  private final ParcelMapper parcelMapper;
  private final TenantContext tenantContext;
  private final FarmFetcher farmFetcher;

  @Transactional
  public UUID createParcel(CreateParcelDTO data) {
    if (data == null) {
      throw new InvalidParcelPayloadException("create parcel payload is required");
    }

    FarmId farmId = tenantContext.resolveFarmId(data.getFarmId());
    assertCanAccessFarm(farmId);
    return createParcelInternal(farmId, data);
  }

  @Transactional
  public UUID createParcelInFarm(UUID farmId, CreateParcelDTO data) {
    assertCanAccessFarm(new FarmId(farmId));
    return createParcelInternal(new FarmId(farmId), data);
  }

  @Transactional(readOnly = true)
  public List<ParcelDTO> fetchAllParcels() {
    CurrentUser user = tenantContext.currentUser();
    List<Parcel> parcels =
        user.isAdmin()
            ? parcelFetcher.loadAllParcels()
            : parcelFetcher.loadParcelsByFarm(tenantContext.requireFarmId());
    return parcels.stream().map(parcelMapper::map).toList();
  }

  @Transactional(readOnly = true)
  public GeoJsonFeatureCollectionDTO fetchParcelsByFarm(UUID farmId) {
    FarmId scopedFarmId = new FarmId(farmId);
    assertCanAccessFarm(scopedFarmId);
    List<GeoJsonFeatureDTO> features =
        parcelFetcher.loadParcelsByFarm(scopedFarmId).stream()
            .map(
                parcel ->
                    new GeoJsonFeatureDTO()
                        .type(GeoJsonFeatureDTO.TypeEnum.FEATURE)
                        .id(parcel.getId().toUUID())
                        .geometry(parcelMapper.map(parcel.getBoundary()))
                        .properties(parcelMapper.mapProperties(parcel)))
            .toList();
    return new GeoJsonFeatureCollectionDTO()
        .type(GeoJsonFeatureCollectionDTO.TypeEnum.FEATURE_COLLECTION)
        .features(features);
  }

  @Transactional(readOnly = true)
  public ParcelDTO getByParcelId(UUID parcelId) {
    return parcelMapper.map(findScopedParcel(parcelId));
  }

  @Transactional
  public ParcelDTO patchParcel(UUID parcelId, UpdateParcelDTO updateParcelDTO) {
    if (updateParcelDTO == null) {
      throw new InvalidParcelPayloadException("update parcel payload is required");
    }
    Parcel parcel = findScopedParcel(parcelId);
    ParcelUpdateData data = parcelMapper.map(updateParcelDTO);
    if (data == null) {
      throw new InvalidParcelPayloadException("update parcel payload is required");
    }
    if (data.name() != null && data.name().isBlank()) {
      throw new InvalidParcelPayloadException("parcel name must not be blank");
    }
    if (data.boundary() != null) {
      validateGeometry(data.boundary());
      findAndRejectOverlap(parcel.getFarmId(), data.boundary(), parcel.getId());
    }
    return parcelMapper.map(parcelUpdater.update(parcel, data));
  }

  @Transactional
  public void deleteParcel(UUID parcelId) {
    parcelUpdater.delete(findScopedParcel(parcelId));
  }

  private UUID createParcelInternal(FarmId farmId, @Nullable CreateParcelDTO data) {
    if (data == null) {
      throw new InvalidParcelPayloadException("create parcel payload is required");
    }

    ParcelData mappedData = parcelMapper.map(data);
    if (mappedData == null) {
      throw new InvalidParcelPayloadException("create parcel payload is invalid");
    }
    validate(mappedData);
    Polygon boundary = mappedData.boundary();
    if (boundary == null) {
      throw new InvalidParcelPayloadException("parcel boundary must be a valid polygon");
    }
    findAndRejectOverlap(farmId, boundary, null);

    ParcelData scopedData =
        ParcelData.builder()
            .name(mappedData.name())
            .cropType(mappedData.cropType())
            .soilType(mappedData.soilType())
            .boundary(boundary)
            .farmId(farmId)
            .build();

    Parcel createdParcel = parcelFactory.create(scopedData);
    if (createdParcel.getId() == null
        || createdParcel.getId().getValue() == null
        || createdParcel.getId().getValue().isBlank()) {
      throw new IllegalStateException("created parcel has no identifier");
    }

    try {
      return UUID.fromString(createdParcel.getId().getValue());
    } catch (IllegalArgumentException exception) {
      throw new IllegalStateException("created parcel id is not a valid UUID", exception);
    }
  }

  private void findAndRejectOverlap(FarmId farmId, Polygon boundary, @Nullable ParcelId excluded) {
    parcelFetcher
        .findOverlappingParcelId(farmId, boundary, excluded)
        .ifPresent(
            overlappingId -> {
              throw new ParcelOverlapException(overlappingId.toUUID());
            });
  }

  private void assertCanAccessFarm(FarmId farmId) {
    Farm farm = farmFetcher.getById(farmId.toUUID());
    tenantContext.assertCanRead(farm);
  }

  private Parcel findScopedParcel(UUID parcelId) {
    if (tenantContext.isAdmin()) {
      return parcelFetcher.getById(parcelId);
    }
    return parcelFetcher.getByIdForFarm(parcelId, tenantContext.requireFarmId());
  }

  private void validate(ParcelData data) {
    if (data == null || data.name() == null || data.name().isBlank() || data.cropType() == null) {
      throw new InvalidParcelPayloadException("create parcel payload is invalid");
    }
    Polygon boundary = data.boundary();
    if (boundary == null || boundary.isEmpty()) {
      throw new InvalidParcelPayloadException("parcel boundary must be a valid polygon");
    }
    validateGeometry(boundary);
  }

  private void validateGeometry(Polygon boundary) {
    if (!boundary.isValid() || boundary.isEmpty()) {
      throw new InvalidParcelGeometryException("parcel boundary polygon is invalid");
    }
    if (boundary.getArea() <= 0.0) {
      throw new InvalidParcelGeometryException("parcel boundary polygon must have a positive area");
    }
    if (boundary.getSRID() != WGS84_SRID) {
      throw new InvalidParcelGeometryException("parcel boundary must use WGS84 (SRID 4326)");
    }
  }
}
