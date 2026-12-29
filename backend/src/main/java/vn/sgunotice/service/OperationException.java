package vn.sgunotice.service;

/** A deliberately safe code, never a provider response or SQL message. */
public class OperationException extends RuntimeException {
  private final int status;
  private final String code;

  public OperationException(int status, String code) {
    super(code);
    this.status = status;
    this.code = code;
  }

  public int status() {
    return status;
  }

  public String code() {
    return code;
  }
}
