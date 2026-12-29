package vn.sgunotice.dto;

public record TelegramOutboxStatsView(
    long pending,
    long processing,
    long retry,
    long sent,
    long uncertain,
    long dead,
    long cancelled) {}
