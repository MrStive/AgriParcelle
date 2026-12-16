package cm.domeni.agriparcelle.api.filter;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.LoggingEvent;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import net.logstash.logback.encoder.LogstashEncoder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class MdcUserFilterTest {

  private final MdcUserFilter filter = new MdcUserFilter();
  private final ObjectMapper objectMapper = new ObjectMapper();

  @AfterEach
  void clearContexts() {
    SecurityContextHolder.clearContext();
    MDC.clear();
  }

  @Test
  void shouldPopulateAndClearUserIdInMdcForAuthenticatedAndAnonymousRequests() throws Exception {
    SecurityContextHolder.getContext()
        .setAuthentication(new TestingAuthenticationToken("user-123", "n/a", "ROLE_EXPLOITANT"));
    SecurityContextHolder.getContext().getAuthentication().setAuthenticated(true);

    AtomicReference<String> capturedUserId = new AtomicReference<>();
    FilterChain chain = (req, res) -> capturedUserId.set(MDC.get(MdcUserFilter.USER_ID));

    filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), chain);

    assertThat(capturedUserId.get()).isEqualTo("user-123");
    assertThat(MDC.get(MdcUserFilter.USER_ID)).isNull();

    SecurityContextHolder.clearContext();
    filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), chain);
    assertThat(capturedUserId.get()).isEqualTo(MdcUserFilter.ANONYMOUS_USER);
    assertThat(MDC.get(MdcUserFilter.USER_ID)).isNull();
  }

  @Test
  void logstashEncoderShouldSerializeStructuredJsonWithRequestIdAndUserId() throws Exception {
    LoggerContext context = (LoggerContext) LoggerFactory.getILoggerFactory();
    LogstashEncoder encoder = new LogstashEncoder();
    encoder.setContext(context);
    encoder.setCustomFields("{\"service\":\"agriparcelle-backend\"}");
    encoder.setIncludeMdcKeyNames(List.of("request_id", "user_id"));
    encoder.start();

    MDC.put("request_id", "req-e2e-42");
    MDC.put("user_id", "a1000000-0000-4000-8000-000000000001");
    Logger logger = context.getLogger("cm.domeni.agriparcelle.AuditLogger");
    LoggingEvent event =
        new LoggingEvent(
            Logger.FQCN, logger, Level.INFO, "Parcel synchronized", null, new Object[0]);

    byte[] encoded = encoder.encode(event);
    encoder.stop();

    JsonNode json = objectMapper.readTree(new String(encoded, StandardCharsets.UTF_8));
    assertThat(json.get("service").asText()).isEqualTo("agriparcelle-backend");
    assertThat(json.get("request_id").asText()).isEqualTo("req-e2e-42");
    assertThat(json.get("user_id").asText()).isEqualTo("a1000000-0000-4000-8000-000000000001");
    assertThat(json.get("message").asText()).isEqualTo("Parcel synchronized");
  }
}
