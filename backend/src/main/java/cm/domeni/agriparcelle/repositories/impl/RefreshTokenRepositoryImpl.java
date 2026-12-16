package cm.domeni.agriparcelle.repositories.impl;

import cm.domeni.agriparcelle.domain.user.RefreshToken;
import cm.domeni.agriparcelle.domain.user.RefreshTokenRepository;
import cm.domeni.agriparcelle.repositories.RefreshTokenSpringRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class RefreshTokenRepositoryImpl implements RefreshTokenRepository {
  private final RefreshTokenSpringRepository refreshTokenSpringRepository;

  @Override
  public RefreshToken save(RefreshToken value) {
    return refreshTokenSpringRepository.save(value);
  }

  @Override
  public Optional<RefreshToken> findByTokenHash(String tokenHash) {
    return refreshTokenSpringRepository.findByTokenHash(tokenHash);
  }
}
