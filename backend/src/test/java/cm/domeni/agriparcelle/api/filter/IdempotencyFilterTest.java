package cm.domeni.agriparcelle.api.filter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

@ExtendWith(MockitoExtension.class)
class IdempotencyFilterTest {

  @Mock private StringRedisTemplate redisTemplate;
  @Mock private ValueOperations<String, String> valueOperations;

  private ObjectMapper objectMapper;
  private IdempotencyFilter filter;

  @BeforeEach
  void setUp() {
    objectMapper = new ObjectMapper().registerModule(new JavaTimeModule());
    lenient().when(redisTemplate.opsForValue()).thenReturn(valueOperations);
    filter = new IdempotencyFilter(new RedisIdempotencyStore(redisTemplate), objectMapper);
  }

  @Test
  void shouldBypassNonMutatingAndAuthAndMissingHeaderRequests() throws Exception {
    MockHttpServletRequest getRequest = new MockHttpServletRequest("GET", "/api/v1/parcels");
    getRequest.addHeader(IdempotencyFilter.IDEMPOTENCY_HEADER, UUID.randomUUID().toString());
    FilterChain chain1 = (req, res) -> ((HttpServletResponse) res).setStatus(200);
    filter.doFilter(getRequest, new MockHttpServletResponse(), chain1);

    MockHttpServletRequest authPost = new MockHttpServletRequest("POST", "/api/v1/auth/login");
    authPost.addHeader(IdempotencyFilter.IDEMPOTENCY_HEADER, UUID.randomUUID().toString());
    filter.doFilter(authPost, new MockHttpServletResponse(), chain1);

    MockHttpServletRequest postWithoutHeader =
        new MockHttpServletRequest("POST", "/api/v1/parcels");
    filter.doFilter(postWithoutHeader, new MockHttpServletResponse(), chain1);

    verifyNoInteractions(redisTemplate);
  }

  @Test
  void shouldRejectNonUuidV4HeaderWith400() throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/parcels");
    request.addHeader(IdempotencyFilter.IDEMPOTENCY_HEADER, "6ba7b810-9dad-11d1-80b4-00c04fd430c8");
    MockHttpServletResponse response = new MockHttpServletResponse();

    filter.doFilter(request, response, (req, res) -> {});

