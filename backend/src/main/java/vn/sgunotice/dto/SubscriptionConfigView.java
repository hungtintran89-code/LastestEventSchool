package vn.sgunotice.dto;

public record SubscriptionConfigView(
    boolean telegramEnabled, String telegramBotUsername, boolean emailEnabled) {}
