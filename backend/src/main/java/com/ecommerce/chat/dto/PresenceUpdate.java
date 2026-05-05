package com.ecommerce.chat.dto;

import java.util.Collection;

public record PresenceUpdate(Collection<String> onlineEmails, int totalConnections) {}
