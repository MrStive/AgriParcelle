package cm.domeni.agriparcelle.api;

import static org.assertj.core.api.Assertions.assertThat;

import cm.domeni.agriparcelle.api.filter.TraceIdFilter;
import cm.domeni.agriparcelle.support.AbstractPostgisIntegrationTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.actuate.observability.AutoConfigureObservability;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

@AutoConfigureObservability
class ObservabilityAndDocsIntegrationTest extends AbstractPostgisIntegrationTest {

  @Autowired private ObjectMapper objectMapper;

  @Test
  void prometheusEndpointShouldExposeHttpAndJvmMetrics() {
    String requestId = UUID.randomUUID().toString();
    HttpHeaders requestHeaders = new HttpHeaders();
    requestHeaders.set(TraceIdFilter.REQUEST_ID_HEADER, requestId);

    ResponseEntity<String> health =
        restTemplate.exchange(
            "/api/v1/health", HttpMethod.GET, new HttpEntity<>(requestHeaders), String.class);
    assertThat(health.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(health.getHeaders().getFirst(TraceIdFilter.REQUEST_ID_HEADER)).isEqualTo(requestId);

    ResponseEntity<String> metrics = get("/actuator/prometheus", null, String.class);
    assertThat(metrics.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(metrics.getBody())
        .contains("http_server_requests_seconds")
        .contains("jvm_memory_used_bytes")
        .contains("agriparcelle-backend");
  }

  @Test
  void swaggerUiAndOpenApiDocsShouldBeAccessibleAndDescribeKeyEndpoints() throws Exception {
    ResponseEntity<String> swaggerRedirect = get("/swagger-ui.html", null, String.class);
    if (swaggerRedirect.getStatusCode().is3xxRedirection()) {
      assertThat(swaggerRedirect.getHeaders().getFirst(HttpHeaders.LOCATION))
          .contains("/swagger-ui/index.html");
      ResponseEntity<String> swaggerIndex = get("/swagger-ui/index.html", null, String.class);
      assertThat(swaggerIndex.getStatusCode()).isEqualTo(HttpStatus.OK);
      assertThat(swaggerIndex.getBody()).contains("Swagger UI");
    } else {
      assertThat(swaggerRedirect.getStatusCode()).isEqualTo(HttpStatus.OK);
      assertThat(swaggerRedirect.getBody()).contains("Swagger UI");
    }

    ResponseEntity<String> openApi = get("/v3/api-docs", null, String.class);
    assertThat(openApi.getStatusCode()).isEqualTo(HttpStatus.OK);
    JsonNode root = objectMapper.readTree(openApi.getBody());
    assertThat(root.get("info").get("title").asText()).isEqualTo("AgriParcelle API");
    Map<String, JsonNode> paths = new java.util.HashMap<>();
    root.get("paths").fields().forEachRemaining(e -> paths.put(e.getKey(), e.getValue()));
    assertThat(paths.keySet())
        .contains(
            "/api/v1/farms",
            "/api/v1/farms/{farmId}/parcels",
            "/api/v1/crops",
            "/api/v1/cycles/{cycleId}/yield",
            "/api/v1/farms/{farmId}/exports");
  }
}
