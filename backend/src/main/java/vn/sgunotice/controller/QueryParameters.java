package vn.sgunotice.controller;

import java.net.URI;
import java.util.UUID;
import java.util.regex.Pattern;
import vn.sgunotice.service.InvalidRequestException;

final class QueryParameters {
  private static final Pattern UUID_PATTERN =
      Pattern.compile(
          "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

  private QueryParameters() {}

  static UUID optionalUuid(String raw, String name, String code) {
    if (raw == null) return null;
    if (!UUID_PATTERN.matcher(raw).matches())
      throw new InvalidRequestException(
          code,
          URI.create("https://sgunotice.invalid/problems/invalid-request"),
          "Invalid " + name,
          "Parameter '" + name + "' must be a valid UUID.");
    return UUID.fromString(raw);
  }
}
