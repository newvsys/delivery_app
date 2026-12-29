package com.delivery.auth;

import com.delivery.verification.client.Msg91OtpClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.endsWith;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OtpAuthIntegrationTest {

    private static final String OTP = "1234";
    private static final String PASSWORD = "Old-Passw0rd";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private Msg91OtpClient msg91;

    @BeforeEach
    void mocks() {
        when(msg91.sendOtp(anyString())).thenAnswer(inv -> "req-" + UUID.randomUUID());
        when(msg91.verifyOtp(anyString(), anyString())).thenAnswer(inv -> OTP.equals(inv.getArgument(1)));
    }

    @Test
    void loginWithOtp() throws Exception {
        String phone = randomPhone();
        register(phone);

        String verificationId = json(call("/v1/auth/login/otp/send", Map.of("phone", phone))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.maskedPhone", endsWith(phone.substring(6))))
                .andExpect(jsonPath("$.maskedPhone").value("+91******" + phone.substring(6)))
                .andExpect(jsonPath("$.expiresAt").exists()))
                .get("verificationId").asText();

        call("/v1/auth/login/otp/verify", Map.of("verificationId", verificationId, "otp", "9999"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_OTP"));

        call("/v1/auth/login/otp/verify", Map.of("verificationId", verificationId, "otp", OTP))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").exists())
                .andExpect(jsonPath("$.refreshToken").exists())
                .andExpect(jsonPath("$.user.phone").value("+91" + phone));

        // single use
        call("/v1/auth/login/otp/verify", Map.of("verificationId", verificationId, "otp", OTP))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PHONE_VERIFICATION_EXPIRED"));
    }

    @Test
    void loginOtpRequiresRegisteredNumberAndMatchingPurpose() throws Exception {
        String unknown = randomPhone();
        call("/v1/auth/login/otp/send", Map.of("phone", unknown))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_REGISTERED"));

        // a registration OTP cannot be used to sign in
        String registrationId = json(call("/v1/phone-verification/send", Map.of("phone", unknown))
                .andExpect(status().isCreated())).get("verificationId").asText();
        call("/v1/auth/login/otp/verify", Map.of("verificationId", registrationId, "otp", OTP))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PHONE_VERIFICATION_NOT_FOUND"));
    }

    @Test
    void forgotPasswordWithOtp() throws Exception {
        String phone = randomPhone();
        String email = register(phone);
        String oldRefreshToken = json(login(email, PASSWORD).andExpect(status().isOk()))
                .get("refreshToken").asText();

        // identifier may be the e-mail; the OTP goes to the account's mobile
        String verificationId = json(call("/v1/auth/password/forgot", Map.of("identifier", email))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.maskedPhone").value("+91******" + phone.substring(6))))
                .get("verificationId").asText();

        // a password-reset OTP cannot be used to sign in
        call("/v1/auth/login/otp/verify", Map.of("verificationId", verificationId, "otp", OTP))
                .andExpect(status().isNotFound());

        call("/v1/auth/password/reset", Map.of("verificationId", verificationId, "otp", "0000",
                "newPassword", "New-Passw0rd"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_OTP"));

        call("/v1/auth/password/reset", Map.of("verificationId", verificationId, "otp", OTP,
                "newPassword", "short"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        call("/v1/auth/password/reset", Map.of("verificationId", verificationId, "otp", OTP,
                "newPassword", "New-Passw0rd"))
                .andExpect(status().isNoContent());

        login(email, PASSWORD).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
        login(phone, "New-Passw0rd").andExpect(status().isOk());

        // all earlier sessions are signed out
        call("/v1/auth/refresh", Map.of("refreshToken", oldRefreshToken))
                .andExpect(status().isUnauthorized());

        // the OTP is single use
        call("/v1/auth/password/reset", Map.of("verificationId", verificationId, "otp", OTP,
                "newPassword", "Other-Passw0rd"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PHONE_VERIFICATION_EXPIRED"));

        call("/v1/auth/password/forgot", Map.of("identifier", "nobody-" + UUID.randomUUID() + "@example.com"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_REGISTERED"));
    }

    @Test
    void forgotPasswordNeedsAMobileNumber() throws Exception {
        String email = "nophone-" + UUID.randomUUID() + "@example.com";
        call("/v1/auth/register", Map.of("fullName", "No Phone", "email", email, "password", PASSWORD))
                .andExpect(status().isCreated());
        call("/v1/auth/password/forgot", Map.of("identifier", email))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ACCOUNT_HAS_NO_PHONE"));
    }

    private String register(String phone) throws Exception {
        String email = "otp-" + UUID.randomUUID() + "@example.com";
        call("/v1/auth/register", Map.of("fullName", "Otp User", "email", email, "phone", phone,
                "password", PASSWORD))
                .andExpect(status().isCreated());
        return email;
    }

    private ResultActions login(String identifier, String password) throws Exception {
        return call("/v1/auth/login", Map.of("identifier", identifier, "password", password));
    }

    private ResultActions call(String path, Object body) throws Exception {
        return mvc.perform(post(path)
                .header("X-Client-Type", "ANDROID")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    private JsonNode json(ResultActions result) throws Exception {
        String body = result.andReturn().getResponse().getContentAsString();
        assertThat(body).isNotBlank();
        return objectMapper.readTree(body);
    }

    /** Random Indian mobile number (10 digits starting with 6-9). */
    private static String randomPhone() {
        return "9" + String.format("%09d", ThreadLocalRandom.current().nextLong(1_000_000_000L));
    }
}

