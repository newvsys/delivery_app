package com.delivery.config;

import com.delivery.support.realtime.StompAuthChannelInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketTransportRegistration;

/**
 * STOMP over WebSocket for the live support chat. Paths are relative to the servlet context path ({@code /api}):
 * <ul>
 *     <li>{@code /api/ws} - native WebSocket (Android / iOS STOMP clients, modern browsers)</li>
 *     <li>{@code /api/ws-sockjs} - SockJS fallback for browsers / proxies without WebSocket</li>
 * </ul>
 * Clients send to {@code /app/...}, receive on {@code /user/queue/support} (and agents on
 * {@code /topic/support.desk}). The in-memory simple broker serves a single API instance; for several instances
 * switch to a STOMP broker relay (RabbitMQ / ActiveMQ) via {@code enableStompBrokerRelay}.
 */
@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    public static final String WS_PATH = "/ws";
    public static final String SOCKJS_PATH = "/ws-sockjs";
    public static final long HEARTBEAT_MILLIS = 10_000;

    private final AppSecurityProperties securityProperties;
    private final StompAuthChannelInterceptor authInterceptor;

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        // Requests without an Origin header (native Android / iOS clients) are always accepted.
        String[] origins = securityProperties.cors().allowedOrigins().toArray(String[]::new);
        registry.addEndpoint(WS_PATH).setAllowedOriginPatterns(origins);
        registry.addEndpoint(SOCKJS_PATH).setAllowedOriginPatterns(origins).withSockJS();
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        ThreadPoolTaskScheduler heartbeatScheduler = new ThreadPoolTaskScheduler();
        heartbeatScheduler.setPoolSize(1);
        heartbeatScheduler.setThreadNamePrefix("stomp-heartbeat-");
        heartbeatScheduler.setDaemon(true);
        heartbeatScheduler.initialize();

        registry.enableSimpleBroker("/topic", "/queue")
                .setHeartbeatValue(new long[]{HEARTBEAT_MILLIS, HEARTBEAT_MILLIS})
                .setTaskScheduler(heartbeatScheduler);
        registry.setApplicationDestinationPrefixes("/app");
        registry.setUserDestinationPrefix("/user");
        registry.setPreservePublishOrder(true);
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(authInterceptor);
    }

    @Override
    public void configureWebSocketTransport(WebSocketTransportRegistration registration) {
        registration.setMessageSizeLimit(64 * 1024)
                .setSendBufferSizeLimit(512 * 1024)
                .setSendTimeLimit(20_000);
    }
}

