package cm.domeni.agriparcelle.api;

import static org.assertj.core.api.Assertions.assertThat;

import cm.domeni.agriparcelle.api.error.ApiError;
import cm.domeni.agriparcelle.support.AbstractPostgisIntegrationTest;
import cm.domeni.agriparcelle.support.JwtTestTokens;
import cm.domeni.generated.agriparcelle.dto.CreateFarmDTO;
import cm.domeni.generated.agriparcelle.dto.CreationResponseDTO;
import cm.domeni.generated.agriparcelle.dto.FarmDTO;
import cm.domeni.generated.agriparcelle.dto.UpdateFarmDTO;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class FarmIntegrationTest extends AbstractPostgisIntegrationTest {

  @Test
  void unauthenticatedRequestIsRejected() {
    ResponseEntity<String> response = get("/api/v1/farms", null, String.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
  }

  @Test
  void exploitantSeesOnlyItsOwnFarms() {
    String token = loginAccessToken(JwtTestTokens.EXPLOITANT_EMAIL);

    ResponseEntity<FarmDTO[]> response = get("/api/v1/farms", token, FarmDTO[].class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isNotNull();
    List<UUID> ids = Arrays.stream(response.getBody()).map(FarmDTO::getId).toList();
    assertThat(ids).contains(JwtTestTokens.FARM_ONE_ID).doesNotContain(JwtTestTokens.FARM_TWO_ID);
  }

  @Test
  void otherExploitantIsIsolatedToItsOwnFarm() {
    String token = loginAccessToken(JwtTestTokens.OTHER_EXPLOITANT_EMAIL);

    ResponseEntity<FarmDTO[]> response = get("/api/v1/farms", token, FarmDTO[].class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isNotNull();
    List<UUID> ids = Arrays.stream(response.getBody()).map(FarmDTO::getId).toList();
    assertThat(ids).contains(JwtTestTokens.FARM_TWO_ID).doesNotContain(JwtTestTokens.FARM_ONE_ID);
  }

  @Test
  void adminSeesEveryFarm() {
    String token = loginAccessToken(JwtTestTokens.ADMIN_EMAIL);

    ResponseEntity<FarmDTO[]> response = get("/api/v1/farms", token, FarmDTO[].class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isNotNull();
    List<UUID> ids = Arrays.stream(response.getBody()).map(FarmDTO::getId).toList();
    assertThat(ids).contains(JwtTestTokens.FARM_ONE_ID, JwtTestTokens.FARM_TWO_ID);
  }

  @Test
  void agronomeSeesItsTenantFarm() {
    String token = loginAccessToken(JwtTestTokens.AGRONOME_EMAIL);

    ResponseEntity<FarmDTO[]> response = get("/api/v1/farms", token, FarmDTO[].class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isNotNull();
    List<UUID> ids = Arrays.stream(response.getBody()).map(FarmDTO::getId).toList();
    assertThat(ids).containsExactly(JwtTestTokens.FARM_ONE_ID);
  }

  @Test
  void crossTenantFarmReadReturns403() {
    String token = loginAccessToken(JwtTestTokens.EXPLOITANT_EMAIL);

    ResponseEntity<ApiError> response =
        get("/api/v1/farms/" + JwtTestTokens.FARM_TWO_ID, token, ApiError.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().code()).isEqualTo("AGRIPARCELLE-403-001");
  }

  @Test
  void exploitantCanCreateUpdateAndSoftDeleteItsFarm() {
    String token = loginAccessToken(JwtTestTokens.EXPLOITANT_EMAIL);

    ResponseEntity<CreationResponseDTO> created =
        post(
            "/api/v1/farms",
            new CreateFarmDTO()
                .name("Exploitation Test CRUD")
                .description("Créée par le test d'intégration")
                .region("Littoral")
                .city("Douala")
                .areaHa(12.5),
            token,
            CreationResponseDTO.class);
    assertThat(created.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(created.getBody()).isNotNull();
    UUID farmId = created.getBody().getNewId();
    assertThat(farmId).isNotNull();

    ResponseEntity<FarmDTO> fetched = get("/api/v1/farms/" + farmId, token, FarmDTO.class);
    assertThat(fetched.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(fetched.getBody()).isNotNull();
    assertThat(fetched.getBody().getName()).isEqualTo("Exploitation Test CRUD");
    assertThat(fetched.getBody().getRegion()).isEqualTo("Littoral");
    assertThat(fetched.getBody().getCity()).isEqualTo("Douala");
    assertThat(fetched.getBody().getAreaHa()).isEqualTo(12.5);
    assertThat(fetched.getBody().getOwnerId()).isEqualTo(JwtTestTokens.USER_ONE_ID);
    assertThat(fetched.getBody().getCreatedAt()).isNotNull();

    ResponseEntity<FarmDTO> updated =
        put(
            "/api/v1/farms/" + farmId,
            new UpdateFarmDTO().name("Exploitation Test CRUD modifiée").city("Kribi"),
            token,
            FarmDTO.class);
    assertThat(updated.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(updated.getBody()).isNotNull();
    assertThat(updated.getBody().getName()).isEqualTo("Exploitation Test CRUD modifiée");
    assertThat(updated.getBody().getCity()).isEqualTo("Kribi");
    assertThat(updated.getBody().getRegion()).isEqualTo("Littoral");
    assertThat(updated.getBody().getAreaHa()).isEqualTo(12.5);

    ResponseEntity<Void> deleted = delete("/api/v1/farms/" + farmId, token);
    assertThat(deleted.getStatusCode()).isEqualTo(HttpStatus.NO_CONTENT);

    ResponseEntity<ApiError> afterDelete = get("/api/v1/farms/" + farmId, token, ApiError.class);
    assertThat(afterDelete.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    assertThat(afterDelete.getBody()).isNotNull();
    assertThat(afterDelete.getBody().code()).isEqualTo("AGRIPARCELLE-404-002");

    ResponseEntity<FarmDTO[]> list = get("/api/v1/farms", token, FarmDTO[].class);
    assertThat(list.getBody()).isNotNull();
    assertThat(Arrays.stream(list.getBody()).map(FarmDTO::getId)).doesNotContain(farmId);
  }

  @Test
  void createFarmWithBlankNameReturns400() {
    String token = loginAccessToken(JwtTestTokens.EXPLOITANT_EMAIL);

    ResponseEntity<ApiError> response =
        post("/api/v1/farms", new CreateFarmDTO().name("   ").areaHa(1.0), token, ApiError.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().code()).isEqualTo("AGRIPARCELLE-400-VALIDATION");
  }

  @Test
  void agronomeCannotCreateFarm() {
    String token = loginAccessToken(JwtTestTokens.AGRONOME_EMAIL);

    ResponseEntity<ApiError> response =
        post(
            "/api/v1/farms",
            new CreateFarmDTO().name("Exploitation interdite"),
            token,
            ApiError.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().code()).isEqualTo("AGRIPARCELLE-403-002");
  }

  @Test
  void superviseurCannotCreateFarm() {
    String token = loginAccessToken(JwtTestTokens.SUPERVISEUR_EMAIL);

    ResponseEntity<ApiError> response =
        post(
            "/api/v1/farms",
            new CreateFarmDTO().name("Exploitation interdite"),
            token,
            ApiError.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().code()).isEqualTo("AGRIPARCELLE-403-002");
  }

  @Test
  void agronomeCannotUpdateFarm() {
    String token = loginAccessToken(JwtTestTokens.AGRONOME_EMAIL);

    ResponseEntity<ApiError> response =
        put(
            "/api/v1/farms/" + JwtTestTokens.FARM_ONE_ID,
            new UpdateFarmDTO().name("Tentative"),
            token,
            ApiError.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().code()).isEqualTo("AGRIPARCELLE-403-002");
  }

  @Test
  void exploitantCannotModifyAnotherTenantsFarm() {
    String token = loginAccessToken(JwtTestTokens.EXPLOITANT_EMAIL);

    ResponseEntity<ApiError> update =
        put(
            "/api/v1/farms/" + JwtTestTokens.FARM_TWO_ID,
            new UpdateFarmDTO().name("Tentative"),
            token,
            ApiError.class);
    assertThat(update.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(update.getBody()).isNotNull();
    assertThat(update.getBody().code()).isEqualTo("AGRIPARCELLE-403-001");

    ResponseEntity<ApiError> deletion =
        restTemplate.exchange(
            "/api/v1/farms/" + JwtTestTokens.FARM_TWO_ID,
            org.springframework.http.HttpMethod.DELETE,
            new org.springframework.http.HttpEntity<>(bearerHeaders(token)),
            ApiError.class);
    assertThat(deletion.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(deletion.getBody()).isNotNull();
    assertThat(deletion.getBody().code()).isEqualTo("AGRIPARCELLE-403-001");
  }

  private org.springframework.http.HttpHeaders bearerHeaders(String token) {
    org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
    headers.setBearerAuth(token);
    return headers;
  }
}
