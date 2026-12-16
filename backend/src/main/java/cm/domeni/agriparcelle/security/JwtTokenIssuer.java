package cm.domeni.agriparcelle.security;

import cm.domeni.agriparcelle.config.JwtSecurityProperties;
import cm.domeni.agriparcelle.domain.user.User;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.io.IOException;
import java.io.InputStream;
import java.security.interfaces.RSAPrivateKey;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.Resource;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.stereotype.Component;

@Component
public class JwtTokenIssuer {
  private static final String KEY_ID = "agriparcelle";

  private final JwtSecurityProperties properties;
  private final RSAPrivateKey privateKey;

  public JwtTokenIssuer(JwtSecurityProperties properties) {
    this.properties = properties;
    this.privateKey = loadPrivateKey(properties.privateKeyLocation());
  }

  public String issueAccessToken(User user) {
    Instant now = Instant.now();
    JWTClaimsSet.Builder claims =
        new JWTClaimsSet.Builder()
            .issuer(properties.issuer())
            .subject(user.getId().getValue())
            .audience(List.of(properties.audience()))
            .issueTime(Date.from(now))
            .expirationTime(Date.from(now.plus(properties.accessTokenTtl())))
            .jwtID(UUID.randomUUID().toString())
            .claim("email", user.getEmail().getValue())
            .claim("role", user.getRole().name());

    if (user.getFarmId() != null) {
      claims.claim("farm_id", user.getFarmId().getValue());
    }

    SignedJWT signedJwt =
        new SignedJWT(
            new JWSHeader.Builder(JWSAlgorithm.RS256).keyID(KEY_ID).build(), claims.build());
    try {
      signedJwt.sign(new RSASSASigner(privateKey));
    } catch (JOSEException exception) {
      throw new IllegalStateException("unable to sign the access token", exception);
    }
    return signedJwt.serialize();
  }

  public long accessTokenTtlSeconds() {
    return properties.accessTokenTtl().toSeconds();
  }

  private static RSAPrivateKey loadPrivateKey(@Nullable Resource location) {
    if (location == null) {
      throw new IllegalStateException(
          "agriparcelle.security.jwt.private-key-location is required to issue access tokens");
    }
    try (InputStream inputStream = location.getInputStream()) {
      RSAPrivateKey key = RsaKeyConverters.pkcs8().convert(inputStream);
      if (key == null) {
        throw new IllegalStateException("the JWT signing private key could not be parsed");
      }
      return key;
    } catch (IOException exception) {
      throw new IllegalStateException("unable to read the JWT signing private key", exception);
    }
  }
}
