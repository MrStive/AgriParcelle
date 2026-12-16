package cm.domeni.agriparcelle;

import static org.assertj.core.api.Assertions.assertThat;

import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.parcel.CropType;
import cm.domeni.agriparcelle.domain.parcel.Parcel;
import cm.domeni.agriparcelle.domain.parcel.ParcelId;
import cm.domeni.agriparcelle.domain.parcel.ParcelName;
import cm.domeni.agriparcelle.domain.parcel.ParcelRepository;
import cm.domeni.agriparcelle.domain.parcel.ParcelStatus;
import cm.domeni.agriparcelle.domain.parcel.SoilType;
import cm.domeni.agriparcelle.support.JwtTestTokens;
import cm.domeni.agriparcelle.support.PostgisContainer;
import cm.domeni.generated.agriparcelle.dto.HealthStatusDTO;
import cm.domeni.generated.agriparcelle.dto.ParcelDTO;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.locationtech.jts.geom.Coordinate;
import org.locationtech.jts.geom.GeometryFactory;
import org.locationtech.jts.geom.Polygon;
import org.locationtech.jts.geom.PrecisionModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class AgriParcelleIntegrationTest {
  private static final GeometryFactory GEOMETRY_FACTORY =
      new GeometryFactory(new PrecisionModel(), 4326);

  @DynamicPropertySource
  static void datasourceProperties(DynamicPropertyRegistry registry) {
    var postgis = PostgisContainer.INSTANCE;
    registry.add("spring.datasource.url", postgis::getJdbcUrl);
    registry.add("spring.datasource.username", postgis::getUsername);
    registry.add("spring.datasource.password", postgis::getPassword);
    registry.add("spring.datasource.driver-class-name", postgis::getDriverClassName);
  }

  @Autowired private TestRestTemplate restTemplate;
  @Autowired private ParcelRepository parcelRepository;
  @Autowired private EntityManager entityManager;

  @Test
  void healthEndpointShouldBePublicAndReportUp() {
    ResponseEntity<HealthStatusDTO> response =
        restTemplate.getForEntity("/api/v1/health", HealthStatusDTO.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody().getStatus()).isEqualTo("UP");
    assertThat(response.getBody().getService()).isEqualTo("agriparcelle-backend");
  }

  @Test
  void loginEndpointShouldBePublicAndIssueTokens() {
    HttpHeaders headers = new HttpHeaders();
    headers.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
    String payload =
        """
        {"email": "%s", "password": "%s"}
        """
            .formatted(JwtTestTokens.EXPLOITANT_EMAIL, JwtTestTokens.DEMO_PASSWORD);

    ResponseEntity<String> response =
        restTemplate.postForEntity(
            "/api/v1/auth/login", new HttpEntity<>(payload, headers), String.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).contains("accessToken").contains("refreshToken");
  }

  @Test
  void parcelEndpointShouldRejectUnauthenticatedRequests() {
    ResponseEntity<String> response = restTemplate.getForEntity("/api/v1/parcels", String.class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
  }

  @Test
  void parcelEndpointShouldReturnSeededParcelsWithValidJwt() {
    HttpHeaders headers = new HttpHeaders();
    headers.setBearerAuth(JwtTestTokens.create());

    ResponseEntity<ParcelDTO[]> response =
        restTemplate.exchange(
            "/api/v1/parcels", HttpMethod.GET, new HttpEntity<>(headers), ParcelDTO[].class);

    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isNotNull();
    assertThat(response.getBody()).hasSizeGreaterThanOrEqualTo(3);
    assertThat(response.getBody()[0].getBoundary()).isNotNull();
    assertThat(response.getBody()[0].getBoundary().getType().getValue()).isEqualTo("Polygon");
  }

  @Test
  void repositoryShouldPersistAndReloadPolygonGeometry() {
    UUID parcelId = UUID.randomUUID();
    Instant createdAt = Instant.parse("2026-01-15T10:00:00Z");
    Parcel parcel =
        Parcel.builder()
            .id(new ParcelId(parcelId))
            .name(new ParcelName("Parcelle Test PostGIS"))
            .cropType(CropType.MAIZE)
            .status(ParcelStatus.ACTIVE)
            .areaHectares(new BigDecimal("12.5"))
            .perimeterM(new BigDecimal("1420.00"))
            .soilType(SoilType.FERRALSOL)
            .farmId(new FarmId(JwtTestTokens.FARM_ONE_ID))
            .boundary(square())
            .createdAt(createdAt)
            .build();

    parcelRepository.save(parcel);
    entityManager.clear();

    Parcel reloaded = parcelRepository.loadParcel(new ParcelId(parcelId)).orElseThrow();
    assertThat(reloaded.getName().getValue()).isEqualTo("Parcelle Test PostGIS");
    assertThat(reloaded.getBoundary()).isNotNull();
    assertThat(reloaded.getBoundary().getSRID()).isEqualTo(4326);
    assertThat(reloaded.getBoundary().getArea()).isGreaterThan(0.0);
  }

  @Test
  void softDeleteShouldHideParcelFromQueries() {
    UUID parcelId = UUID.randomUUID();
    Parcel parcel =
        Parcel.builder()
            .id(new ParcelId(parcelId))
            .name(new ParcelName("Parcelle éphémère"))
            .cropType(CropType.CASSAVA)
            .status(ParcelStatus.ACTIVE)
            .areaHectares(new BigDecimal("4.0"))
            .farmId(new FarmId(JwtTestTokens.FARM_ONE_ID))
            .boundary(square())
            .createdAt(Instant.now())
            .build();

    parcelRepository.save(parcel);
    entityManager.clear();

    Parcel reloaded = parcelRepository.loadParcel(new ParcelId(parcelId)).orElseThrow();
    reloaded.markAsDeleted();
    parcelRepository.save(reloaded);
    entityManager.clear();

    assertThat(parcelRepository.loadParcel(new ParcelId(parcelId))).isEmpty();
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
