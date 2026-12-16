package cm.domeni.agriparcelle.config;

import java.io.IOException;
import java.io.InputStream;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.core.io.Resource;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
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
    Resource publicKeyLocation,
    @Nullable Resource privateKeyLocation,
    @DefaultValue("false") boolean exposeDocs,
    @DefaultValue("15m") Duration accessTokenTtl,
    @DefaultValue("7d") Duration refreshTokenTtl,
    @DefaultValue("16") int argon2SaltLength,
    @DefaultValue("32") int argon2HashLength,
    @DefaultValue("1") int argon2Parallelism,
    @DefaultValue("4096") int argon2Memory,
    @DefaultValue("3") int argon2Iterations) {

  public JwtDecoder buildDecoder() throws IOException {
    Assert.hasText(issuer, "agriparcelle.security.jwt.issuer is required");
    Assert.hasText(audience, "agriparcelle.security.jwt.audience is required");
    Assert.notNull(publicKeyLocation, "agriparcelle.security.jwt.public-key-location is required");

    RSAPublicKey publicKey;
    try (InputStream inputStream = publicKeyLocation.getInputStream()) {
      publicKey = RsaKeyConverters.x509().convert(inputStream);
    }

    NimbusJwtDecoder decoder = NimbusJwtDecoder.withPublicKey(publicKey).build();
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
