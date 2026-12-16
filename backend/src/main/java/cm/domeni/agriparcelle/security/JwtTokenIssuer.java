package cm.domeni.agriparcelle.security;

import cm.domeni.agriparcelle.config.JwtSecurityProperties;
import cm.domeni.agriparcelle.domain.user.User;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSSigner;
import com.nimbusds.jose.KeyLengthException;
import com.nimbusds.jose.crypto.MACSigner;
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
import org.springframework.core.io.Resource;
import org.springframework.security.converter.RsaKeyConverters;
import org.springframework.stereotype.Component;

@Component
public class JwtTokenIssuer {
  private static final String KEY_ID = "agriparcelle";

  private final JwtSecurityProperties properties;
  private final JWSAlgorithm signingAlgorithm;
  private final JWSSigner signer;

  public JwtTokenIssuer(JwtSecurityProperties properties) {
    this.properties = properties;
    Resource privateKeyLocation = properties.privateKeyLocation();
    if (privateKeyLocation != null && JwtSecurityProperties.hasResource(privateKeyLocation)) {
      this.signingAlgorithm = JWSAlgorithm.RS256;
      this.signer = new RSASSASigner(loadPrivateKey(privateKeyLocation));
    } else if (properties.hasSecret()) {
      this.signingAlgorithm = JWSAlgorithm.HS256;
      this.signer = createMacSigner(properties);
    } else {
      throw new IllegalStateException(
          "either agriparcelle.security.jwt.private-key-location or"
              + " agriparcelle.security.jwt.secret is required to issue access tokens");
    }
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
            new JWSHeader.Builder(signingAlgorithm).keyID(KEY_ID).build(), claims.build());
    try {
      signedJwt.sign(signer);
    } catch (JOSEException exception) {
      throw new IllegalStateException("unable to sign the access token", exception);
    }
    return signedJwt.serialize();
  }

  public long accessTokenTtlSeconds() {
    return properties.accessTokenTtl().toSeconds();
  }

  private static JWSSigner createMacSigner(JwtSecurityProperties properties) {
    try {
      return new MACSigner(properties.deriveHmacSecretKey());
    } catch (KeyLengthException exception) {
      throw new IllegalStateException("unable to initialize HMAC JWT signer", exception);
    }
  }

  private static RSAPrivateKey loadPrivateKey(Resource location) {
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
