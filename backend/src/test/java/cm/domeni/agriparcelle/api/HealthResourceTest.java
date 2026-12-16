package cm.domeni.agriparcelle.api;

import static io.restassured.module.mockmvc.RestAssuredMockMvc.given;
import static org.hamcrest.Matchers.is;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

@ExtendWith(MockitoExtension.class)
class HealthResourceTest {
  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-01-15T10:00:00Z"), ZoneOffset.UTC);

  @Mock private JdbcTemplate jdbcTemplate;

  @Test
  void healthCheckWhenDatabaseIsUpShouldReturnUp() {
    when(jdbcTemplate.queryForObject("SELECT 1", Integer.class)).thenReturn(1);

    // spotless:off
    given()
        .standaloneSetup(new HealthResource(jdbcTemplate, CLOCK, "0.1.0"))
        .when()
        .get("/api/v1/health")
        .then()
        .statusCode(200)
        .body("status", is("UP"))
        .body("service", is("agriparcelle-backend"))
        .body("version", is("0.1.0"))
        .body("timestamp", org.hamcrest.Matchers.notNullValue());
    // spotless:on
  }

  @Test
  void healthCheckWhenDatabaseIsDownShouldReturnServiceUnavailable() {
    when(jdbcTemplate.queryForObject("SELECT 1", Integer.class))
        .thenThrow(new DataAccessResourceFailureException("database down"));

    // spotless:off
    given()
        .standaloneSetup(new HealthResource(jdbcTemplate, CLOCK, "0.1.0"))
        .when()
        .get("/api/v1/health")
        .then()
        .statusCode(503)
        .body("status", is("DOWN"));
    // spotless:on
  }
}
