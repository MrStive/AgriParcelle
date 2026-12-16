package cm.domeni.agriparcelle.domain.user.impl;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;

import cm.domeni.agriparcelle.domain.exception.UserNotFoundException;
import cm.domeni.agriparcelle.domain.user.User;
import cm.domeni.agriparcelle.domain.user.UserEmail;
import cm.domeni.agriparcelle.domain.user.UserFetcher;
import cm.domeni.agriparcelle.domain.user.UserId;
import cm.domeni.agriparcelle.domain.user.UserRepository;
import cm.domeni.agriparcelle.domain.user.UserRole;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class UserFetcherImplTest {

  @Mock private UserRepository userRepository;

  @InjectMocks private UserFetcherImpl userFetcher;

  @Test
  void getByIdShouldReturnUserWhenPresent() {
    UUID userId = UUID.randomUUID();
    User user = new User();
    given(userRepository.loadUser(new UserId(userId))).willReturn(Optional.of(user));

    assertThat(userFetcher.getById(new UserId(userId))).isSameAs(user);
  }

  @Test
  void getByIdShouldThrowUserNotFoundWhenMissing() {
    UserId userId = new UserId(UUID.randomUUID());
    given(userRepository.loadUser(userId)).willReturn(Optional.empty());

    assertThatThrownBy(() -> userFetcher.getById(userId))
        .isInstanceOf(UserNotFoundException.class)
        .hasMessage("user not found");
  }

  @Test
  void findByEmailShouldDelegateToRepository() {
    UserEmail email = new UserEmail("Exploitant@AgriParcelle.cm");
    User user = User.builder().email(email).role(UserRole.EXPLOITANT).passwordHash("hash").build();
    given(userRepository.findByEmail("Exploitant@AgriParcelle.cm")).willReturn(Optional.of(user));

    UserFetcher fetcher = userFetcher;
    assertThat(fetcher.findByEmail("Exploitant@AgriParcelle.cm")).containsSame(user);
  }
}
