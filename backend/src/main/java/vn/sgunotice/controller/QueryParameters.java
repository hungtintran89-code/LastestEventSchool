package vn.sgunotice.controller;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;
import vn.sgunotice.service.InvalidRequestException;

final class QueryParameters {
  static final int MAX_FACULTY_IDS = 20;
  private static final URI INVALID_REQUEST_TYPE =
      URI.create("https://sgunotice.invalid/problems/invalid-request");
  private static final Pattern UUID_PATTERN =
      Pattern.compile(
          "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

  private QueryParameters() {}

  static UUID optionalUuid(String raw, String name, String code) {
    if (raw == null) return null;
    if (!UUID_PATTERN.matcher(raw).matches())
      throw new InvalidRequestException(
          code,
          INVALID_REQUEST_TYPE,
          "Invalid " + name,
          "Parameter '" + name + "' must be a valid UUID.");
    return UUID.fromString(raw);
  }

  static List<UUID> optionalUuidList(String raw, String name, String code) {
    if (raw == null) return List.of();
    if (raw.isBlank()) {
      throw new InvalidRequestException(
          code,
          INVALID_REQUEST_TYPE,
          "Invalid " + name,
          "Parameter '" + name + "' must contain 1 to " + MAX_FACULTY_IDS + " UUIDs.");
    }
    String[] parts = raw.split(",", -1);
    if (parts.length > MAX_FACULTY_IDS) {
      throw new InvalidRequestException(
          code,
          INVALID_REQUEST_TYPE,
          "Invalid " + name,
          "Parameter '" + name + "' exceeds maximum of " + MAX_FACULTY_IDS + " UUIDs.");
    }
    Set<UUID> unique = new LinkedHashSet<>();
    for (String part : parts) {
      if (!UUID_PATTERN.matcher(part).matches()) {
        throw new InvalidRequestException(
            code,
            INVALID_REQUEST_TYPE,
            "Invalid " + name,
            "Each item in '" + name + "' must be a valid UUID.");
      }
      unique.add(UUID.fromString(part));
    }
    List<UUID> sorted = new ArrayList<>(unique);
    sorted.sort(UUID::compareTo);
    return List.copyOf(sorted);
  }

  static boolean optionalBoolean(String raw, String name, String code) {
    if (raw == null) return false;
    if ("true".equals(raw)) return true;
    if ("false".equals(raw)) return false;
    throw new InvalidRequestException(
        code,
        INVALID_REQUEST_TYPE,
        "Invalid " + name,
        "Parameter '" + name + "' must be 'true' or 'false'.");
  }

  static boolean optionalBooleanDefaultTrue(String raw, String name, String code) {
    if (raw == null) return true;
    if ("true".equals(raw)) return true;
    if ("false".equals(raw)) return false;
    throw new InvalidRequestException(
        code,
        INVALID_REQUEST_TYPE,
        "Invalid " + name,
        "Parameter '" + name + "' must be 'true' or 'false'.");
  }

  static void validateIncludeCommon(
      boolean includeCommon, boolean commonOnly, List<UUID> facultyIds) {
    if (!includeCommon && (commonOnly || facultyIds.isEmpty())) {
      throw new InvalidRequestException(
          "CONFLICTING_FACULTY_FILTER",
          INVALID_REQUEST_TYPE,
          "Conflicting faculty filter",
          "Setting 'includeCommon=false' requires at least one facultyId/facultyIds and cannot be combined with 'commonOnly=true'.");
    }
  }

  static List<UUID> resolveFacultySelection(
      String rawFacultyId, String rawFacultyIds, boolean commonOnly) {
    if (rawFacultyId != null && rawFacultyIds != null) {
      throw new InvalidRequestException(
          "CONFLICTING_FACULTY_FILTER",
          INVALID_REQUEST_TYPE,
          "Conflicting faculty filter",
          "Do not supply both 'facultyId' and 'facultyIds' in the same request.");
    }
    if (commonOnly && (rawFacultyId != null || rawFacultyIds != null)) {
      throw new InvalidRequestException(
          "CONFLICTING_FACULTY_FILTER",
          INVALID_REQUEST_TYPE,
          "Conflicting faculty filter",
          "Do not combine 'commonOnly=true' with 'facultyId' or 'facultyIds'.");
    }
    if (rawFacultyId != null) {
      return List.of(optionalUuid(rawFacultyId, "facultyId", "INVALID_FACULTY_ID"));
    }
    if (rawFacultyIds != null) {
      return optionalUuidList(rawFacultyIds, "facultyIds", "INVALID_FACULTY_ID");
    }
    return List.of();
  }
}
