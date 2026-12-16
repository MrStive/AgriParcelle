package cm.domeni.agriparcelle.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

import cm.domeni.agriparcelle.api.error.ApiError;
import cm.domeni.agriparcelle.api.filter.IdempotencyFilter;
import cm.domeni.agriparcelle.support.AbstractPostgisIntegrationTest;
import cm.domeni.agriparcelle.support.JwtTestTokens;
import cm.domeni.generated.agriparcelle.dto.CreationResponseDTO;
import cm.domeni.generated.agriparcelle.dto.CropTypeDTO;
import cm.domeni.generated.agriparcelle.dto.GeoJsonFeatureCollectionDTO;
import cm.domeni.generated.agriparcelle.dto.GeoJsonFeatureDTO;
import cm.domeni.generated.agriparcelle.dto.GeoJsonPolygonDTO;
import cm.domeni.generated.agriparcelle.dto.ParcelDTO;
import cm.domeni.generated.agriparcelle.dto.ParcelStatusDTO;
import cm.domeni.generated.agriparcelle.dto.SoilTypeDTO;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class ParcelGisIntegrationTest extends AbstractPostgisIntegrationTest {

  private static final double WGS84_SEMI_MAJOR_AXIS_M = 6_378_137.0;
  private static final double WGS84_ECCENTRICITY_SQ = 0.0066943799901413165;

  @Autowired private StringRedisTemplate stringRedisTemplate;

  @Test
  void createParcelInFarmShouldComputeGeodesicAreaAndPerimeterWithinOnePercent() {
    String token = loginAccessToken(JwtTestTokens.EXPLOITANT_EMAIL);
    Map<String, Object> payload =
        parcelPayload(
            "Parcelle Géodésique", 1.0, 10.0, rectangleCoordinates(12.00, 4.00, 12.01, 4.01));

    ResponseEntity<CreationResponseDTO> created =
        post(
            "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
            payload,
            token,
            CreationResponseDTO.class);

    assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(created.getBody()).isNotNull();
    UUID parcelId = created.getBody().getNewId();

    ResponseEntity<ParcelDTO> fetched = get("/api/v1/parcels/" + parcelId, token, ParcelDTO.class);
    assertThat(fetched.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(fetched.getBody()).isNotNull();

    double phi = Math.toRadians(4.005);
    double sinPhi = Math.sin(phi);
    double cosPhi = Math.cos(phi);
    double denom = Math.sqrt(1.0 - WGS84_ECCENTRICITY_SQ * sinPhi * sinPhi);
    double meridionalRadius =
        WGS84_SEMI_MAJOR_AXIS_M * (1.0 - WGS84_ECCENTRICITY_SQ) / (denom * denom * denom);
    double primeVerticalRadius = WGS84_SEMI_MAJOR_AXIS_M / denom;

    double heightM = meridionalRadius * Math.toRadians(0.01);
    double widthM = primeVerticalRadius * cosPhi * Math.toRadians(0.01);
    double expectedAreaHa = (heightM * widthM) / 10_000.0;
    double expectedPerimeterM = 2.0 * (heightM + widthM);

    double actualAreaHa = fetched.getBody().getAreaHectares();
    double actualPerimeterM = fetched.getBody().getPerimeterM();

    assertThat(Math.abs(actualAreaHa - expectedAreaHa) / expectedAreaHa).isLessThan(0.01);
    assertThat(Math.abs(actualPerimeterM - expectedPerimeterM) / expectedPerimeterM)
        .isLessThan(0.01);
  }

  @Test
  void createParcelInFarmShouldRejectSelfIntersectingPolygonWith422() {
    String token = loginAccessToken(JwtTestTokens.EXPLOITANT_EMAIL);
    List<List<List<Double>>> bowTie =
        List.of(
            List.of(
                List.of(12.10, 4.10),
                List.of(12.11, 4.11),
                List.of(12.11, 4.10),
                List.of(12.10, 4.11),
                List.of(12.10, 4.10)));

    ResponseEntity<ApiError> response =
        post(
            "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
            parcelPayload("Parcelle Auto-Intersection", null, null, bowTie),
            token,
            ApiError.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().code()).isEqualTo("AGRIPARCELLE-422-001");
  }

  @Test
  void createParcelInFarmShouldRejectUnclosedAndDegeneratePolygonsWith422() {
    String token = loginAccessToken(JwtTestTokens.EXPLOITANT_EMAIL);

    List<List<List<Double>>> unclosed =
        List.of(
            List.of(
                List.of(12.12, 4.10),
                List.of(12.13, 4.10),
                List.of(12.13, 4.11),
                List.of(12.12, 4.11)));
    ResponseEntity<ApiError> unclosedRes =
        post(
            "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
            parcelPayload("Non Fermée", null, null, unclosed),
            token,
            ApiError.class);
    assertThat(unclosedRes.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    assertThat(unclosedRes.getBody()).isNotNull();
    assertThat(unclosedRes.getBody().code()).isEqualTo("AGRIPARCELLE-422-001");

    List<List<List<Double>>> tooFewPoints =
        List.of(List.of(List.of(12.12, 4.10), List.of(12.13, 4.10), List.of(12.12, 4.10)));
    ResponseEntity<ApiError> degenerateRes =
        post(
            "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
            parcelPayload("Trop Courte", null, null, tooFewPoints),
            token,
            ApiError.class);
    assertThat(degenerateRes.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    assertThat(degenerateRes.getBody()).isNotNull();
    assertThat(degenerateRes.getBody().code()).isEqualTo("AGRIPARCELLE-422-001");

    List<List<List<Double>>> outOfRange =
        List.of(
            List.of(
                List.of(185.0, 4.10),
                List.of(186.0, 4.10),
                List.of(186.0, 4.11),
                List.of(185.0, 4.11),
                List.of(185.0, 4.10)));
    ResponseEntity<ApiError> outOfRangeRes =
        post(
            "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
            parcelPayload("Hors WGS84", null, null, outOfRange),
            token,
            ApiError.class);
    assertThat(outOfRangeRes.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);
    assertThat(outOfRangeRes.getBody()).isNotNull();
    assertThat(outOfRangeRes.getBody().code()).isEqualTo("AGRIPARCELLE-422-001");
  }

  @Test
  void createParcelInFarmShouldDetectOverlapReturn409WithConflictingIdAndAllowSharedBoundary() {
    String farmOneToken = loginAccessToken(JwtTestTokens.EXPLOITANT_EMAIL);
    String farmTwoToken = loginAccessToken(JwtTestTokens.OTHER_EXPLOITANT_EMAIL);

    ResponseEntity<CreationResponseDTO> createdA =
        post(
            "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
            parcelPayload(
                "Parcelle Base", null, null, rectangleCoordinates(12.20, 4.20, 12.21, 4.21)),
            farmOneToken,
            CreationResponseDTO.class);
    assertThat(createdA.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    UUID parcelAId = createdA.getBody().getNewId();

    ResponseEntity<ApiError> partialOverlap =
        post(
            "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
            parcelPayload(
                "Chevauchement Partiel",
                null,
                null,
                rectangleCoordinates(12.205, 4.205, 12.215, 4.215)),
            farmOneToken,
            ApiError.class);
    assertThat(partialOverlap.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(partialOverlap.getBody()).isNotNull();
    assertThat(partialOverlap.getBody().code()).isEqualTo("AGRIPARCELLE-409-001");
    assertThat(partialOverlap.getBody().conflictingParcelId()).isEqualTo(parcelAId);

    ResponseEntity<ApiError> contained =
        post(
            "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
            parcelPayload(
                "Parcelle Incluse", null, null, rectangleCoordinates(12.202, 4.202, 12.208, 4.208)),
            farmOneToken,
            ApiError.class);
    assertThat(contained.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(contained.getBody()).isNotNull();
    assertThat(contained.getBody().code()).isEqualTo("AGRIPARCELLE-409-001");
    assertThat(contained.getBody().conflictingParcelId()).isEqualTo(parcelAId);

    ResponseEntity<CreationResponseDTO> adjacent =
        post(
            "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
            parcelPayload(
                "Parcelle Adjacente", null, null, rectangleCoordinates(12.21, 4.20, 12.22, 4.21)),
            farmOneToken,
            CreationResponseDTO.class);
    assertThat(adjacent.getStatusCode()).isEqualTo(HttpStatus.CREATED);

    ResponseEntity<CreationResponseDTO> otherFarmSamePolygon =
        post(
            "/api/v1/farms/" + JwtTestTokens.FARM_TWO_ID + "/parcels",
            parcelPayload(
                "Parcelle Autre Ferme", null, null, rectangleCoordinates(12.20, 4.20, 12.21, 4.21)),
            farmTwoToken,
            CreationResponseDTO.class);
    assertThat(otherFarmSamePolygon.getStatusCode()).isEqualTo(HttpStatus.CREATED);
  }

  @Test
  void fetchParcelsByFarmShouldReturnGeoJsonFeatureCollectionAndEnforceTenancy() {
    String token = loginAccessToken(JwtTestTokens.EXPLOITANT_EMAIL);
    ResponseEntity<CreationResponseDTO> created =
        post(
            "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
            parcelPayload(
                "Parcelle FeatureCollection",
                null,
                null,
                rectangleCoordinates(12.25, 4.25, 12.26, 4.26)),
            token,
            CreationResponseDTO.class);
    assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    UUID parcelId = created.getBody().getNewId();

    ResponseEntity<GeoJsonFeatureCollectionDTO> collectionRes =
        get(
            "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
            token,
            GeoJsonFeatureCollectionDTO.class);
    assertThat(collectionRes.getStatusCode()).isEqualTo(HttpStatus.OK);
    GeoJsonFeatureCollectionDTO collection = collectionRes.getBody();
    assertThat(collection).isNotNull();
    assertThat(collection.getType())
        .isEqualTo(GeoJsonFeatureCollectionDTO.TypeEnum.FEATURE_COLLECTION);
    assertThat(collection.getFeatures())
        .filteredOn(feature -> parcelId.equals(feature.getId()))
        .singleElement()
        .satisfies(
            feature -> {
              assertThat(feature.getType()).isEqualTo(GeoJsonFeatureDTO.TypeEnum.FEATURE);
              assertThat(feature.getGeometry().getType())
                  .isEqualTo(GeoJsonPolygonDTO.TypeEnum.POLYGON);
              assertThat(feature.getGeometry().getCoordinates()).isNotEmpty();
              assertThat(feature.getProperties().getName()).isEqualTo("Parcelle FeatureCollection");
              assertThat(feature.getProperties().getFarmId()).isEqualTo(JwtTestTokens.FARM_ONE_ID);
              assertThat(feature.getProperties().getCropType()).isEqualTo(CropTypeDTO.MAIZE);
              assertThat(feature.getProperties().getStatus()).isEqualTo(ParcelStatusDTO.ACTIVE);
              assertThat(feature.getProperties().getSoilType()).isEqualTo(SoilTypeDTO.FERRALSOL);
              assertThat(feature.getProperties().getAreaHectares()).isPositive();
              assertThat(feature.getProperties().getPerimeterM()).isPositive();
              assertThat(feature.getProperties().getCreatedAt()).isNotNull();
            });

    ResponseEntity<ApiError> crossTenant =
        get("/api/v1/farms/" + JwtTestTokens.FARM_TWO_ID + "/parcels", token, ApiError.class);
    assertThat(crossTenant.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(crossTenant.getBody()).isNotNull();
    assertThat(crossTenant.getBody().code()).isEqualTo("AGRIPARCELLE-403-001");
  }

  @Test
  void patchAndDeleteParcelShouldRecomputeMetricsEnforceOverlapsAndFreeFootprint() {
    String token = loginAccessToken(JwtTestTokens.EXPLOITANT_EMAIL);
    UUID parcelAId =
        post(
                "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
                parcelPayload(
                    "Parcelle A", null, null, rectangleCoordinates(12.30, 4.30, 12.31, 4.31)),
                token,
                CreationResponseDTO.class)
            .getBody()
            .getNewId();
    UUID parcelBId =
        post(
                "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
                parcelPayload(
                    "Parcelle B", null, null, rectangleCoordinates(12.32, 4.30, 12.33, 4.31)),
                token,
                CreationResponseDTO.class)
            .getBody()
            .getNewId();

    ParcelDTO initialA = get("/api/v1/parcels/" + parcelAId, token, ParcelDTO.class).getBody();
    assertThat(initialA).isNotNull();

    ResponseEntity<ParcelDTO> metadataPatched =
        patch(
            "/api/v1/parcels/" + parcelAId,
            Map.of("name", "Parcelle A Modifiée", "status", "FALLOW"),
            token,
            ParcelDTO.class);
    assertThat(metadataPatched.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(metadataPatched.getBody()).isNotNull();
    assertThat(metadataPatched.getBody().getName()).isEqualTo("Parcelle A Modifiée");
    assertThat(metadataPatched.getBody().getStatus()).isEqualTo(ParcelStatusDTO.FALLOW);
    assertThat(metadataPatched.getBody().getAreaHectares()).isEqualTo(initialA.getAreaHectares());
    assertThat(metadataPatched.getBody().getPerimeterM()).isEqualTo(initialA.getPerimeterM());

    ResponseEntity<ParcelDTO> expanded =
        patch(
            "/api/v1/parcels/" + parcelAId,
            Map.of(
                "boundary",
                Map.of(
                    "type",
                    "Polygon",
                    "coordinates",
                    rectangleCoordinates(12.30, 4.30, 12.315, 4.31))),
            token,
            ParcelDTO.class);
    assertThat(expanded.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(expanded.getBody()).isNotNull();
    assertThat(expanded.getBody().getAreaHectares() / initialA.getAreaHectares())
        .isCloseTo(1.5, offset(0.05));

    ResponseEntity<ApiError> overlapPatch =
        patch(
            "/api/v1/parcels/" + parcelAId,
            Map.of(
                "boundary",
                Map.of(
                    "type",
                    "Polygon",
                    "coordinates",
                    rectangleCoordinates(12.315, 4.30, 12.325, 4.31))),
            token,
            ApiError.class);
    assertThat(overlapPatch.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(overlapPatch.getBody()).isNotNull();
    assertThat(overlapPatch.getBody().conflictingParcelId()).isEqualTo(parcelBId);

    ResponseEntity<ApiError> invalidPatch =
        patch(
            "/api/v1/parcels/" + parcelAId,
            Map.of(
                "boundary",
                Map.of(
                    "type",
                    "Polygon",
                    "coordinates",
                    List.of(
                        List.of(
                            List.of(12.30, 4.30),
                            List.of(12.31, 4.31),
                            List.of(12.31, 4.30),
                            List.of(12.30, 4.31),
                            List.of(12.30, 4.30))))),
            token,
            ApiError.class);
    assertThat(invalidPatch.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);

    ResponseEntity<Void> deleted = delete("/api/v1/parcels/" + parcelAId, token);
    assertThat(deleted.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

    ResponseEntity<ApiError> afterDelete =
        get("/api/v1/parcels/" + parcelAId, token, ApiError.class);
    assertThat(afterDelete.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);

    GeoJsonFeatureCollectionDTO farmCollection =
        get(
                "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
                token,
                GeoJsonFeatureCollectionDTO.class)
            .getBody();
    assertThat(farmCollection).isNotNull();
    assertThat(farmCollection.getFeatures().stream().map(GeoJsonFeatureDTO::getId))
        .doesNotContain(parcelAId);

    ResponseEntity<CreationResponseDTO> recreated =
        post(
            "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
            parcelPayload(
                "Parcelle Réoccupée", null, null, rectangleCoordinates(12.30, 4.30, 12.31, 4.31)),
            token,
            CreationResponseDTO.class);
    assertThat(recreated.getStatusCode()).isEqualTo(HttpStatus.CREATED);
  }

  @Test
  void idempotencyFilterShouldReplayCachedResponseFromRedisAndValidateUuidV4() {
    String token = loginAccessToken(JwtTestTokens.EXPLOITANT_EMAIL);
    String idempotencyKey = UUID.randomUUID().toString();
    Map<String, Object> payload =
        parcelPayload(
            "Parcelle Idempotente", null, null, rectangleCoordinates(12.40, 4.40, 12.41, 4.41));

    ResponseEntity<CreationResponseDTO> first =
        post(
            "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
            payload,
            token,
            Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, idempotencyKey),
            CreationResponseDTO.class);
    assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(first.getBody()).isNotNull();
    UUID createdId = first.getBody().getNewId();
    assertThat(first.getHeaders().getFirst(IdempotencyFilter.REPLAYED_HEADER)).isNull();

    Set<String> redisKeys = stringRedisTemplate.keys("*:" + idempotencyKey);
    assertThat(redisKeys).isNotEmpty();

    ResponseEntity<CreationResponseDTO> replay =
        post(
            "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
            payload,
            token,
            Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, idempotencyKey.toUpperCase(Locale.ROOT)),
            CreationResponseDTO.class);
    assertThat(replay.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(replay.getBody()).isNotNull();
    assertThat(replay.getBody().getNewId()).isEqualTo(createdId);
    assertThat(replay.getHeaders().getFirst(IdempotencyFilter.REPLAYED_HEADER)).isEqualTo("true");

    GeoJsonFeatureCollectionDTO collection =
        get(
                "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
                token,
                GeoJsonFeatureCollectionDTO.class)
            .getBody();
    assertThat(collection).isNotNull();
    assertThat(
            collection.getFeatures().stream()
                .filter(feature -> createdId.equals(feature.getId()))
                .count())
        .isEqualTo(1);

    ResponseEntity<ApiError> invalidKey =
        post(
            "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
            payload,
            token,
            Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, "not-a-uuid"),
            ApiError.class);
    assertThat(invalidKey.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(invalidKey.getBody()).isNotNull();
    assertThat(invalidKey.getBody().code()).isEqualTo(IdempotencyFilter.INVALID_KEY_CODE);

    ResponseEntity<ApiError> uuidV1Key =
        post(
            "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
            payload,
            token,
            Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, "6ba7b810-9dad-11d1-80b4-00c04fd430c8"),
            ApiError.class);
    assertThat(uuidV1Key.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(uuidV1Key.getBody()).isNotNull();
    assertThat(uuidV1Key.getBody().code()).isEqualTo(IdempotencyFilter.INVALID_KEY_CODE);

    String retryKey = UUID.randomUUID().toString();
    ResponseEntity<ApiError> failedAttempt =
        post(
            "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
            parcelPayload(
                "Invalide Puis Valide",
                null,
                null,
                List.of(List.of(List.of(12.42, 4.40), List.of(12.43, 4.40), List.of(12.42, 4.40)))),
            token,
            Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, retryKey),
            ApiError.class);
    assertThat(failedAttempt.getStatusCode()).isEqualTo(HttpStatus.UNPROCESSABLE_ENTITY);

    ResponseEntity<CreationResponseDTO> retriedValid =
        post(
            "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID + "/parcels",
            parcelPayload(
                "Invalide Puis Valide", null, null, rectangleCoordinates(12.42, 4.40, 12.43, 4.41)),
            token,
            Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, retryKey),
            CreationResponseDTO.class);
    assertThat(retriedValid.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(retriedValid.getHeaders().getFirst(IdempotencyFilter.REPLAYED_HEADER)).isNull();

    String deleteKey = UUID.randomUUID().toString();
    ResponseEntity<Void> firstDelete =
        delete(
            "/api/v1/parcels/" + createdId,
            token,
            Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, deleteKey));
    assertThat(firstDelete.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(firstDelete.getHeaders().getFirst(IdempotencyFilter.REPLAYED_HEADER)).isNull();

    ResponseEntity<Void> replayDelete =
        delete(
            "/api/v1/parcels/" + createdId,
            token,
            Map.of(IdempotencyFilter.IDEMPOTENCY_HEADER, deleteKey));
    assertThat(replayDelete.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);
    assertThat(replayDelete.getHeaders().getFirst(IdempotencyFilter.REPLAYED_HEADER))
        .isEqualTo("true");
  }

  private Map<String, Object> parcelPayload(
      String name, Double areaHectares, Double perimeterM, List<List<List<Double>>> coordinates) {
    Map<String, Object> payload = new HashMap<>();
    payload.put("name", name);
    payload.put("cropType", "MAIZE");
    payload.put("soilType", "FERRALSOL");
    if (areaHectares != null) {
      payload.put("areaHectares", areaHectares);
    }
    if (perimeterM != null) {
      payload.put("perimeterM", perimeterM);
    }
    payload.put("boundary", Map.of("type", "Polygon", "coordinates", coordinates));
    return payload;
  }

  private List<List<List<Double>>> rectangleCoordinates(
      double minLon, double minLat, double maxLon, double maxLat) {
    return List.of(
        List.of(
            List.of(minLon, minLat),
            List.of(maxLon, minLat),
            List.of(maxLon, maxLat),
            List.of(minLon, maxLat),
            List.of(minLon, minLat)));
  }
}
