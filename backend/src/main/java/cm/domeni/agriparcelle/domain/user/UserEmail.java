package cm.domeni.agriparcelle.domain.user;

import jakarta.persistence.Embeddable;
import java.util.Locale;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Embeddable
@EqualsAndHashCode
@NoArgsConstructor
@Getter
public class UserEmail {
  private String value;

  public UserEmail(String value) {
    this.value = value.trim().toLowerCase(Locale.ROOT);
  }
}
