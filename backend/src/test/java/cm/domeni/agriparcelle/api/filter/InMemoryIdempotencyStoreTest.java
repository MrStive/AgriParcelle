package cm.domeni.agriparcelle.api.filter;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class InMemoryIdempotencyStoreTest {

  private static final class MutableClock extends Clock {
    private Instant instant;

    private MutableClock(Instant initial) {
      this.instant = initial;
    }

    void advance(Duration duration) {
      this.instant = this.instant.plus(duration);
    }

    @Override
    public ZoneId getZone() {
      return ZoneId.of("UTC");
    }

    @Override
    public Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return instant;
    }
  }

  @Test
  void shouldStoreRetrieveAndExpireEntriesByTtl() {
    MutableClock clock = new MutableClock(Instant.parse("2026-04-01T10:00:00Z"));
    InMemoryIdempotencyStore store = new InMemoryIdempotencyStore(clock);

    assertThat(store.get("k1")).isNull();

    store.put("k1", "{\"status\":201}", Duration.ofMinutes(5));
    assertThat(store.get("k1")).isEqualTo("{\"status\":201}");

    clock.advance(Duration.ofMinutes(5));
    assertThat(store.get("k1")).isNull();
  }

  @Test
  void shouldRejectConcurrentLockUntilReleasedOrExpired() {
    MutableClock clock = new MutableClock(Instant.parse("2026-04-01T10:00:00Z"));
    InMemoryIdempotencyStore store = new InMemoryIdempotencyStore(clock);

    assertThat(store.tryAcquireLock("lock:1", Duration.ofSeconds(30))).isTrue();
    assertThat(store.tryAcquireLock("lock:1", Duration.ofSeconds(30))).isFalse();

    store.releaseLock("lock:1");
    assertThat(store.tryAcquireLock("lock:1", Duration.ofSeconds(30))).isTrue();

    clock.advance(Duration.ofSeconds(30));
    assertThat(store.tryAcquireLock("lock:1", Duration.ofSeconds(30))).isTrue();
  }

  @Test
  void shouldReplaySuccessfulResponseThroughFilterWithoutRedis() throws Exception {
    InMemoryIdempotencyStore store = new InMemoryIdempotencyStore();
    ObjectMapper objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    IdempotencyFilter filter = new IdempotencyFilter(store, objectMapper);

    UUID key = UUID.randomUUID();
    AtomicInteger executions = new AtomicInteger(0);
    FilterChain chain =
        (req, res) -> {
          executions.incrementAndGet();
          HttpServletResponse httpRes = (HttpServletResponse) res;
          httpRes.setStatus(201);
          httpRes.setContentType(MediaType.APPLICATION_JSON_VALUE);
          httpRes.getOutputStream().write("{\"id\":\"abc\"}".getBytes(StandardCharsets.UTF_8));
        };

    MockHttpServletRequest firstReq = new MockHttpServletRequest("POST", "/api/v1/farms");
    firstReq.addHeader(IdempotencyFilter.IDEMPOTENCY_HEADER, key.toString());
    MockHttpServletResponse firstRes = new MockHttpServletResponse();
    filter.doFilter(firstReq, firstRes, chain);

    assertThat(firstRes.getStatus()).isEqualTo(201);
    assertThat(firstRes.getHeader(IdempotencyFilter.REPLAYED_HEADER)).isNull();
    assertThat(executions.get()).isEqualTo(1);

    MockHttpServletRequest retryReq = new MockHttpServletRequest("POST", "/api/v1/farms");
    retryReq.addHeader(IdempotencyFilter.IDEMPOTENCY_HEADER, key.toString());
    MockHttpServletResponse retryRes = new MockHttpServletResponse();
    filter.doFilter(retryReq, retryRes, chain);

    assertThat(retryRes.getStatus()).isEqualTo(201);
    assertThat(retryRes.getHeader(IdempotencyFilter.REPLAYED_HEADER)).isEqualTo("true");
    assertThat(retryRes.getContentAsString()).isEqualTo("{\"id\":\"abc\"}");
    assertThat(executions.get()).isEqualTo(1);
  }
}
