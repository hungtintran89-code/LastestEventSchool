package vn.sgunotice.dto;

public record TelegramTestMessageResult(
    boolean delivered, String status, String messageId, String errorCode) {}
