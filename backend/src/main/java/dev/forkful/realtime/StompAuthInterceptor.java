package dev.forkful.realtime;

import dev.forkful.auth.CurrentUser;
import dev.forkful.auth.Role;
import dev.forkful.restaurant.RestaurantRepository;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.context.annotation.Lazy;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

/**
 * Browsers cannot set headers on the WebSocket handshake, so the JWT is sent
 * in the STOMP CONNECT frame instead. Every SUBSCRIBE is then authorized:
 * owners may only listen to their own restaurants' kitchen feeds.
 */
@Component
public class StompAuthInterceptor implements ChannelInterceptor {
    private static final Pattern KITCHEN = Pattern.compile("^/topic/restaurants/([0-9a-fA-F-]{36})/orders$");

    private final JwtDecoder jwtDecoder;
    private final RestaurantRepository restaurants;

    public StompAuthInterceptor(@Lazy JwtDecoder jwtDecoder, RestaurantRepository restaurants) {
        this.jwtDecoder = jwtDecoder;
        this.restaurants = restaurants;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) return message;

        if (accessor.getCommand() == StompCommand.CONNECT) {
            String header = accessor.getFirstNativeHeader("Authorization");
            if (header == null || !header.startsWith("Bearer ")) throw new MessageDeliveryException("Missing token");
            try {
                Jwt jwt = jwtDecoder.decode(header.substring(7));
                // Principal name = user id, so convertAndSendToUser(userId, ...) reaches this session.
                accessor.setUser(new JwtAuthenticationToken(jwt, null, jwt.getSubject()));
            } catch (JwtException e) {
                throw new MessageDeliveryException("Invalid token");
            }
        } else if (accessor.getCommand() == StompCommand.SUBSCRIBE) {
            if (!(accessor.getUser() instanceof JwtAuthenticationToken token)) {
                throw new MessageDeliveryException("Not authenticated");
            }
            String dest = String.valueOf(accessor.getDestination());
            if (dest.startsWith("/user/queue/")) return message;
            Matcher m = KITCHEN.matcher(dest);
            CurrentUser user = CurrentUser.of(token.getToken());
            boolean ownsIt = m.matches() && (user.isAdmin() || (user.role() == Role.OWNER
                    && restaurants.existsByIdAndOwnerId(UUID.fromString(m.group(1)), user.id())));
            if (!ownsIt) throw new MessageDeliveryException("Not allowed to subscribe to " + dest);
        }
        return message;
    }
}
