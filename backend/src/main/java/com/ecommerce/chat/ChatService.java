package com.ecommerce.chat;

import com.ecommerce.chat.dto.ChatInboundMessage;
import com.ecommerce.chat.dto.ChatMessagePayload;
import com.ecommerce.entity.User;
import com.ecommerce.repository.UserRepository;
import java.security.Principal;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class ChatService {

    private static final String TOPIC_MESSAGES = "/topic/messages";

    private static final String QUEUE_DIRECT = "/queue/private";

    private static final Pattern BASIC_EMAIL =
            Pattern.compile("^[\\w+.\\-]+@[a-z\\d\\-]+(\\.[a-z\\d\\-]+)*\\.[a-z]+$", Pattern.CASE_INSENSITIVE);

    private final UserRepository userRepository;
    private final SimpMessagingTemplate messagingTemplate;
    private final ChatHistoryStore chatHistoryStore;

    public ChatService(
            UserRepository userRepository,
            SimpMessagingTemplate messagingTemplate,
            ChatHistoryStore chatHistoryStore) {
        this.userRepository = userRepository;
        this.messagingTemplate = messagingTemplate;
        this.chatHistoryStore = chatHistoryStore;
    }

    @Transactional(readOnly = true)
    public void sendMessage(ChatInboundMessage inbound, Principal principal) {
        if (principal == null) {
            throw new IllegalStateException("Unauthenticated messaging attempt");
        }
        String actorEmail = resolveEmail(principal);
        User sender = userRepository.findByEmail(actorEmail).orElseThrow();

        Instant now = Instant.now();
        boolean direct = looksLikeDm(inbound.recipientEmail());
        ChatMessagePayload payload;

        if (direct) {
            String recipientLower = inbound.recipientEmail().trim().toLowerCase(Locale.ROOT);
            User recipient =
                    userRepository.findByEmail(recipientLower).orElseThrow(() -> new IllegalArgumentException("Unknown recipient"));

            payload = new ChatMessagePayload(
                    UUID.randomUUID().toString(),
                    sender.getName(),
                    sender.getEmail(),
                    recipient.getEmail(),
                    inbound.content().trim(),
                    ChatMessagePayload.ChannelType.DIRECT,
                    now);

            messagingTemplate.convertAndSendToUser(recipient.getEmail(), QUEUE_DIRECT, payload);
            messagingTemplate.convertAndSendToUser(sender.getEmail(), QUEUE_DIRECT, payload);
            return;
        }

        payload = new ChatMessagePayload(
                UUID.randomUUID().toString(),
                sender.getName(),
                sender.getEmail(),
                null,
                inbound.content().trim(),
                ChatMessagePayload.ChannelType.GROUP,
                now);

        chatHistoryStore.appendGroup(payload);
        messagingTemplate.convertAndSend(TOPIC_MESSAGES, payload);
    }

    private static String resolveEmail(Principal principal) {
        if (principal instanceof UsernamePasswordAuthenticationToken t) {
            return extractEmail(t.getPrincipal());
        }
        return principal.getName();
    }

    private static String extractEmail(Object p) {
        if (p instanceof org.springframework.security.core.userdetails.User u) {
            return u.getUsername();
        }
        return p.toString();
    }

    private static boolean looksLikeDm(String recipientEmail) {
        if (!StringUtils.hasText(recipientEmail)) {
            return false;
        }
        String trimmed = recipientEmail.trim();
        return BASIC_EMAIL.matcher(trimmed).matches();
    }
}
