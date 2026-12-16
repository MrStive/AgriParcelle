package cm.domeni.agriparcelle.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import cm.domeni.agriparcelle.config.JwtSecurityProperties;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.user.User;
import cm.domeni.agriparcelle.domain.user.UserEmail;
import cm.domeni.agriparcelle.domain.user.UserId;
import cm.domeni.agriparcelle.domain.user.UserRole;
import java.time.Duration;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

class JwtTokenIssuerTest {

  private static JwtSecurityProperties newProperties() {
    return new JwtSecurityProperties(
        "http://localhost:8080/realms/agriparcelle",
        "agriparcelle-api",
        new ClassPathResource("security/jwt-public.pem"),
        new ClassPathResource("security/jwt-signing-private.pem"),
        null,
        true,
        Duration.ofMinutes(15),
        Duration.ofDays(7),
        16,
        32,
        1,
        4096,
        3);
  }

  private static JwtSecurityProperties newHmacProperties(
      @Nullable Resource publicKey, @Nullable Resource privateKey, @Nullable String secret) {
    return new JwtSecurityProperties(
        "https://agriparcelle-api.onrender.com",
        "agriparcelle-api",
        publicKey,
        privateKey,
        secret,
        false,
        Duration.ofMinutes(15),
        Duration.ofDays(7),
        16,
        32,
        1,
        4096,
        3);
  }

  @Test
  void issuedAccessTokenShouldCarryIdentityAndRoleClaims() throws Exception {
    JwtTokenIssuer issuer = new JwtTokenIssuer(newProperties());
    UUID userId = UUID.randomUUID();
    UUID farmId = UUID.randomUUID();
    User user =
        User.builder()
            .id(new UserId(userId))
            .email(new UserEmail("agronome@agriparcelle.cm"))
            .role(UserRole.AGRONOME)
            .farmId(new FarmId(farmId))
            .passwordHash("hash")
            .build();

    String token = issuer.issueAccessToken(user);

    JwtDecoder decoder = newProperties().buildDecoder();
    Jwt jwt = decoder.decode(token);

    assertThat(jwt.getSubject()).isEqualTo(userId.toString());
    assertThat(jwt.getIssuer().toString()).isEqualTo("http://localhost:8080/realms/agriparcelle");
    assertThat(jwt.getAudience()).contains("agriparcelle-api");
    assertThat(jwt.getClaimAsString("role")).isEqualTo("AGRONOME");
    assertThat(jwt.getClaimAsString("farm_id")).isEqualTo(farmId.toString());
    assertThat(jwt.getClaimAsString("email")).isEqualTo("agronome@agriparcelle.cm");
    assertThat(jwt.getIssuedAt()).isNotNull();
    assertThat(jwt.getExpiresAt()).isNotNull();
    Duration lifetime = Duration.between(jwt.getIssuedAt(), jwt.getExpiresAt());
    assertThat(lifetime).isEqualTo(Duration.ofMinutes(15));
    assertThat(issuer.accessTokenTtlSeconds()).isEqualTo(900L);
  }

  @Test
  void issuedTokenShouldOmitFarmClaimWhenUserHasNoFarm() throws Exception {
    JwtTokenIssuer issuer = new JwtTokenIssuer(newProperties());
    User user =
        User.builder()
            .id(new UserId(UUID.randomUUID()))
            .email(new UserEmail("admin@agriparcelle.cm"))
            .role(UserRole.ADMIN)
            .passwordHash("hash")
            .build();

    Jwt jwt = newProperties().buildDecoder().decode(issuer.issueAccessToken(user));

    assertThat(jwt.getClaimAsString("role")).isEqualTo("ADMIN");
    assertThat(jwt.getClaimAsString("farm_id")).isNull();
  }

  @Test
  void shouldSupportHs256SecretFallbackWhenPemResourcesAreMissingOrBlank() throws Exception {
    JwtSecurityProperties properties =
        newHmacProperties(
            new ClassPathResource(""), new ClassPathResource(""), "render-generated-secret-value");
    JwtTokenIssuer issuer = new JwtTokenIssuer(properties);
    UUID userId = UUID.randomUUID();
    UUID farmId = UUID.randomUUID();
    User user =
        User.builder()
            .id(new UserId(userId))
            .email(new UserEmail("exploitant@agriparcelle.cm"))
            .role(UserRole.EXPLOITANT)
            .farmId(new FarmId(farmId))
            .passwordHash("hash")
            .build();

    String token = issuer.issueAccessToken(user);
    Jwt decoded = properties.buildDecoder().decode(token);

    assertThat(decoded.getSubject()).isEqualTo(userId.toString());
    assertThat(decoded.getIssuer().toString()).isEqualTo("https://agriparcelle-api.onrender.com");
    assertThat(decoded.getAudience()).contains("agriparcelle-api");
    assertThat(decoded.getClaimAsString("role")).isEqualTo("EXPLOITANT");
    assertThat(decoded.getClaimAsString("farm_id")).isEqualTo(farmId.toString());
  }

  @Test
  void shouldFailFastWhenNeitherRsaKeysNorSecretAreConfigured() {
    JwtSecurityProperties emptyProps = newHmacProperties(null, null, "   ");

    assertThatThrownBy(() -> new JwtTokenIssuer(emptyProps))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(emptyProps::buildDecoder).isInstanceOf(IllegalStateException.class);
  }
}
