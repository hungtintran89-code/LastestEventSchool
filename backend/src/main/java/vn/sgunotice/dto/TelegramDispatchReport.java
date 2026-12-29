package vn.sgunotice.dto;

public record TelegramDispatchReport(
    int reclaimedToUncertain,
    int claimed,
    int sent,
    int retried,
    int uncertain,
    int dead,
    String note) {}
