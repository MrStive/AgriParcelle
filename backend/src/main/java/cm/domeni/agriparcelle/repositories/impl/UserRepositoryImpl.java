package cm.domeni.agriparcelle.repositories.impl;

import cm.domeni.agriparcelle.domain.user.User;
import cm.domeni.agriparcelle.domain.user.UserId;
import cm.domeni.agriparcelle.domain.user.UserRepository;
import cm.domeni.agriparcelle.repositories.UserSpringRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class UserRepositoryImpl implements UserRepository {
  private final UserSpringRepository userSpringRepository;

  @Override
  public User save(User value) {
    return userSpringRepository.saveAndFlush(value);
  }

  @Override
  public Optional<User> loadUser(UserId userId) {
    return userSpringRepository.findById(userId);
  }

  @Override
  public Optional<User> findByEmail(String email) {
    return userSpringRepository.findByEmail(email);
  }

  @Override
  public Optional<User> findByPhone(String phone) {
    return userSpringRepository.findByPhone(phone);
  }
}
