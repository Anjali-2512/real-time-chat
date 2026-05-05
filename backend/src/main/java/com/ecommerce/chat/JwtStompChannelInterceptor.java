package com.ecommerce.chat;

import com.ecommerce.security.JwtTokenProvider;
import org.springframework.lang.NonNull;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class JwtStompChannelInterceptor implements ChannelInterceptor {

    private final JwtTokenProvider jwtTokenProvider;
    private final UserDetailsService userDetailsService;
    private final PresenceService presenceService;

    public JwtStompChannelInterceptor(
            JwtTokenProvider jwtTokenProvider,
            UserDetailsService userDetailsService,
            PresenceService presenceService) {
        this.jwtTokenProvider = jwtTokenProvider;
        this.userDetailsService = userDetailsService;
        this.presenceService = presenceService;
    }

    @Override
    public Message<?> preSend(@NonNull Message<?> message, @NonNull MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }
        if (!StompCommand.CONNECT.equals(accessor.getCommand())) {
            return message;
        }

        String raw = accessor.getFirstNativeHeader("Authorization");
        if (!StringUtils.hasText(raw) || !raw.startsWith("Bearer ")) {
            throw new UnauthorizedStompConnectionException("Authorization header missing");
        }
        String jwt = raw.substring("Bearer ".length()).trim();
        if (!jwtTokenProvider.validateToken(jwt)) {
            throw new UnauthorizedStompConnectionException("Invalid token");
        }
        String email = jwtTokenProvider.getEmailFromToken(jwt);
        UserDetails userDetails = userDetailsService.loadUserByUsername(email);
        UsernamePasswordAuthenticationToken auth =
                new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
        accessor.setUser(auth);
        presenceService.sessionConnected(accessor.getSessionId(), email);
        return message;
    }
}
