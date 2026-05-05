package com.ecommerce.chat;

import com.ecommerce.chat.dto.ChatMessagePayload;
import com.ecommerce.chat.dto.PresenceUpdate;
import com.ecommerce.chat.dto.UserChatSummary;
import com.ecommerce.entity.User;
import com.ecommerce.repository.UserRepository;
import java.security.Principal;
import java.util.List;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/chat")
public class ChatRestController {

    private final UserRepository userRepository;
    private final ChatHistoryStore chatHistoryStore;
    private final PresenceService presenceService;

    public ChatRestController(
            UserRepository userRepository, ChatHistoryStore chatHistoryStore, PresenceService presenceService) {
        this.userRepository = userRepository;
        this.chatHistoryStore = chatHistoryStore;
        this.presenceService = presenceService;
    }

    @GetMapping("/users")
    public List<UserChatSummary> usersForChat(Principal principal) {
        String self = actorEmail(principal);
        List<User> all = userRepository.findAll();
        return all.stream()
                .filter(u -> !u.getEmail().equalsIgnoreCase(self))
                .sorted((a, b) -> a.getName().compareToIgnoreCase(b.getName()))
                .map(u -> new UserChatSummary(u.getId(), u.getName(), u.getEmail()))
                .toList();
    }

    @GetMapping("/presence")
    public PresenceUpdate presence() {
        return presenceService.snapshot();
    }

    @GetMapping("/messages/recent")
    public List<ChatMessagePayload> recentGroup(@RequestParam(defaultValue = "80") int limit) {
        return chatHistoryStore.recentGroup(limit);
    }

    private static String actorEmail(Principal principal) {
        if (principal instanceof UsernamePasswordAuthenticationToken t) {
            Object p = t.getPrincipal();
            if (p instanceof org.springframework.security.core.userdetails.User u) {
                return u.getUsername();
            }
        }
        return principal.getName();
    }
}
