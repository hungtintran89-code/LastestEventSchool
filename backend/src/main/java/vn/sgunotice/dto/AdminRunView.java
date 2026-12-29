package vn.sgunotice.dto;

import java.time.Instant;
import java.util.*;

public record AdminRunView(
    UUID id,
    String mode,
    String status,
    Instant startedAt,
    Instant finishedAt,
    int received,
    int inserted,
    int revised,
    List<String> warningCodes,
    String errorCode) {}