    assertThat(response.getStatus()).isEqualTo(400);
    assertThat(response.getContentAsString()).contains(IdempotencyFilter.INVALID_KEY_CODE);
    verifyNoInteractions(redisTemplate);
  }

  @Test
  void shouldRejectConcurrentRequestInProgressWith409() throws Exception {
    UUID key = UUID.randomUUID();
    MockHttpServletRequest request =
        new MockHttpServletRequest("POST", "/api/v1/farms/" + UUID.randomUUID() + "/parcels");
    request.addHeader(IdempotencyFilter.IDEMPOTENCY_HEADER, key.toString());
    MockHttpServletResponse response = new MockHttpServletResponse();

    given(valueOperations.get(anyString())).willReturn(null);
    given(valueOperations.setIfAbsent(anyString(), eq("1"), any(Duration.class))).willReturn(false);

    filter.doFilter(request, response, (req, res) -> {});

    assertThat(response.getStatus()).isEqualTo(409);
    assertThat(response.getContentAsString()).contains(IdempotencyFilter.IN_PROGRESS_CODE);
  }

  @Test
  void shouldCache2xxResponseAndReplayWithHeader() throws Exception {
    UUID key = UUID.randomUUID();
    MockHttpServletRequest request =
        new MockHttpServletRequest("POST", "/api/v1/farms/" + UUID.randomUUID() + "/parcels");
    request.addHeader(IdempotencyFilter.IDEMPOTENCY_HEADER, key.toString().toUpperCase());
    MockHttpServletResponse firstResponse = new MockHttpServletResponse();

    given(valueOperations.get(anyString())).willReturn(null);
    given(valueOperations.setIfAbsent(anyString(), eq("1"), any(Duration.class))).willReturn(true);

    FilterChain successChain =
        (req, res) -> {
          HttpServletResponse httpRes = (HttpServletResponse) res;
          httpRes.setStatus(201);
          httpRes.setContentType(MediaType.APPLICATION_JSON_VALUE);
          httpRes.getOutputStream().write("{\"newId\":\"123\"}".getBytes(StandardCharsets.UTF_8));
        };

    filter.doFilter(request, firstResponse, successChain);

    assertThat(firstResponse.getStatus()).isEqualTo(201);
    assertThat(firstResponse.getContentAsString()).isEqualTo("{\"newId\":\"123\"}");
    assertThat(firstResponse.getHeader(IdempotencyFilter.REPLAYED_HEADER)).isNull();
    then(valueOperations)
        .should()
        .set(
            org.mockito.ArgumentMatchers.endsWith(":" + key),
            org.mockito.ArgumentMatchers.contains("{\"status\":201"),
            any(Duration.class));
    then(redisTemplate).should().delete(org.mockito.ArgumentMatchers.endsWith(":lock"));

    String cachedJson =
        objectMapper.writeValueAsString(
            new IdempotencyFilter.CachedResponse(
                201, MediaType.APPLICATION_JSON_VALUE, "{\"newId\":\"123\"}"));
    given(valueOperations.get(anyString())).willReturn(cachedJson);

    MockHttpServletResponse replayResponse = new MockHttpServletResponse();
    filter.doFilter(request, replayResponse, (req, res) -> {});

    assertThat(replayResponse.getStatus()).isEqualTo(201);
    assertThat(replayResponse.getHeader(IdempotencyFilter.REPLAYED_HEADER)).isEqualTo("true");
    assertThat(replayResponse.getContentAsString()).isEqualTo("{\"newId\":\"123\"}");
  }

  @Test
  void shouldReplayEmpty204ResponseWithoutWritingBody() throws Exception {
    UUID key = UUID.randomUUID();
    MockHttpServletRequest request =
        new MockHttpServletRequest("DELETE", "/api/v1/parcels/" + UUID.randomUUID());
    request.addHeader(IdempotencyFilter.IDEMPOTENCY_HEADER, key.toString());
    String cachedJson =
        objectMapper.writeValueAsString(new IdempotencyFilter.CachedResponse(204, null, ""));
    given(valueOperations.get(anyString())).willReturn(cachedJson);

    MockHttpServletResponse replayResponse = new MockHttpServletResponse();
    filter.doFilter(request, replayResponse, (req, res) -> {});

    assertThat(replayResponse.getStatus()).isEqualTo(204);
    assertThat(replayResponse.getHeader(IdempotencyFilter.REPLAYED_HEADER)).isEqualTo("true");
    assertThat(replayResponse.getContentAsByteArray()).isEmpty();
  }

  @Test
  void shouldNotCacheNon2xxResponsesAndStillReleaseLock() throws Exception {
    UUID key = UUID.randomUUID();
    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/parcels");
    request.addHeader(IdempotencyFilter.IDEMPOTENCY_HEADER, key.toString());
    MockHttpServletResponse response = new MockHttpServletResponse();

    given(valueOperations.get(anyString())).willReturn(null);
    given(valueOperations.setIfAbsent(anyString(), eq("1"), any(Duration.class))).willReturn(true);

    FilterChain errorChain =
        (req, res) -> {
          HttpServletResponse httpRes = (HttpServletResponse) res;
          httpRes.setStatus(422);
          httpRes.getOutputStream().write("{\"code\":\"422\"}".getBytes(StandardCharsets.UTF_8));
        };

    filter.doFilter(request, response, errorChain);

    assertThat(response.getStatus()).isEqualTo(422);
    then(valueOperations).should(never()).set(anyString(), anyString(), any(Duration.class));
    then(redisTemplate).should().delete(org.mockito.ArgumentMatchers.endsWith(":lock"));
  }
}
