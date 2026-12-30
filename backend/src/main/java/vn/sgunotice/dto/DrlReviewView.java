package vn.sgunotice.dto;

import java.net.URI;
import java.util.UUID;

public record DrlReviewView(
    UUID id,
    String sourceName,
    String title,
    String content,
    String contentState,
    URI originalUrl,
    Boolean hasDrl,
    String status,
    String method,
    String reason,
    String evidence,
    String contentHash,
    long version) {}
