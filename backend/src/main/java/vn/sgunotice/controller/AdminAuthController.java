package vn.sgunotice.controller;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("!foundation")
@RequestMapping("/api/admin/auth")
public class AdminAuthController {
  public record SessionView(boolean authenticated, String username) {}

  public record CsrfView(String headerName, String token) {}

  @GetMapping("/session")
  public SessionView session(Authentication auth) {
    boolean logged =
        auth != null && auth.isAuthenticated() && !(auth instanceof AnonymousAuthenticationToken);
    return new SessionView(logged, logged ? auth.getName() : null);
  }

  @GetMapping("/csrf")
  public CsrfView csrf(HttpServletRequest request) {
    var token = (CsrfToken) request.getAttribute(CsrfToken.class.getName());
    return new CsrfView(token.getHeaderName(), token.getToken());
  }
}
