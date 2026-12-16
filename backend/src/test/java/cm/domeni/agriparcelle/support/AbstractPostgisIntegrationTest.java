package cm.domeni.agriparcelle.support;

import static org.assertj.core.api.Assertions.assertThat;

import cm.domeni.generated.agriparcelle.dto.AuthTokensDTO;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public abstract class AbstractPostgisIntegrationTest {

  @DynamicPropertySource
  static void containerProperties(DynamicPropertyRegistry registry) {
    var postgis = PostgisContainer.INSTANCE;
    registry.add("spring.datasource.url", postgis::getJdbcUrl);
    registry.add("spring.datasource.username", postgis::getUsername);
    registry.add("spring.datasource.password", postgis::getPassword);
    registry.add("spring.datasource.driver-class-name", postgis::getDriverClassName);

    var redis = RedisContainer.INSTANCE;
    registry.add("spring.data.redis.host", redis::getHost);
    registry.add("spring.data.redis.port", () -> redis.getMappedPort(6379));

    registry.add("agriparcelle.storage.enabled", () -> "true");
    registry.add("agriparcelle.storage.endpoint", MinioContainer::endpoint);
    registry.add("agriparcelle.storage.region", () -> "us-east-1");
    registry.add("agriparcelle.storage.access-key", () -> MinioContainer.ACCESS_KEY);
    registry.add("agriparcelle.storage.secret-key", () -> MinioContainer.SECRET_KEY);
    registry.add("agriparcelle.storage.bucket", () -> MinioContainer.BUCKET);
  }

  @Autowired protected TestRestTemplate restTemplate;

  @BeforeEach
  void configurePatchSupport() {
    restTemplate.getRestTemplate().setRequestFactory(new JdkClientHttpRequestFactory());
  }

  protected AuthTokensDTO login(String email, String password) {
    ResponseEntity<AuthTokensDTO> response =
        post(
            "/api/v1/auth/login",
            Map.of("email", email, "password", password),
            null,
            AuthTokensDTO.class);
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    AuthTokensDTO body = response.getBody();
    assertThat(body).isNotNull();
    return body;
  }

  protected String loginAccessToken(String email) {
    return login(email, JwtTestTokens.DEMO_PASSWORD).getAccessToken();
  }

  protected <T> ResponseEntity<T> get(String url, @Nullable String token, Class<T> responseType) {
    return restTemplate.exchange(
        url, HttpMethod.GET, new HttpEntity<>(headers(token)), responseType);
  }

  protected <T> ResponseEntity<T> post(
      String url, @Nullable Object body, @Nullable String token, Class<T> responseType) {
    return post(url, body, token, Map.of(), responseType);
  }

  protected <T> ResponseEntity<T> post(
      String url,
      @Nullable Object body,
      @Nullable String token,
      Map<String, String> extraHeaders,
      Class<T> responseType) {
    return restTemplate.exchange(
        url,
        HttpMethod.POST,
        new HttpEntity<>(body, jsonHeaders(token, extraHeaders)),
        responseType);
  }

  protected <T> ResponseEntity<T> put(
      String url, @Nullable Object body, @Nullable String token, Class<T> responseType) {
    return restTemplate.exchange(
        url, HttpMethod.PUT, new HttpEntity<>(body, jsonHeaders(token, Map.of())), responseType);
  }

  protected <T> ResponseEntity<T> patch(
      String url, @Nullable Object body, @Nullable String token, Class<T> responseType) {
    return patch(url, body, token, Map.of(), responseType);
  }

  protected <T> ResponseEntity<T> patch(
      String url,
      @Nullable Object body,
      @Nullable String token,
      Map<String, String> extraHeaders,
      Class<T> responseType) {
    return restTemplate.exchange(
        url,
        HttpMethod.PATCH,
        new HttpEntity<>(body, jsonHeaders(token, extraHeaders)),
        responseType);
  }

  protected ResponseEntity<Void> delete(String url, @Nullable String token) {
    return delete(url, token, Map.of());
  }

  protected ResponseEntity<Void> delete(
      String url, @Nullable String token, Map<String, String> extraHeaders) {
    return restTemplate.exchange(
        url, HttpMethod.DELETE, new HttpEntity<>(headers(token, extraHeaders)), Void.class);
  }

  protected <T> ResponseEntity<T> deleteForEntity(
      String url, @Nullable String token, Class<T> responseType) {
    return restTemplate.exchange(
        url, HttpMethod.DELETE, new HttpEntity<>(headers(token)), responseType);
  }

  protected <T> ResponseEntity<T> postMultipart(
      String url,
      String filename,
      String partContentType,
      byte[] fileBytes,
      Map<String, String> formFields,
      @Nullable String token,
      Map<String, String> extraHeaders,
      Class<T> responseType) {
    MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
    HttpHeaders fileHeaders = new HttpHeaders();
    fileHeaders.setContentType(MediaType.parseMediaType(partContentType));
    ByteArrayResource fileResource =
        new ByteArrayResource(fileBytes) {
          @Override
          public String getFilename() {
            return filename;
          }
        };
    body.add("file", new HttpEntity<>(fileResource, fileHeaders));
    formFields.forEach(body::add);

    HttpHeaders requestHeaders = headers(token, extraHeaders);
    requestHeaders.setContentType(MediaType.MULTIPART_FORM_DATA);
    return restTemplate.exchange(
        url, HttpMethod.POST, new HttpEntity<>(body, requestHeaders), responseType);
  }

  private HttpHeaders headers(@Nullable String token) {
    return headers(token, Map.of());
  }

  private HttpHeaders headers(@Nullable String token, Map<String, String> extraHeaders) {
    HttpHeaders headers = new HttpHeaders();
    if (token != null) {
      headers.setBearerAuth(token);
    }
    extraHeaders.forEach(headers::add);
    return headers;
  }

  private HttpHeaders jsonHeaders(@Nullable String token, Map<String, String> extraHeaders) {
    HttpHeaders headers = headers(token, extraHeaders);
    headers.setContentType(MediaType.APPLICATION_JSON);
    return headers;
  }
}
