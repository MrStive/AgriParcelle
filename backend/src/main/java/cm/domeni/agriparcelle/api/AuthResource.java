package cm.domeni.agriparcelle.api;

import cm.domeni.agriparcelle.service.AuthService;
import cm.domeni.generated.agriparcelle.api.AuthApi;
import cm.domeni.generated.agriparcelle.dto.AuthTokensDTO;
import cm.domeni.generated.agriparcelle.dto.LoginRequestDTO;
import cm.domeni.generated.agriparcelle.dto.RefreshRequestDTO;
import cm.domeni.generated.agriparcelle.dto.RegisterRequestDTO;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class AuthResource implements AuthApi {
  private final AuthService authService;

  @Override
  public ResponseEntity<AuthTokensDTO> login(LoginRequestDTO loginRequestDTO) {
    return ResponseEntity.ok(authService.login(loginRequestDTO));
  }

  @Override
  public ResponseEntity<AuthTokensDTO> refreshToken(RefreshRequestDTO refreshRequestDTO) {
    return ResponseEntity.ok(authService.refresh(refreshRequestDTO));
  }

  @Override
  public ResponseEntity<AuthTokensDTO> register(RegisterRequestDTO registerRequestDTO) {
    return ResponseEntity.status(HttpStatus.CREATED).body(authService.register(registerRequestDTO));
  }
}
