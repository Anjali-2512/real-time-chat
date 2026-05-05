package com.ecommerce.chat;

import com.ecommerce.chat.dto.ChatInboundMessage;
import jakarta.validation.Valid;
import java.security.Principal;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Controller;
import org.springframework.validation.annotation.Validated;

@Controller
@Validated
public class ChatStompController {

    private final ChatService chatService;

    public ChatStompController(ChatService chatService) {
        this.chatService = chatService;
    }

    @MessageMapping("/chat.send")
    public void chatSend(@Payload @Valid ChatInboundMessage body, Principal principal) {
        chatService.sendMessage(body, principal);
    }
}
