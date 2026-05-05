package com.ecommerce.chat.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChatInboundMessage(
        @NotBlank @Size(max = 4000) String content,
        /** When null or blank, message is broadcast to {@code /topic/messages} (group). */
        String recipientEmail
) {}
