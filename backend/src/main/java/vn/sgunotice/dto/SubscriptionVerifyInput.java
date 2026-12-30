package vn.sgunotice.dto;

import java.util.UUID;

public record SubscriptionVerifyInput(UUID subscriptionId, String code, String token) {}
