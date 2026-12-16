package cm.domeni.agriparcelle.api;

import cm.domeni.generated.agriparcelle.api.HealthApi;
import cm.domeni.generated.agriparcelle.dto.HealthStatusDTO;
import java.time.Clock;
import java.time.LocalDateTime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class HealthResource implements HealthApi {
  private static final String SERVICE_NAME = "agriparcelle-backend";

  private final JdbcTemplate jdbcTemplate;
  private final Clock clock;
  private final String version;

  public HealthResource(
      JdbcTemplate jdbcTemplate,
      Clock clock,
      @Value("${info.app.version:0.1.0-SNAPSHOT}") String version) {
    this.jdbcTemplate = jdbcTemplate;
    this.clock = clock;
    this.version = version;
  }

  @Override
  public ResponseEntity<HealthStatusDTO> healthCheck() {
    boolean databaseUp = isDatabaseUp();
    HealthStatusDTO status =
        new HealthStatusDTO()
            .status(databaseUp ? "UP" : "DOWN")
            .service(SERVICE_NAME)
            .version(version)
            .timestamp(LocalDateTime.now(clock));

    return databaseUp
        ? ResponseEntity.ok(status)
        : ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(status);
  }

  private boolean isDatabaseUp() {
    try {
      Integer result = jdbcTemplate.queryForObject("SELECT 1", Integer.class);
      return result != null && result == 1;
    } catch (DataAccessException exception) {
      return false;
    }
  }
}
