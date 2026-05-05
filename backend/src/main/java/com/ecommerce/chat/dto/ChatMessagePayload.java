package com.ecommerce.chat.dto;

import java.time.Instant;

/**
 * Canonical message envelope sent over STOMP destinations.
 */
public record ChatMessagePayload(
        String id,
        String senderName,
        String senderEmail,
        String recipientEmail,
        String content,
        ChannelType channel,
        Instant timestamp
) {
    public enum ChannelType {
        GROUP,
        DIRECT,
    }
}
