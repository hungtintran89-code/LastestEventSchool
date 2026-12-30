package vn.sgunotice.dto;

import java.util.List;

public record AdminNotificationSummaryView(
    boolean telegramBotConfigured,
    String telegramBotUsername,
    boolean emailConfigured,
    String emailHost,
    boolean dispatcherEnabled,
    long activeSubscriptions,
    long pendingVerifySubscriptions,
    long unsubscribedCount,
    TelegramOutboxStatsView stats,
    List<AdminSubscriberView> subscriptions,
    List<AdminDeliveryView> deliveries) {}
