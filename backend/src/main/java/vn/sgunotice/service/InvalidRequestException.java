package vn.sgunotice.service;

import java.net.URI;

public class InvalidRequestException extends RuntimeException {
  private final String code;
  private final URI type;
  private final String title;

  public InvalidRequestException(String code, URI type, String title, String detail) {
    super(detail);
    this.code = code;
    this.type = type;
    this.title = title;
  }

  public String getCode() {
    return code;
  }

  public URI getType() {
    return type;
  }

  public String getTitle() {
    return title;
  }
}
