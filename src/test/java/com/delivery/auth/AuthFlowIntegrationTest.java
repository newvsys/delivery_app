package com.delivery.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthFlowIntegrationTest {

    private static final String PASSWORD = "Str0ngPassw0rd";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    // ------------------------------------------------------------------ registration

    @Test
    void registerMobileReturnsAccessAndRefreshTokens() throws Exception {
        String email = uniqueEmail();

        register("ANDROID", email, PASSWORD)
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").isNumber())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value(email))
                .andExpect(jsonPath("$.user.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.user.passwordHash").doesNotExist());
    }

    @Test
    void registerNormalizesEmailAndRejectsDuplicates() throws Exception {
        String email = uniqueEmail();
        register("IOS", email.toUpperCase(), PASSWORD).andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.email").value(email));

        register("IOS", email, PASSWORD)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
    }

    @Test
    void registerRejectsDuplicatePhone() throws Exception {
        String phone = "+9198" + (10000000 + (int) (Math.random() * 89999999));
        mvc.perform(post("/v1/auth/register").header("X-Client-Type", "IOS")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("fullName", "A", "email", uniqueEmail(), "phone", phone, "password", PASSWORD))))
                .andExpect(status().isCreated());

        mvc.perform(post("/v1/auth/register").header("X-Client-Type", "IOS")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("fullName", "B", "email", uniqueEmail(), "phone", phone, "password", PASSWORD))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PHONE_ALREADY_REGISTERED"));
    }

    @Test
    void registerValidatesInput() throws Exception {
        mvc.perform(post("/v1/auth/register").header("X-Client-Type", "WEB")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("fullName", "", "email", "not-an-email", "phone", "12345", "password", "short"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(4)));
    }

    @Test
    void registerRequiresClientTypeHeader() throws Exception {
        mvc.perform(post("/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("fullName", "A", "email", uniqueEmail(), "password", PASSWORD))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CLIENT_TYPE"));
    }

    // ------------------------------------------------------------------ login + lockout

    @Test
    void loginWithEmailSucceedsAndWrongPasswordFailsGenerically() throws Exception {
        String email = uniqueEmail();
        register("ANDROID", email, PASSWORD).andExpect(status().isCreated());

        login("ANDROID", email, PASSWORD).andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty());

        login("ANDROID", email, "WrongPassw0rd")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));

        login("ANDROID", uniqueEmail(), "WrongPassw0rd")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void accountLocksAfterRepeatedFailures() throws Exception {
        String email = uniqueEmail();
        register("IOS", email, PASSWORD).andExpect(status().isCreated());

        for (int i = 0; i < 5; i++) {
            login("IOS", email, "WrongPassw0rd").andExpect(status().isUnauthorized());
        }
        login("IOS", email, PASSWORD)
                .andExpect(status().isLocked())
                .andExpect(jsonPath("$.code").value("ACCOUNT_LOCKED"));
    }

    // ------------------------------------------------------------------ authorization

    @Test
    void protectedEndpointRequiresValidToken() throws Exception {
        mvc.perform(get("/v1/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mvc.perform(get("/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer not.a.jwt"))
                .andExpect(status().isUnauthorized());

        String email = uniqueEmail();
        String accessToken = body(register("IOS", email, PASSWORD)).get("accessToken").asText();
        mvc.perform(get("/v1/users/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));
    }

    @Test
    void adminEndpointsAreRoleProtected() throws Exception {
        String customerToken = body(register("WEB", uniqueEmail(), PASSWORD)).get("accessToken").asText();
        mvc.perform(get("/v1/admin/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + customerToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

        String adminToken = body(login("WEB", "admin@test.local", "AdminPassword123")).get("accessToken").asText();
        mvc.perform(get("/v1/admin/users").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray());
    }

    @Test
    void adminCanPromoteUserAndUserSessionsAreRevoked() throws Exception {
        JsonNode registered = body(register("ANDROID", uniqueEmail(), PASSWORD));
        String userId = registered.at("/user/id").asText();
        String refreshToken = registered.get("refreshToken").asText();
        String adminToken = body(login("WEB", "admin@test.local", "AdminPassword123")).get("accessToken").asText();

        mvc.perform(patch("/v1/admin/users/{id}/role", userId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("role", "DELIVERY_PARTNER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("DELIVERY_PARTNER"));

        refreshMobile("ANDROID", refreshToken).andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ refresh tokens

    @Test
    void refreshRotatesTokenAndDetectsReuse() throws Exception {
        String email = uniqueEmail();
        String refresh1 = body(register("IOS", email, PASSWORD)).get("refreshToken").asText();

        JsonNode rotated = body(refreshMobile("IOS", refresh1).andExpect(status().isOk()));
        String refresh2 = rotated.get("refreshToken").asText();
        assertThat(refresh2).isNotEqualTo(refresh1);

        // Replaying the old token is treated as theft: whole session is revoked
        refreshMobile("IOS", refresh1)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_REFRESH_TOKEN"));
        refreshMobile("IOS", refresh2).andExpect(status().isUnauthorized());
    }

    @Test
    void refreshTokenIsBoundToClientType() throws Exception {
        String refresh = body(register("IOS", uniqueEmail(), PASSWORD)).get("refreshToken").asText();
        refreshMobile("ANDROID", refresh).andExpect(status().isUnauthorized());
    }

    @Test
    void refreshIgnoresStaleBearerHeader() throws Exception {
        String refresh = body(register("ANDROID", uniqueEmail(), PASSWORD)).get("refreshToken").asText();
        mvc.perform(post("/v1/auth/refresh").header("X-Client-Type", "ANDROID")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer expired.or.invalid")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json(Map.of("refreshToken", refresh))))
                .andExpect(status().isOk());
    }

    @Test
    void webClientUsesHttpOnlyCookie() throws Exception {
        MvcResult registered = register("WEB", uniqueEmail(), PASSWORD)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")))
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("SameSite=Strict")))
                .andReturn();
        Cookie cookie = registered.getResponse().getCookie("refresh_token");
        assertThat(cookie).isNotNull();

        MvcResult refreshed = mvc.perform(post("/v1/auth/refresh").header("X-Client-Type", "WEB").cookie(cookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, not(containsString("refresh_token=;"))))
                .andReturn();
        Cookie rotated = refreshed.getResponse().getCookie("refresh_token");

        mvc.perform(post("/v1/auth/logout").header("X-Client-Type", "WEB").cookie(rotated))
                .andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("Max-Age=0")));

        mvc.perform(post("/v1/auth/refresh").header("X-Client-Type", "WEB").cookie(rotated))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void logoutAllRevokesEverySession() throws Exception {
        String email = uniqueEmail();
        JsonNode first = body(register("IOS", email, PASSWORD));
        JsonNode second = body(login("IOS", email, PASSWORD));

        mvc.perform(post("/v1/auth/logout-all").header("X-Client-Type", "IOS")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + second.get("accessToken").asText()))
                .andExpect(status().isNoContent());

        refreshMobile("IOS", first.get("refreshToken").asText()).andExpect(status().isUnauthorized());
        refreshMobile("IOS", second.get("refreshToken").asText()).andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ helpers

    private ResultActions register(String clientType, String email, String password) throws Exception {
        return mvc.perform(post("/v1/auth/register")
                .header("X-Client-Type", clientType)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("fullName", "Test User", "email", email, "password", password))));
    }

    private ResultActions login(String clientType, String identifier, String password) throws Exception {
        return mvc.perform(post("/v1/auth/login")
                .header("X-Client-Type", clientType)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("identifier", identifier, "password", password))));
    }

    private ResultActions refreshMobile(String clientType, String refreshToken) throws Exception {
        return mvc.perform(post("/v1/auth/refresh")
                .header("X-Client-Type", clientType)
                .contentType(MediaType.APPLICATION_JSON)
                .content(json(Map.of("refreshToken", refreshToken))));
    }

    private JsonNode body(ResultActions actions) throws Exception {
        return objectMapper.readTree(actions.andReturn().getResponse().getContentAsString());
    }

    private String json(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }

    private static String uniqueEmail() {
        return "user-" + UUID.randomUUID() + "@example.com";
    }
}

