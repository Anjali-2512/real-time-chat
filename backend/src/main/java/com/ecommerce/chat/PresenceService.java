package com.ecommerce.chat;

import com.ecommerce.chat.dto.PresenceUpdate;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

@Service
public class PresenceService {

    private static final String TOPIC_PRESENCE = "/topic/presence";

    private final SimpMessagingTemplate messagingTemplate;

    private final Map<String, String> stompSessionIdToEmail = new ConcurrentHashMap<>();

    private final Map<String, Integer> tabCountByEmail = new ConcurrentHashMap<>();

    public PresenceService(SimpMessagingTemplate messagingTemplate) {
        this.messagingTemplate = messagingTemplate;
    }

    public void sessionConnected(String stompSessionId, String email) {
        if (stompSessionId == null || email == null || email.isBlank()) {
            return;
        }
        stompSessionIdToEmail.put(stompSessionId, email);
        tabCountByEmail.merge(email, 1, Integer::sum);
        broadcast();
    }

    @EventListener
    public void onDisconnect(SessionDisconnectEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        String sid = accessor.getSessionId();
        if (sid == null) {
            return;
        }
        String email = stompSessionIdToEmail.remove(sid);
        if (email == null) {
            return;
        }
        tabCountByEmail.computeIfPresent(email, (k, v) -> v <= 1 ? null : v - 1);
        broadcast();
    }

    public PresenceUpdate snapshot() {
        return new PresenceUpdate(tabCountByEmail.keySet(), stompSessionIdToEmail.size());
    }

    private void broadcast() {
        messagingTemplate.convertAndSend(TOPIC_PRESENCE, snapshot());
    }
}
