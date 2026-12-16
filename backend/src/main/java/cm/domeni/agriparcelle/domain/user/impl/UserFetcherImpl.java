package cm.domeni.agriparcelle.domain.user.impl;

import cm.domeni.agriparcelle.domain.exception.UserNotFoundException;
import cm.domeni.agriparcelle.domain.user.User;
import cm.domeni.agriparcelle.domain.user.UserFetcher;
import cm.domeni.agriparcelle.domain.user.UserId;
import cm.domeni.agriparcelle.domain.user.UserRepository;
import java.util.Optional;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class UserFetcherImpl implements UserFetcher {

  private final UserRepository userRepository;

  @Override
  public User getById(UserId userId) {
    return userRepository.loadUser(userId).orElseThrow(UserNotFoundException::new);
  }

  @Override
  public Optional<User> findByEmail(String email) {
    return userRepository.findByEmail(email);
  }
}
