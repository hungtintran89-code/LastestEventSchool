package vn.sgunotice.crawler.transport;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import vn.sgunotice.crawler.spi.SourceAccessException;

public interface HttpTransport {
  Response request(String method, URI uri, Map<String, String> headers, byte[] body)
      throws SourceAccessException;

  record Response(URI uri, int status, String contentType, byte[] body) {
    public String text() {
      return new String(body, StandardCharsets.UTF_8);
    }
  }
}
