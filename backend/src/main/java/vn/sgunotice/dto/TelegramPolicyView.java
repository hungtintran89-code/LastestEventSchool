package vn.sgunotice.dto;

import java.time.Instant;

public record TelegramPolicyView(
    String targetKey,
    boolean enabled,
    Instant activateFrom,
    boolean dispatcherEnabled,
    boolean botConfigured,
    boolean chatConfigured,
    boolean publicCtaEnabled,
    String publicChannelUrl) {}
