package com.delivery.support.realtime;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.stereotype.Component;

import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Authenticates STOMP sessions with the same JWT access token as the REST API and authorizes subscriptions.
 * <ul>
 *     <li>CONNECT must carry {@code Authorization: Bearer <accessToken>} as a STOMP header (browsers cannot set
 *     headers on the WebSocket handshake, so the HTTP upgrade itself is public).</li>
 *     <li>SUBSCRIBE is allowed to the own user queues ({@code /user/queue/...}); the agent desk topic only for
 *     SUPPORT_AGENT / ADMIN.</li>
 *     <li>SEND requires an authenticated session.</li>
 * </ul>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class StompAuthChannelInterceptor implements ChannelInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";
    private static final Set<String> AGENT_AUTHORITIES = Set.of("ROLE_SUPPORT_AGENT", "ROLE_ADMIN");

    private final JwtDecoder jwtDecoder;
    private final JwtAuthenticationConverter jwtAuthenticationConverter;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }
        StompCommand command = accessor.getCommand();
        if (command == StompCommand.CONNECT) {
            accessor.setUser(authenticate(accessor));
        } else if (command == StompCommand.SUBSCRIBE) {
            authorizeSubscription(requireUser(accessor), accessor.getDestination());
        } else if (command == StompCommand.SEND) {
            requireUser(accessor);
        }
        return message;
    }

    private Authentication authenticate(StompHeaderAccessor accessor) {
        String token = bearerToken(accessor);
        if (token == null) {
            throw new BadCredentialsException("Missing access token: send 'Authorization: Bearer <token>' in CONNECT.");
        }
        try {
            Jwt jwt = jwtDecoder.decode(token);
            AbstractAuthenticationToken authentication = jwtAuthenticationConverter.convert(jwt);
            if (authentication == null) {
                throw new BadCredentialsException("Invalid access token.");
            }
            log.debug("STOMP session authenticated: userId={} session={}", jwt.getSubject(), accessor.getSessionId());
            return authentication;
        } catch (JwtException ex) {
            throw new BadCredentialsException("Invalid or expired access token.");
        }
    }

    private static String bearerToken(StompHeaderAccessor accessor) {
        Map<String, List<String>> headers = accessor.toNativeHeaderMap();
        for (Map.Entry<String, List<String>> header : headers.entrySet()) {
            if (HttpHeaders.AUTHORIZATION.equalsIgnoreCase(header.getKey()) && header.getValue() != null
                    && !header.getValue().isEmpty()) {
                String value = header.getValue().get(0);
                if (value != null && value.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
                    String token = value.substring(BEARER_PREFIX.length()).trim();
                    return token.isEmpty() ? null : token;
                }
            }
        }
        return null;
    }

    private static Authentication requireUser(StompHeaderAccessor accessor) {
        Principal user = accessor.getUser();
        if (user instanceof Authentication authentication && authentication.isAuthenticated()) {
            return authentication;
        }
        throw new AccessDeniedException("Not authenticated.");
    }

    private static void authorizeSubscription(Authentication user, String destination) {
        if (destination == null) {
            throw new AccessDeniedException("Destination required.");
        }
        if (destination.startsWith("/user/queue/")) {
            return;
        }
        if (destination.equals(SupportNotifier.DESK_TOPIC)) {
            boolean agent = user.getAuthorities().stream().map(GrantedAuthority::getAuthority)
                    .anyMatch(AGENT_AUTHORITIES::contains);
            if (agent) {
                return;
            }
        }
        throw new AccessDeniedException("Subscription to " + destination + " is not allowed.");
    }
}

