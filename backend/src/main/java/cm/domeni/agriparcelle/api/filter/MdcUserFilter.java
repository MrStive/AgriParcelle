package cm.domeni.agriparcelle.api.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.slf4j.MDC;
import org.springframework.core.annotation.Order;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Propagates the authenticated user identifier into the logging MDC as {@code user_id} so every
 * structured JSON log entry is correlated with both {@code request_id} and {@code user_id}.
 */
@Component
@Order(-10)
public class MdcUserFilter extends OncePerRequestFilter {

  public static final String USER_ID = "user_id";
  public static final String ANONYMOUS_USER = "anonymous";

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    String userId = resolveUserId(SecurityContextHolder.getContext().getAuthentication());
    MDC.put(USER_ID, userId);
    try {
      filterChain.doFilter(request, response);
    } finally {
      MDC.remove(USER_ID);
    }
  }

  static String resolveUserId(@org.jspecify.annotations.Nullable Authentication authentication) {
    if (authentication == null
        || !authentication.isAuthenticated()
        || authentication instanceof AnonymousAuthenticationToken) {
      return ANONYMOUS_USER;
    }
    String name = authentication.getName();
    return name == null || name.isBlank() ? ANONYMOUS_USER : name;
  }
}
