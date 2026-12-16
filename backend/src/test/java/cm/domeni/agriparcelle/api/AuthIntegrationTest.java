package cm.domeni.agriparcelle.api;

import static org.assertj.core.api.Assertions.assertThat;

import cm.domeni.agriparcelle.api.error.ApiError;
import cm.domeni.agriparcelle.support.AbstractPostgisIntegrationTest;
import cm.domeni.agriparcelle.support.JwtTestTokens;
import cm.domeni.generated.agriparcelle.dto.AuthTokensDTO;
import cm.domeni.generated.agriparcelle.dto.FarmDTO;
import cm.domeni.generated.agriparcelle.dto.UserRoleDTO;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

class AuthIntegrationTest extends AbstractPostgisIntegrationTest {

  @Test
  void loginWithSeededExploitantReturnsTokensAndIdentity() {
    AuthTokensDTO tokens = login(JwtTestTokens.EXPLOITANT_EMAIL, JwtTestTokens.DEMO_PASSWORD);

    assertThat(tokens.getAccessToken()).isNotBlank();
    assertThat(tokens.getRefreshToken()).isNotBlank();
    assertThat(tokens.getTokenType()).isEqualTo("Bearer");
    assertThat(tokens.getExpiresIn()).isEqualTo(900L);
    assertThat(tokens.getUser().getEmail()).isEqualTo(JwtTestTokens.EXPLOITANT_EMAIL);
    assertThat(tokens.getUser().getRole()).isEqualTo(UserRoleDTO.EXPLOITANT);
    assertThat(tokens.getUser().getFarmId()).isEqualTo(JwtTestTokens.FARM_ONE_ID);
    assertThat(tokens.getUser().getPhone()).isEqualTo("+237600000001");
  }

  @Test
  void loginEmailIsCaseInsensitive() {
    AuthTokensDTO tokens = login("EXPLOITANT@AGRIPARCELLE.CM", JwtTestTokens.DEMO_PASSWORD);

    assertThat(tokens.getUser().getId()).isEqualTo(JwtTestTokens.USER_ONE_ID);
  }

