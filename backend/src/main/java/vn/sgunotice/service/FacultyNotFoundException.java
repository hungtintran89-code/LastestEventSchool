package vn.sgunotice.service;

public final class FacultyNotFoundException extends RuntimeException {
  public FacultyNotFoundException() {
    super("The requested faculty does not exist.");
  }
}
