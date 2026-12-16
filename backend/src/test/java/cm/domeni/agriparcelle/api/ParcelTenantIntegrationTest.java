package cm.domeni.agriparcelle.api;

import static org.assertj.core.api.Assertions.assertThat;

import cm.domeni.agriparcelle.api.error.ApiError;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.parcel.CropType;
import cm.domeni.agriparcelle.domain.parcel.Parcel;
import cm.domeni.agriparcelle.domain.parcel.ParcelId;
import cm.domeni.agriparcelle.domain.parcel.ParcelName;
import cm.domeni.agriparcelle.domain.parcel.ParcelRepository;
import cm.domeni.agriparcelle.domain.parcel.ParcelStatus;
import cm.domeni.agriparcelle.support.AbstractPostgisIntegrationTest;
import cm.domeni.agriparcelle.support.JwtTestTokens;
import cm.domeni.generated.agriparcelle.dto.CreationResponseDTO;
import cm.domeni.generated.agriparcelle.dto.ParcelDTO;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class ParcelTenantIntegrationTest extends AbstractPostgisIntegrationTest {
  private static final GeometryFactory GEOMETRY_FACTORY =
      new GeometryFactory(new PrecisionModel(), 4326);

  @Autowired private ParcelRepository parcelRepository;

  @Test
  void unauthenticatedRequestIsRejected() {
    ResponseEntity<String> response = get("/api/v1/parcels", null, String.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
  }

  @Test
  void exploitantOnlyListsParcelsOfItsOwnFarm() {
    String token = loginAccessToken(JwtTestTokens.EXPLOITANT_EMAIL);

    ResponseEntity<ParcelDTO[]> response = get("/api/v1/parcels", token, ParcelDTO[].class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody()).isNotEmpty();
    assertThat(Arrays.stream(response.getBody()).map(ParcelDTO::getFarmId))
        .containsOnly(JwtTestTokens.FARM_ONE_ID);
    assertThat(Arrays.stream(response.getBody()).map(ParcelDTO::getName))
        .contains("Parcelle Manguier");
  }

  @Test
  void otherTenantOnlyListsItsOwnParcels() {
    UUID farmTwoParcelId =
        persistParcelForFarm(JwtTestTokens.FARM_TWO_ID, "Parcelle Tenancy Farm2", 10.10, 4.10);
    String token = loginAccessToken(JwtTestTokens.OTHER_EXPLOITANT_EMAIL);

    ResponseEntity<ParcelDTO[]> response = get("/api/v1/parcels", token, ParcelDTO[].class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isNotNull();
    assertThat(Arrays.stream(response.getBody()).map(ParcelDTO::getFarmId))
        .containsOnly(JwtTestTokens.FARM_TWO_ID);
    assertThat(Arrays.stream(response.getBody()).map(ParcelDTO::getId))
        .contains(farmTwoParcelId)
        .doesNotContain(UUID.fromString("6f1f6f6e-9f3e-4f0e-9f5a-1c2b3d4e5f60"));
  }

  @Test
  void crossTenantParcelByIdReturns404() {
    UUID farmTwoParcelId =
        persistParcelForFarm(JwtTestTokens.FARM_TWO_ID, "Parcelle Tenancy Cross", 10.15, 4.15);

    String ownerToken = loginAccessToken(JwtTestTokens.OTHER_EXPLOITANT_EMAIL);
    ResponseEntity<ParcelDTO> own =
        get("/api/v1/parcels/" + farmTwoParcelId, ownerToken, ParcelDTO.class);
    assertThat(own.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(own.getBody()).isNotNull();
    assertThat(own.getBody().getFarmId()).isEqualTo(JwtTestTokens.FARM_TWO_ID);

    String otherToken = loginAccessToken(JwtTestTokens.EXPLOITANT_EMAIL);
    ResponseEntity<ApiError> forbiddenAsNotFound =
        get("/api/v1/parcels/" + farmTwoParcelId, otherToken, ApiError.class);
    assertThat(forbiddenAsNotFound.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(forbiddenAsNotFound.getBody()).isNotNull();
    assertThat(forbiddenAsNotFound.getBody().code()).isEqualTo("AGRIPARCELLE-404-001");
  }

  @Test
  void agronomeCanCreateParcelInItsOwnFarm() {
    String token = loginAccessToken(JwtTestTokens.AGRONOME_EMAIL);

    ResponseEntity<CreationResponseDTO> created =
        post(
            "/api/v1/parcels",
            parcelPayload("Parcelle Agronome", null, 10.20, 4.20),
            token,
            CreationResponseDTO.class);

    assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(created.getBody()).isNotNull();
    UUID parcelId = created.getBody().getNewId();

    ResponseEntity<ParcelDTO> fetched = get("/api/v1/parcels/" + parcelId, token, ParcelDTO.class);
    assertThat(fetched.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(fetched.getBody()).isNotNull();
    assertThat(fetched.getBody().getFarmId()).isEqualTo(JwtTestTokens.FARM_ONE_ID);
    assertThat(fetched.getBody().getAreaHectares()).isPositive().isNotEqualTo(12.5);
    assertThat(fetched.getBody().getPerimeterM()).isPositive().isNotEqualTo(1420.0);
    assertThat(fetched.getBody().getSoilType().getValue()).isEqualTo("FERRALSOL");
  }

  @Test
  void superviseurCannotCreateParcel() {
    String token = loginAccessToken(JwtTestTokens.SUPERVISEUR_EMAIL);

    ResponseEntity<ApiError> response =
        post(
            "/api/v1/parcels",
            parcelPayload("Parcelle Interdite", null, 10.25, 4.25),
            token,
            ApiError.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().code()).isEqualTo("AGRIPARCELLE-403-002");
  }

  @Test
  void tenantUserCannotCreateParcelForAnotherFarm() {
    String token = loginAccessToken(JwtTestTokens.EXPLOITANT_EMAIL);

    ResponseEntity<ApiError> response =
        post(
            "/api/v1/parcels",
            parcelPayload("Parcelle Hors Tenant", JwtTestTokens.FARM_TWO_ID, 10.30, 4.30),
            token,
            ApiError.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().code()).isEqualTo("AGRIPARCELLE-403-001");
  }

  @Test
  void adminMustProvideFarmIdToCreateParcel() {
    String token = loginAccessToken(JwtTestTokens.ADMIN_EMAIL);

    ResponseEntity<ApiError> response =
        post(
            "/api/v1/parcels",
            parcelPayload("Parcelle Admin Sans Ferme", null, 10.35, 4.35),
            token,
            ApiError.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().code()).isEqualTo("AGRIPARCELLE-400-002");
  }

  @Test
  void adminCanCreateAndReadParcelsInAnyFarm() {
    String token = loginAccessToken(JwtTestTokens.ADMIN_EMAIL);

    ResponseEntity<CreationResponseDTO> created =
        post(
            "/api/v1/parcels",
            parcelPayload("Parcelle Admin Farm2", JwtTestTokens.FARM_TWO_ID, 10.40, 4.40),
            token,
            CreationResponseDTO.class);
    assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(created.getBody()).isNotNull();
    UUID parcelId = created.getBody().getNewId();

    ResponseEntity<ParcelDTO> fetched = get("/api/v1/parcels/" + parcelId, token, ParcelDTO.class);
    assertThat(fetched.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(fetched.getBody()).isNotNull();
    assertThat(fetched.getBody().getFarmId()).isEqualTo(JwtTestTokens.FARM_TWO_ID);

    ResponseEntity<ParcelDTO[]> all = get("/api/v1/parcels", token, ParcelDTO[].class);
    assertThat(all.getBody()).isNotNull();
    assertThat(Arrays.stream(all.getBody()).map(ParcelDTO::getId)).contains(parcelId);
    assertThat(Arrays.stream(all.getBody()).map(ParcelDTO::getFarmId))
        .contains(JwtTestTokens.FARM_ONE_ID, JwtTestTokens.FARM_TWO_ID);
  }

  private UUID persistParcelForFarm(UUID farmId, String name, double minLon, double minLat) {
    UUID id = UUID.randomUUID();
    parcelRepository.save(
        Parcel.builder()
            .id(new ParcelId(id))
            .name(new ParcelName(name))
            .farmId(new FarmId(farmId))
            .cropType(CropType.CASSAVA)
            .status(ParcelStatus.ACTIVE)
            .areaHectares(new BigDecimal("7.5"))
            .boundary(square(minLon, minLat))
            .createdAt(Instant.now())
            .build());
    return id;
  }

  private Map<String, Object> parcelPayload(
      String name, @Nullable UUID farmId, double minLon, double minLat) {
    Map<String, Object> payload = new HashMap<>();
    payload.put("name", name);
    payload.put("cropType", "MAIZE");
    payload.put("areaHectares", 12.5);
    payload.put("perimeterM", 1420.0);
    payload.put("soilType", "FERRALSOL");
    payload.put(
        "boundary",
        Map.of(
            "type",
            "Polygon",
            "coordinates",
            List.of(
                List.of(
                    List.of(minLon, minLat),
                    List.of(minLon + 0.01, minLat),
                    List.of(minLon + 0.01, minLat + 0.01),
                    List.of(minLon, minLat + 0.01),
                    List.of(minLon, minLat)))));
    if (farmId != null) {
      payload.put("farmId", farmId.toString());
    }
    return payload;
  }

  private Polygon square(double minLon, double minLat) {
    return GEOMETRY_FACTORY.createPolygon(
        new Coordinate[] {
          new Coordinate(minLon, minLat),
          new Coordinate(minLon + 0.01, minLat),
          new Coordinate(minLon + 0.01, minLat + 0.01),
          new Coordinate(minLon, minLat + 0.01),
          new Coordinate(minLon, minLat)
        });
  }
}
