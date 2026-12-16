package cm.domeni.agriparcelle.support;

import cm.domeni.agriparcelle.domain.user.UserRole;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.interfaces.RSAPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.time.Instant;
import java.util.Base64;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.core.io.ClassPathResource;

public final class JwtTestTokens {
  public static final String ISSUER = "http://localhost:8080/realms/agriparcelle";
  public static final String AUDIENCE = "agriparcelle-api";

  public static final UUID FARM_ONE_ID = UUID.fromString("f1000000-0000-4000-8000-000000000001");
  public static final UUID FARM_TWO_ID = UUID.fromString("f2000000-0000-4000-8000-000000000002");
  public static final UUID USER_ONE_ID = UUID.fromString("a1000000-0000-4000-8000-000000000001");
  public static final UUID USER_TWO_ID = UUID.fromString("a2000000-0000-4000-8000-000000000001");

  public static final String EXPLOITANT_EMAIL = "exploitant@agriparcelle.cm";
  public static final String AGRONOME_EMAIL = "agronome@agriparcelle.cm";
  public static final String SUPERVISEUR_EMAIL = "superviseur@agriparcelle.cm";
  public static final String ADMIN_EMAIL = "admin@agriparcelle.cm";
  public static final String OTHER_EXPLOITANT_EMAIL = "exploitant2@agriparcelle.cm";
  public static final String DEMO_PASSWORD = "Password123!";

  private static final RSAPrivateKey PRIVATE_KEY = loadPrivateKey();

  private JwtTestTokens() {}

  public static String create() {
    return create(UserRole.EXPLOITANT, USER_ONE_ID, FARM_ONE_ID);
  }

  public static String create(UserRole role, UUID userId, @Nullable UUID farmId) {
    Instant now = Instant.now();
    JWTClaimsSet.Builder claimsBuilder =
        new JWTClaimsSet.Builder()
            .issuer(ISSUER)
            .subject(userId.toString())
            .issueTime(Date.from(now))
            .expirationTime(Date.from(now.plusSeconds(3600)))
            .jwtID(UUID.randomUUID().toString())
            .audience(List.of(AUDIENCE))
            .claim("role", role.name())
            .claim("email", "test@agriparcelle.cm");
    if (farmId != null) {
      claimsBuilder.claim("farm_id", farmId.toString());
    }

    SignedJWT signedJwt =
        new SignedJWT(new JWSHeader.Builder(JWSAlgorithm.RS256).build(), claimsBuilder.build());
    try {
      signedJwt.sign(new RSASSASigner(PRIVATE_KEY));
      return signedJwt.serialize();
    } catch (JOSEException exception) {
      throw new IllegalStateException("Unable to sign test jwt token", exception);
    }
  }

  private static RSAPrivateKey loadPrivateKey() {
    try {
      String pem =
          new String(
                  new ClassPathResource("security/jwt-private.pem").getInputStream().readAllBytes(),
                  StandardCharsets.UTF_8)
              .replace("-----BEGIN PRIVATE KEY-----", "")
              .replace("-----END PRIVATE KEY-----", "")
              .replaceAll("\\s", "");

      byte[] decodedPem = Base64.getDecoder().decode(pem);
      PKCS8EncodedKeySpec keySpec = new PKCS8EncodedKeySpec(decodedPem);
      return (RSAPrivateKey) KeyFactory.getInstance("RSA").generatePrivate(keySpec);
    } catch (Exception exception) {
      throw new IllegalStateException("Unable to load RSA private key for tests", exception);
    }
  }
}
