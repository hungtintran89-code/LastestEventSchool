package vn.sgunotice.service;

public class ArchiveImportException extends RuntimeException {
  public ArchiveImportException(String message) {
    super(message);
  }

  public ArchiveImportException(String message, Throwable cause) {
    super(message, cause);
  }
}
