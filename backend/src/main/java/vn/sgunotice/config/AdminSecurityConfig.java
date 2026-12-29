package vn.sgunotice.config;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.time.Duration;
import java.util.*;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;
import org.springframework.security.web.savedrequest.NullRequestCache;
import org.springframework.web.filter.OncePerRequestFilter;

/** Only the private admin namespace has write capability. Public MVC routes stay read-only. */
@Configuration
@org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication(
    type =
        org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication.Type.SERVLET)
public class AdminSecurityConfig {
  @Bean
  PasswordEncoder adminPasswordEncoder() {
    return PasswordEncoderFactories.createDelegatingPasswordEncoder();
  }

  @Bean
  UserDetailsService adminUsers(AdminProperties properties) {
    if (!properties.enabled()) return new InMemoryUserDetailsManager();
    if (properties.username() == null
        || !properties.username().matches("[A-Za-z0-9._-]{1,64}")
        || properties.passwordHash() == null
        || !properties
            .passwordHash()
            .matches("\\{bcrypt\\}\\$2[aby]\\$(?:1[0-5])\\$[./A-Za-z0-9]{53}"))
      throw new IllegalStateException(
          "Admin requires explicit username and a supported BCrypt password hash");
    return new InMemoryUserDetailsManager(
        User.withUsername(properties.username())
            .password(properties.passwordHash())
            .roles("ADMIN")
            .build());
  }

  @Bean
  @Order(1)
  SecurityFilterChain adminSecurity(HttpSecurity http, AdminProperties properties)
      throws Exception {
    http.securityMatcher("/api/admin/**")
        .authorizeHttpRequests(auth ->
            auth.requestMatchers(
                    "/api/admin/auth/csrf", "/api/admin/auth/session", "/api/admin/auth/login")
                .permitAll()
                .anyRequest()
                .hasRole("ADMIN"))
        .csrf(csrf -> csrf.csrfTokenRepository(new HttpSessionCsrfTokenRepository()))
        .requestCache(cache -> cache.requestCache(new NullRequestCache()))
        .httpBasic(AbstractHttpConfigurer::disable)
        .exceptionHandling(errors ->
            errors
                .authenticationEntryPoint((request, response, error) ->
                    AdminSecurityResponses.problem(
                        response, 401, "AUTH_REQUIRED", "Admin sign-in is required."))
                .accessDeniedHandler((request, response, error) ->
                    AdminSecurityResponses.problem(
                        response,
                        403,
                        "ACCESS_DENIED",
                        "The request is not authorized or its CSRF token is invalid.")))
        .formLogin(form ->
            form.loginPage("/api/admin/auth/login")
                .loginProcessingUrl("/api/admin/auth/login")
                .successHandler((request, response, auth) -> {
                  response.setStatus(200);
                  response.setContentType("application/json");
                  response.getWriter().write("{\"authenticated\":true}");
                })
                .failureHandler((request, response, error) ->
                    AdminSecurityResponses.problem(
                        response, 401, "AUTH_FAILED", "Admin sign-in failed.")))
        .logout(logout ->
            logout
                .logoutUrl("/api/admin/auth/logout")
                .deleteCookies("JSESSIONID")
                .invalidateHttpSession(true)
                .logoutSuccessHandler((request, response, auth) -> response.setStatus(204)))
        .sessionManagement(
            session -> session.sessionFixation(fixation -> fixation.changeSessionId()));
    http.addFilterBefore(new DisabledAdminFilter(properties.enabled()), CsrfFilter.class);
    http.addFilterBefore(new LoginThrottleFilter(), UsernamePasswordAuthenticationFilter.class);
    return http.build();
  }

  @Bean
  @Order(2)
  SecurityFilterChain publicReadSecurity(HttpSecurity http) throws Exception {
    // Public controllers expose GET only; retaining 405 for public write attempts is part of v1.
    http.authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
        .csrf(AbstractHttpConfigurer::disable)
        .httpBasic(AbstractHttpConfigurer::disable)
        .formLogin(AbstractHttpConfigurer::disable)
        .requestCache(cache -> cache.requestCache(new NullRequestCache()));
    return http.build();
  }

  private static final class DisabledAdminFilter extends OncePerRequestFilter {
    private final boolean enabled;

    DisabledAdminFilter(boolean enabled) {
      this.enabled = enabled;
    }

    protected void doFilterInternal(
        HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
      if (!enabled) {
        AdminSecurityResponses.problem(
            response, 503, "ADMIN_NOT_CONFIGURED", "Admin access has not been configured.");
        return;
      }
      chain.doFilter(request, response);
    }
  }

  private static final class LoginThrottleFilter extends OncePerRequestFilter {
    private record Window(long start, int count) {}

    private final Map<String, Window> windows = new LinkedHashMap<>();

    protected void doFilterInternal(
        HttpServletRequest request, HttpServletResponse response, FilterChain chain)
        throws ServletException, IOException {
      if (request.getMethod().equals("POST")
          && request.getServletPath().equals("/api/admin/auth/login")) {
        long now = System.nanoTime(), ttl = Duration.ofMinutes(10).toNanos();
        boolean permitted;
        synchronized (windows) {
          windows.entrySet().removeIf(e -> now - e.getValue().start() > ttl);
          String ip = request.getRemoteAddr();
          Window previous = windows.get(ip);
          if (previous == null && windows.size() >= 1024) {
            permitted = false;
          } else {
            Window next =
                previous == null
                    ? new Window(now, 1)
                    : new Window(previous.start(), previous.count() + 1);
            windows.put(ip, next);
            permitted = next.count() <= 5;
          }
        }
        if (!permitted) {
          response.setHeader("Retry-After", "600");
          AdminSecurityResponses.problem(
              response, 429, "LOGIN_RATE_LIMITED", "Too many sign-in attempts. Try again later.");
          return;
        }
      }
      chain.doFilter(request, response);
      if (request.getMethod().equals("POST")
          && request.getServletPath().equals("/api/admin/auth/login")
          && response.getStatus() == 200) {
        synchronized (windows) {
          windows.remove(request.getRemoteAddr());
        }
      }
    }
  }
}
