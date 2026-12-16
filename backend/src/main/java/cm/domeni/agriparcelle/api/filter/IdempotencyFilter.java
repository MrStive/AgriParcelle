package cm.domeni.agriparcelle.api.filter;

import cm.domeni.agriparcelle.api.error.ApiError;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

/**
 * Enforces idempotent mutations for offline synchronisation. A client supplies a UUID v4 in the
 * {@code X-Idempotency-Key} header; the first successful response is cached in Redis and replayed
 * for every retry using the same key, scoped to the authenticated principal and request target.
 */
@Component
@Order(0)
@RequiredArgsConstructor
public class IdempotencyFilter extends OncePerRequestFilter {
  public static final String IDEMPOTENCY_HEADER = "X-Idempotency-Key";
  public static final String REPLAYED_HEADER = "X-Idempotency-Replayed";
  public static final String INVALID_KEY_CODE = "AGRIPARCELLE-400-IDEMPOTENCY";
  public static final String IN_PROGRESS_CODE = "AGRIPARCELLE-409-IDEMPOTENCY";

  private static final Logger LOGGER = LoggerFactory.getLogger(IdempotencyFilter.class);
  private static final String CACHE_PREFIX = "agriparcelle:idempotency:";
  private static final Duration CACHE_TTL = Duration.ofHours(24);
  private static final Duration LOCK_TTL = Duration.ofSeconds(30);
  private static final Set<String> MUTATING_METHODS = Set.of("POST", "PATCH", "PUT", "DELETE");
  private static final Pattern UUID_V4_PATTERN =
      Pattern.compile(
          "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-4[0-9a-fA-F]{3}-[89abAB][0-9a-fA-F]{3}-[0-9a-fA-F]{12}$");

  private final StringRedisTemplate redisTemplate;
  private final ObjectMapper objectMapper;

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    if (!isIdempotentCandidate(request)) {
      filterChain.doFilter(request, response);
      return;
    }

    String rawKey = request.getHeader(IDEMPOTENCY_HEADER);
    if (rawKey == null) {
      filterChain.doFilter(request, response);
      return;
    }

    String idempotencyKey = rawKey.trim().toLowerCase(Locale.ROOT);
    if (!isUuidV4(idempotencyKey)) {
      writeError(
          request,
          response,
          HttpStatus.BAD_REQUEST,
          INVALID_KEY_CODE,
          "X-Idempotency-Key must be a UUID v4");
      return;
    }

    String cacheKey = cacheKey(request, idempotencyKey);
    if (replayCachedResponse(response, cacheKey)) {
      return;
    }

    String lockKey = cacheKey + ":lock";
    Boolean acquired = redisTemplate.opsForValue().setIfAbsent(lockKey, "1", LOCK_TTL);
    if (!Boolean.TRUE.equals(acquired)) {
      if (replayCachedResponse(response, cacheKey)) {
        return;
      }
      writeError(
          request,
          response,
          HttpStatus.CONFLICT,
          IN_PROGRESS_CODE,
          "a request with this idempotency key is already in progress");
      return;
    }

    try {
      ContentCachingResponseWrapper wrappedResponse = new ContentCachingResponseWrapper(response);
      filterChain.doFilter(request, wrappedResponse);
      int status = wrappedResponse.getStatus();
      byte[] body = wrappedResponse.getContentAsByteArray();
      if (status >= 200 && status < 300) {
        cacheResponse(cacheKey, status, wrappedResponse.getContentType(), body);
      }
      wrappedResponse.copyBodyToResponse();
    } finally {
      redisTemplate.delete(lockKey);
    }
  }

  private boolean isIdempotentCandidate(HttpServletRequest request) {
    if (!MUTATING_METHODS.contains(request.getMethod())) {
      return false;
    }
    String path = request.getRequestURI();
    return path.startsWith("/api/v1/") && !path.startsWith("/api/v1/auth/");
  }

  private boolean isUuidV4(String value) {
    if (!UUID_V4_PATTERN.matcher(value).matches()) {
      return false;
    }
    UUID parsed = UUID.fromString(value);
    return parsed.version() == 4 && parsed.variant() == 2;
  }

  private String cacheKey(HttpServletRequest request, String idempotencyKey) {
    Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
    String principal =
        authentication == null || authentication.getName() == null
            ? "anonymous"
            : authentication.getName();
    String scope = principal + "|" + request.getMethod() + "|" + request.getRequestURI();
    return CACHE_PREFIX + sha256(scope) + ":" + idempotencyKey;
  }

  private String sha256(String value) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 is not available", exception);
    }
  }

  private boolean replayCachedResponse(HttpServletResponse response, String cacheKey)
      throws IOException {
    String cached = redisTemplate.opsForValue().get(cacheKey);
    if (cached == null || cached.isBlank()) {
      return false;
    }
    CachedResponse entry = objectMapper.readValue(cached, CachedResponse.class);
    response.setStatus(entry.status());
    response.setHeader(REPLAYED_HEADER, "true");
    if (entry.contentType() != null && !entry.contentType().isBlank()) {
      response.setContentType(entry.contentType());
    }
    String body = entry.body() == null ? "" : entry.body();
    byte[] bodyBytes = body.getBytes(StandardCharsets.UTF_8);
    if (bodyBytes.length > 0) {
      response.setContentLength(bodyBytes.length);
      response.getOutputStream().write(bodyBytes);
    }
    response.flushBuffer();
    return true;
  }

  private void cacheResponse(
      String cacheKey, int status, @Nullable String contentType, byte[] body) {
    try {
      String payload =
          objectMapper.writeValueAsString(
              new CachedResponse(status, contentType, new String(body, StandardCharsets.UTF_8)));
      redisTemplate.opsForValue().set(cacheKey, payload, CACHE_TTL);
    } catch (JsonProcessingException exception) {
      LOGGER.warn("Unable to cache idempotent response for {}", cacheKey, exception);
    }
  }

  private void writeError(
      HttpServletRequest request,
      HttpServletResponse response,
      HttpStatus status,
      String code,
      String message)
      throws IOException {
    ApiError error =
        new ApiError(
            code, message, Instant.now(), request.getRequestURI(), resolveTraceId(request), null);
    response.setStatus(status.value());
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
    objectMapper.writeValue(response.getOutputStream(), error);
  }

  private String resolveTraceId(HttpServletRequest request) {
    return Optional.ofNullable(MDC.get(TraceIdFilter.TRACE_ID))
        .filter(value -> !value.isBlank())
        .orElseGet(
            () ->
                Optional.ofNullable(request.getHeader(TraceIdFilter.REQUEST_ID_HEADER))
                    .filter(value -> !value.isBlank())
                    .orElseGet(() -> UUID.randomUUID().toString()));
  }

  public record CachedResponse(int status, @Nullable String contentType, @Nullable String body) {}
}
