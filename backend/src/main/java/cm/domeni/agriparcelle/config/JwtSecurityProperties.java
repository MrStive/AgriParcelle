package cm.domeni.agriparcelle.config;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.core.io.Resource;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.util.Assert;

@ConfigurationProperties(prefix = "agriparcelle.security.jwt")
public record JwtSecurityProperties(
    String issuer,
    String audience,
    @Nullable Resource publicKeyLocation,
    @Nullable Resource privateKeyLocation,
    @Nullable String secret,
    @DefaultValue("false") boolean exposeDocs,
    @DefaultValue("15m") Duration accessTokenTtl,
    @DefaultValue("7d") Duration refreshTokenTtl,
    @DefaultValue("16") int argon2SaltLength,
    @DefaultValue("32") int argon2HashLength,
    @DefaultValue("1") int argon2Parallelism,
    @DefaultValue("4096") int argon2Memory,
    @DefaultValue("3") int argon2Iterations) {

  public static boolean hasResource(@Nullable Resource resource) {
    if (resource == null) {
      return false;
    }
    String filename = resource.getFilename();
    return filename != null && !filename.isBlank();
  }

  public boolean hasSecret() {
    return secret != null && !secret.isBlank();
  }

  public SecretKey deriveHmacSecretKey() {
    if (secret == null || secret.isBlank()) {
      throw new IllegalStateException("agriparcelle.security.jwt.secret must not be blank");
    }
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.UTF_8));
      return new SecretKeySpec(digest, "HmacSHA256");
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 is not available", exception);
    }
  }

  public JwtDecoder buildDecoder() throws IOException {
    Assert.hasText(issuer, "agriparcelle.security.jwt.issuer is required");
    Assert.hasText(audience, "agriparcelle.security.jwt.audience is required");

    NimbusJwtDecoder decoder;
    if (publicKeyLocation != null && hasResource(publicKeyLocation)) {
      RSAPublicKey publicKey;
      try (InputStream inputStream = publicKeyLocation.getInputStream()) {
        publicKey = RsaKeyConverters.x509().convert(inputStream);
      }
      decoder = NimbusJwtDecoder.withPublicKey(publicKey).build();
    } else if (hasSecret()) {
      decoder =
          NimbusJwtDecoder.withSecretKey(deriveHmacSecretKey())
              .macAlgorithm(MacAlgorithm.HS256)
              .build();
    } else {
      throw new IllegalStateException(
          "either agriparcelle.security.jwt.public-key-location or"
              + " agriparcelle.security.jwt.secret is required");
    }

    decoder.setJwtValidator(tokenValidator());
    return decoder;
  }

  private OAuth2TokenValidator<Jwt> tokenValidator() {
    OAuth2TokenValidator<Jwt> withIssuer = JwtValidators.createDefaultWithIssuer(issuer);
    OAuth2TokenValidator<Jwt> withAudience =
        new JwtClaimValidator<List<String>>(
            "aud", audiences -> audiences != null && audiences.contains(audience));
    return new DelegatingOAuth2TokenValidator<>(withIssuer, withAudience);
  }
}
