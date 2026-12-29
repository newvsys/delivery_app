package com.delivery.config;

import com.delivery.security.SecurityProblemHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.time.Duration;
import java.util.List;
import java.util.Set;

/**
 * Stateless, token-based security for web / iOS / Android clients.
 * <ul>
 *     <li>No server sessions, no form login / HTTP basic.</li>
 *     <li>Access via {@code Authorization: Bearer <jwt>}.</li>
 *     <li>Coarse URL rules here; fine-grained rules via {@code @PreAuthorize}.</li>
 * </ul>
 * Paths are relative to the servlet context path ({@code /api}).
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    /** Public auth endpoints; a (possibly expired) bearer token sent to these is ignored. */
    static final Set<String> PUBLIC_AUTH_PATHS = Set.of(
            "/v1/auth/register",
            "/v1/auth/login",
            "/v1/auth/login/otp/send",
            "/v1/auth/login/otp/verify",
            "/v1/auth/password/forgot",
            "/v1/auth/password/reset",
            "/v1/auth/refresh",
            "/v1/auth/logout",
            "/v1/customers/register",
            "/v1/customers/phone-verification/send",
            "/v1/customers/phone-verification/resend",
            "/v1/customers/phone-verification/verify",
            "/v1/phone-verification/send",
            "/v1/phone-verification/resend",
            "/v1/phone-verification/verify",
            "/v1/delivery-partners/register",
            "/v1/delivery-persons/register",
            "/v1/delivery-persons/register/direct",
            "/v1/food-vendors/register",
            "/v1/fulfilment-centers/register",
            "/v1/uploads/registration");

    private static final String[] PUBLIC_DOC_PATHS = {
            "/actuator/health", "/actuator/health/**",
            "/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**"
    };

    /** Public, read-only customer catalog (browse outlets and menus without signing in). */
    static final String PUBLIC_CATALOG_PREFIX = "/v1/catalog/";

    /** Payment provider callbacks, authenticated by their own HMAC signature instead of a bearer token. */
    static final Set<String> PUBLIC_WEBHOOK_PATHS = Set.of("/v1/payments/razorpay/webhook");

    /**
     * WebSocket / SockJS handshake of the live support chat. Public at HTTP level because browsers cannot send an
     * Authorization header on the upgrade request; the STOMP CONNECT frame is authenticated with the access token
     * by {@code StompAuthChannelInterceptor}.
     */
    static final String[] WEBSOCKET_PATHS = {
            WebSocketConfig.WS_PATH, WebSocketConfig.WS_PATH + "/**",
            WebSocketConfig.SOCKJS_PATH, WebSocketConfig.SOCKJS_PATH + "/**"
    };

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            SecurityProblemHandler problemHandler,
                                            JwtAuthenticationConverter jwtAuthenticationConverter,
                                            BearerTokenResolver bearerTokenResolver) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .cors(Customizer.withDefaults())
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers(HttpMethod.POST, PUBLIC_AUTH_PATHS.toArray(String[]::new)).permitAll()
                        .requestMatchers(HttpMethod.POST, PUBLIC_WEBHOOK_PATHS.toArray(String[]::new)).permitAll()
                        .requestMatchers(PUBLIC_DOC_PATHS).permitAll()
                        .requestMatchers(WEBSOCKET_PATHS).permitAll()
                        .requestMatchers(HttpMethod.GET, PUBLIC_CATALOG_PREFIX + "**").permitAll()
                        .requestMatchers("/error").permitAll()
                        .requestMatchers("/v1/admin/**").hasRole("ADMIN")
                        .anyRequest().authenticated())
                .oauth2ResourceServer(oauth -> oauth
                        .bearerTokenResolver(bearerTokenResolver)
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter))
                        .authenticationEntryPoint(problemHandler)
                        .accessDeniedHandler(problemHandler))
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(problemHandler)
                        .accessDeniedHandler(problemHandler));
        return http.build();
    }

    @Bean
    BearerTokenResolver bearerTokenResolver() {
        DefaultBearerTokenResolver delegate = new DefaultBearerTokenResolver();
        return request -> {
            String path = request.getRequestURI().substring(request.getContextPath().length());
            return PUBLIC_AUTH_PATHS.contains(path) || PUBLIC_WEBHOOK_PATHS.contains(path)
                    || path.startsWith(PUBLIC_CATALOG_PREFIX) || isWebSocketPath(path)
                    ? null : delegate.resolve(request);
        };
    }

    private static boolean isWebSocketPath(String path) {
        return path.equals(WebSocketConfig.WS_PATH) || path.startsWith(WebSocketConfig.WS_PATH + "/")
                || path.equals(WebSocketConfig.SOCKJS_PATH) || path.startsWith(WebSocketConfig.SOCKJS_PATH + "/");
    }

    @Bean
    PasswordEncoder passwordEncoder(AppSecurityProperties properties) {
        return new BCryptPasswordEncoder(properties.password().bcryptStrength());
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(AppSecurityProperties properties) {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOriginPatterns(properties.cors().allowedOrigins());
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of(HttpHeaders.AUTHORIZATION, HttpHeaders.CONTENT_TYPE, HttpHeaders.ACCEPT,
                "X-Client-Type", "X-Device-Name"));
        config.setExposedHeaders(List.of(HttpHeaders.WWW_AUTHENTICATE));
        // Needed so browsers send/receive the HttpOnly refresh-token cookie
        config.setAllowCredentials(true);
        config.setMaxAge(Duration.ofHours(1));

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}

