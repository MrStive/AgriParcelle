package cm.domeni.agriparcelle.service;

import cm.domeni.agriparcelle.config.JwtSecurityProperties;
import cm.domeni.agriparcelle.domain.exception.AccountAlreadyExistsException;
import cm.domeni.agriparcelle.domain.exception.InvalidCredentialsException;
import cm.domeni.agriparcelle.domain.exception.InvalidRefreshTokenException;
import cm.domeni.agriparcelle.domain.farm.Farm;
import cm.domeni.agriparcelle.domain.farm.FarmId;
import cm.domeni.agriparcelle.domain.farm.FarmName;
import cm.domeni.agriparcelle.domain.farm.FarmRepository;
import cm.domeni.agriparcelle.domain.user.RefreshToken;
import cm.domeni.agriparcelle.domain.user.RefreshTokenId;
import cm.domeni.agriparcelle.domain.user.RefreshTokenRepository;
import cm.domeni.agriparcelle.domain.user.User;
import cm.domeni.agriparcelle.domain.user.UserEmail;
import cm.domeni.agriparcelle.domain.user.UserFetcher;
import cm.domeni.agriparcelle.domain.user.UserId;
import cm.domeni.agriparcelle.domain.user.UserRepository;
import cm.domeni.agriparcelle.domain.user.UserRole;
import cm.domeni.agriparcelle.security.JwtTokenIssuer;
import cm.domeni.agriparcelle.service.mapper.UserMapper;
import cm.domeni.generated.agriparcelle.dto.AuthTokensDTO;
import cm.domeni.generated.agriparcelle.dto.LoginRequestDTO;
import cm.domeni.generated.agriparcelle.dto.RefreshRequestDTO;
import cm.domeni.generated.agriparcelle.dto.RegisterRequestDTO;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {
  /** A valid Argon2 hash used to keep the login timing stable for unknown emails. */
  private static final String DUMMY_PASSWORD_HASH =
      "$argon2id$v=19$m=4096,t=3,p=1$qPmq6wNmyme8PSdaAW8Wzw$Ra27d4+VIvHQc5dUq5uspWLiXDyP41YRBcbEl8iZyDQ";

  private static final SecureRandom SECURE_RANDOM = new SecureRandom();
  private static final int REFRESH_TOKEN_BYTES = 32;

  private static final String DEFAULT_FARM_NAME = "Mon exploitation";

  private final UserFetcher userFetcher;
  private final UserRepository userRepository;
  private final FarmRepository farmRepository;
  private final RefreshTokenRepository refreshTokenRepository;
  private final PasswordEncoder passwordEncoder;
  private final JwtTokenIssuer tokenIssuer;
  private final UserMapper userMapper;
  private final JwtSecurityProperties securityProperties;
  private final Clock clock;

  @Transactional
  public AuthTokensDTO register(RegisterRequestDTO request) {
    String rawFullName = Optional.ofNullable(request.getFullName()).orElse("").trim();
    String rawEmail = Optional.ofNullable(request.getEmail()).orElse("");
    UserEmail normalizedEmail = new UserEmail(rawEmail);
    String rawPhone = Optional.ofNullable(request.getPhone()).orElse("").trim();
    String phone = rawPhone.isBlank() ? null : rawPhone;
    String rawPassword = Optional.ofNullable(request.getPassword()).orElse("");
    String rawFarmName = Optional.ofNullable(request.getFarmName()).orElse("").trim();
    String farmName = rawFarmName.isBlank() ? DEFAULT_FARM_NAME : rawFarmName;

    if (userRepository.findByEmail(normalizedEmail.getValue()).isPresent()) {
      throw new AccountAlreadyExistsException("un compte existe déjà avec cette adresse e-mail");
    }
    if (phone != null && userRepository.findByPhone(phone).isPresent()) {
      throw new AccountAlreadyExistsException("un compte existe déjà avec ce numéro de téléphone");
    }

    Instant now = Instant.now(clock);
    User user =
        userRepository.save(
            User.builder()
                .id(new UserId(UUID.randomUUID()))
                .fullName(rawFullName)
                .email(normalizedEmail)
                .phone(phone)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .role(UserRole.EXPLOITANT)
                .farmId(null)
                .createdAt(now)
                .build());

    Farm farm =
        farmRepository.save(
            Farm.builder()
                .id(new FarmId(UUID.randomUUID()))
                .ownerId(user.getId())
                .name(new FarmName(farmName))
                .createdAt(now)
                .build());

    user.setFarmId(farm.getId());
    User savedUser = userRepository.save(user);
    return issueTokens(savedUser);
  }

  @Transactional
  public AuthTokensDTO login(LoginRequestDTO request) {
    String email = Optional.ofNullable(request.getEmail()).orElse("");
    String password = Optional.ofNullable(request.getPassword()).orElse("");
    if (email.isBlank() || password.isBlank()) {
      throw new InvalidCredentialsException();
    }

    Optional<User> candidate = userFetcher.findByEmail(email);
    String passwordHash = candidate.map(User::getPasswordHash).orElse(DUMMY_PASSWORD_HASH);
    boolean passwordMatches = passwordEncoder.matches(password, passwordHash);
    if (candidate.isEmpty() || !passwordMatches) {
      throw new InvalidCredentialsException();
    }

    return issueTokens(candidate.get());
  }

  @Transactional
  public AuthTokensDTO refresh(RefreshRequestDTO request) {
    String presentedToken = Optional.ofNullable(request.getRefreshToken()).orElse("");
    if (presentedToken.isBlank()) {
      throw new InvalidRefreshTokenException();
    }

    Instant now = Instant.now(clock);
    RefreshToken storedToken =
        refreshTokenRepository
            .findByTokenHash(hash(presentedToken))
            .orElseThrow(InvalidRefreshTokenException::new);

    if (storedToken.isRevoked() || storedToken.isExpired(now)) {
      throw new InvalidRefreshTokenException();
    }

    // Rotation: a refresh token can only be used once.
    storedToken.setRevoked(true);
    refreshTokenRepository.save(storedToken);

    User user = userFetcher.getById(storedToken.getUserId());
    return issueTokens(user);
  }

  private AuthTokensDTO issueTokens(User user) {
    Instant now = Instant.now(clock);
    String refreshToken = generateRefreshToken();
    refreshTokenRepository.save(
        RefreshToken.builder()
            .id(new RefreshTokenId(UUID.randomUUID()))
            .userId(user.getId())
            .tokenHash(hash(refreshToken))
            .expiresAt(now.plus(securityProperties.refreshTokenTtl()))
            .revoked(false)
            .createdAt(now)
            .build());

    return new AuthTokensDTO()
        .accessToken(tokenIssuer.issueAccessToken(user))
        .refreshToken(refreshToken)
        .tokenType("Bearer")
        .expiresIn(tokenIssuer.accessTokenTtlSeconds())
        .user(userMapper.map(user));
  }

  private String generateRefreshToken() {
    byte[] bytes = new byte[REFRESH_TOKEN_BYTES];
    SECURE_RANDOM.nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private String hash(String token) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
    } catch (NoSuchAlgorithmException exception) {
      throw new IllegalStateException("SHA-256 is not available", exception);
    }
  }
}
