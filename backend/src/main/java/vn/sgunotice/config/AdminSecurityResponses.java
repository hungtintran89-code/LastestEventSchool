package vn.sgunotice.config;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import tools.jackson.databind.json.JsonMapper;
import vn.sgunotice.dto.ProblemView;

final class AdminSecurityResponses {
  private static final JsonMapper JSON = JsonMapper.builder().build();

  private AdminSecurityResponses() {}

  static void problem(HttpServletResponse response, int status, String code, String detail)
      throws IOException {
    response.setStatus(status);
    response.setContentType("application/problem+json");
    response.setCharacterEncoding("UTF-8");
    response.setHeader("Cache-Control", "no-store");
    response
        .getWriter()
        .write(
            JSON.writeValueAsString(
                new ProblemView(
                    URI.create("https://sgunotice.invalid/problems/admin-access"),
                    "Admin access",
                    status,
                    detail,
                    code)));
  }
}