  @Test
  void accessTokenAuthorizesApiCalls() {
    AuthTokensDTO tokens = login(JwtTestTokens.ADMIN_EMAIL, JwtTestTokens.DEMO_PASSWORD);

    ResponseEntity<FarmDTO[]> farms =
        get("/api/v1/farms", tokens.getAccessToken(), FarmDTO[].class);

    assertThat(farms.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(farms.getBody()).isNotEmpty();
  }

  @Test
  void loginWithWrongPasswordReturns401() {
    ResponseEntity<ApiError> response =
        post(
            "/api/v1/auth/login",
            Map.of("email", JwtTestTokens.EXPLOITANT_EMAIL, "password", "WrongPassword1!"),
            null,
            ApiError.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().code()).isEqualTo("AGRIPARCELLE-401-001");
    assertThat(response.getBody().path()).isEqualTo("/api/v1/auth/login");
  }

  @Test
  void loginWithUnknownEmailReturns401() {
    ResponseEntity<ApiError> response =
        post(
            "/api/v1/auth/login",
            Map.of("email", "nobody@agriparcelle.cm", "password", JwtTestTokens.DEMO_PASSWORD),
            null,
            ApiError.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().code()).isEqualTo("AGRIPARCELLE-401-001");
  }

  @Test
  void loginWithIncompletePayloadReturns400() {
    ResponseEntity<ApiError> response =
        post("/api/v1/auth/login", Map.of("email", "not-an-email"), null, ApiError.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().code()).isEqualTo("AGRIPARCELLE-400-VALIDATION");
  }

  @Test
  void refreshRotatesTokensAndRevokesThePreviousRefreshToken() {
    AuthTokensDTO initial = login(JwtTestTokens.AGRONOME_EMAIL, JwtTestTokens.DEMO_PASSWORD);

    ResponseEntity<AuthTokensDTO> refreshed =
        post(
            "/api/v1/auth/refresh",
            Map.of("refreshToken", initial.getRefreshToken()),
            null,
            AuthTokensDTO.class);

    assertThat(refreshed.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(refreshed.getBody()).isNotNull();
    assertThat(refreshed.getBody().getRefreshToken()).isNotBlank();
    assertThat(refreshed.getBody().getRefreshToken()).isNotEqualTo(initial.getRefreshToken());
    assertThat(refreshed.getBody().getAccessToken()).isNotBlank();
    assertThat(refreshed.getBody().getUser().getRole()).isEqualTo(UserRoleDTO.AGRONOME);

    ResponseEntity<ApiError> reuse =
        post(
            "/api/v1/auth/refresh",
            Map.of("refreshToken", initial.getRefreshToken()),
            null,
            ApiError.class);

    assertThat(reuse.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    assertThat(reuse.getBody()).isNotNull();
    assertThat(reuse.getBody().code()).isEqualTo("AGRIPARCELLE-401-002");

    ResponseEntity<AuthTokensDTO> rotatedAgain =
        post(
            "/api/v1/auth/refresh",
            Map.of("refreshToken", refreshed.getBody().getRefreshToken()),
            null,
            AuthTokensDTO.class);

    assertThat(rotatedAgain.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(rotatedAgain.getBody()).isNotNull();
    assertThat(rotatedAgain.getBody().getRefreshToken())
        .isNotEqualTo(refreshed.getBody().getRefreshToken());
  }

  @Test
  void refreshWithUnknownTokenReturns401() {
    ResponseEntity<ApiError> response =
        post(
            "/api/v1/auth/refresh",
            Map.of("refreshToken", "not-a-real-refresh-token"),
            null,
            ApiError.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().code()).isEqualTo("AGRIPARCELLE-401-002");
  }

  @Test
  void refreshWithBlankTokenReturns401() {
    ResponseEntity<ApiError> response =
        post("/api/v1/auth/refresh", Map.of("refreshToken", " "), null, ApiError.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().code()).isEqualTo("AGRIPARCELLE-401-002");
  }

  @Test
  void registerCreatesExploitantDefaultFarmAndIssuesTokens() {
    ResponseEntity<AuthTokensDTO> registered =
        post(
            "/api/v1/auth/register",
            Map.of(
                "fullName",
                "Jean-Paul Mbarga",
                "email",
                "Nouveau.Producteur@agriparcelle.cm",
                "phone",
                "+237699112233",
                "password",
                "MotDePasse2026!",
                "farmName",
                "Plantation Nyong",
                "role",
                "ADMIN"),
            null,
            AuthTokensDTO.class);

    assertThat(registered.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    AuthTokensDTO body = registered.getBody();
    assertThat(body).isNotNull();
    assertThat(body.getAccessToken()).isNotBlank();
    assertThat(body.getRefreshToken()).isNotBlank();
    assertThat(body.getTokenType()).isEqualTo("Bearer");
    assertThat(body.getUser().getFullName()).isEqualTo("Jean-Paul Mbarga");
    assertThat(body.getUser().getEmail()).isEqualTo("nouveau.producteur@agriparcelle.cm");
    assertThat(body.getUser().getPhone()).isEqualTo("+237699112233");
    assertThat(body.getUser().getRole()).isEqualTo(UserRoleDTO.EXPLOITANT);
    assertThat(body.getUser().getFarmId()).isNotNull();

    ResponseEntity<FarmDTO[]> farms = get("/api/v1/farms", body.getAccessToken(), FarmDTO[].class);
    assertThat(farms.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(farms.getBody()).hasSize(1);
    assertThat(farms.getBody()[0].getName()).isEqualTo("Plantation Nyong");
    assertThat(farms.getBody()[0].getId()).isEqualTo(body.getUser().getFarmId());

    AuthTokensDTO loggedIn = login("nouveau.producteur@agriparcelle.cm", "MotDePasse2026!");
    assertThat(loggedIn.getUser().getId()).isEqualTo(body.getUser().getId());
  }

  @Test
  void registerWithDuplicateEmailOrPhoneReturns409() {
    ResponseEntity<ApiError> duplicateEmail =
        post(
            "/api/v1/auth/register",
            Map.of(
                "fullName",
                "Doublon Email",
                "email",
                JwtTestTokens.EXPLOITANT_EMAIL.toUpperCase(),
                "password",
                "MotDePasse2026!"),
            null,
            ApiError.class);

    assertThat(duplicateEmail.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(duplicateEmail.getBody()).isNotNull();
    assertThat(duplicateEmail.getBody().code()).isEqualTo("AGRIPARCELLE-409-002");

    ResponseEntity<ApiError> duplicatePhone =
        post(
            "/api/v1/auth/register",
            Map.of(
                "fullName",
                "Doublon Tel",
                "email",
                "unique-phone-check@agriparcelle.cm",
                "phone",
                "+237600000001",
                "password",
                "MotDePasse2026!"),
            null,
            ApiError.class);

    assertThat(duplicatePhone.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(duplicatePhone.getBody()).isNotNull();
    assertThat(duplicatePhone.getBody().code()).isEqualTo("AGRIPARCELLE-409-002");
  }

  @Test
  void registerWithTooShortPasswordReturns400() {
    ResponseEntity<ApiError> response =
        post(
            "/api/v1/auth/register",
            Map.of(
                "fullName",
                "Paul Etoundi",
                "email",
                "short-password@agriparcelle.cm",
                "password",
                "court"),
            null,
            ApiError.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().code()).isEqualTo("AGRIPARCELLE-400-VALIDATION");
  }
}
