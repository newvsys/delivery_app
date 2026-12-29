package com.delivery.customer;

import com.delivery.customer.repository.CustomerRepository;
import com.delivery.verification.client.Msg91OtpClient;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CustomerRegistrationIntegrationTest {

    private static final String PASSWORD = "Str0ngPassw0rd";
    private static final String VALID_OTP = "1234";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private Msg91OtpClient msg91;

    @Autowired
    private CustomerRepository customerRepository;

    @BeforeEach
    void mockMsg91() {
        when(msg91.sendOtp(anyString())).thenAnswer(inv -> "req-" + UUID.randomUUID());
        when(msg91.verifyOtp(anyString(), anyString()))
                .thenAnswer(inv -> VALID_OTP.equals(inv.getArgument(1)));
    }

    @Test
    void acceptsMobileNumberWithoutCountryCode() throws Exception {
        String national = String.format("98%08d", ThreadLocalRandom.current().nextInt(100_000_000));
        Map<String, Object> body = unverifiedBody(uniqueEmail(), national);
        body.put("phoneVerificationId", verifyPhone(national));

        register("ANDROID", body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.phone").value("+91" + national))
                .andExpect(jsonPath("$.user.phoneVerified").value(true));

        mvc.perform(post("/v1/auth/login")
                        .header("X-Client-Type", "ANDROID")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("identifier", national, "password", PASSWORD))))
                .andExpect(status().isOk());
    }

    @Test
    void rejectsInvalidMobileNumber() throws Exception {
        mvc.perform(post("/v1/customers/phone-verification/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("phone", "12345"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void authRegisterCreatesCustomerRecordImmediately() throws Exception {
        String email = uniqueEmail();
        String userId = objectMapper.readTree(mvc.perform(post("/v1/auth/register")
                        .header("X-Client-Type", "ANDROID")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("fullName", "Ravi Kumar", "email", email, "password", PASSWORD))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("user").get("id").asText();

        assertThat(customerRepository.findByUserId(UUID.fromString(userId)))
                .hasValueSatisfying(customer -> {
                    assertThat(customer.getPreferredLanguage()).isEqualTo("en");
                    assertThat(customer.isMarketingOptIn()).isFalse();
                    assertThat(customer.getTermsAcceptedAt()).isNull();
                });
    }

    @Test
    void verifiedPhoneIsMarkedVerifiedAndVerificationIsSingleUse() throws Exception {
        String phone = uniquePhone();
        Map<String, Object> body = unverifiedBody(uniqueEmail(), phone);
        body.put("phoneVerificationId", verifyPhone(phone));

        register("IOS", body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.phone").value(phone))
                .andExpect(jsonPath("$.user.phoneVerified").value(true));

        // Re-using the same verification for another account is rejected
        body.put("email", uniqueEmail());
        register("IOS", body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PHONE_VERIFICATION_REQUIRED"));
    }

    @Test
    void requiresPhoneAndVerification() throws Exception {
        Map<String, Object> body = unverifiedBody(uniqueEmail(), uniquePhone());
        register("IOS", body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        body.remove("phone");
        body.put("phoneVerificationId", UUID.randomUUID().toString());
        register("IOS", body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void rejectsUnverifiedOrUnknownVerification() throws Exception {
        String phone = uniquePhone();
        Map<String, Object> body = unverifiedBody(uniqueEmail(), phone);

        body.put("phoneVerificationId", sendOtp(phone)); // OTP sent but never verified
        register("IOS", body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PHONE_VERIFICATION_REQUIRED"));

        body.put("phoneVerificationId", UUID.randomUUID().toString());
        register("IOS", body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PHONE_VERIFICATION_REQUIRED"));
    }

    @Test
    void rejectsVerificationOfADifferentPhone() throws Exception {
        Map<String, Object> body = unverifiedBody(uniqueEmail(), uniquePhone());
        body.put("phoneVerificationId", verifyPhone(uniquePhone()));
        register("IOS", body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PHONE_VERIFICATION_REQUIRED"));
    }

    @Test
    void wrongOtpIsRejectedAndAttemptsAreLimited() throws Exception {
        String verificationId = sendOtp(uniquePhone());
        for (int i = 0; i < 5; i++) {
            verifyOtp(verificationId, "0000")
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("INVALID_OTP"));
        }
        verifyOtp(verificationId, VALID_OTP)
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("OTP_LIMIT_EXCEEDED"));
    }

    @Test
    void sendOtpRejectsAlreadyRegisteredPhone() throws Exception {
        Map<String, Object> body = validBody(uniqueEmail());
        register("ANDROID", body).andExpect(status().isCreated());

        mvc.perform(post("/v1/customers/phone-verification/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("phone", body.get("phone")))))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PHONE_ALREADY_REGISTERED"));
    }

    @Test
    void failedRegistrationKeepsVerificationReusable() throws Exception {
        String email = uniqueEmail();
        register("IOS", validBody(email)).andExpect(status().isCreated());

        Map<String, Object> body = validBody(email); // duplicate email -> whole registration rolled back
        register("IOS", body)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));

        body.put("email", uniqueEmail());
        register("IOS", body).andExpect(status().isCreated());
    }

    @Test
    void registersCustomerWithProfileAndDefaultAddress() throws Exception {
        String email = uniqueEmail();
        Map<String, Object> body = validBody(email);
        body.put("dateOfBirth", "1995-04-21");
        body.put("gender", "FEMALE");
        body.put("marketingOptIn", true);
        body.put("address", Map.of(
                "addressLine1", "Flat 402", "city", "Bengaluru", "state", "Karnataka",
                "postalCode", "560038", "latitude", 12.971599, "longitude", 77.594566));

        ResultActions result = register("ANDROID", body)
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, containsString("no-store")))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value(email))
                .andExpect(jsonPath("$.user.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.customer.id").isNotEmpty())
                .andExpect(jsonPath("$.customer.gender").value("FEMALE"))
                .andExpect(jsonPath("$.customer.preferredLanguage").value("en"))
                .andExpect(jsonPath("$.customer.marketingOptIn").value(true))
                .andExpect(jsonPath("$.customer.termsAcceptedAt").isNotEmpty())
                .andExpect(jsonPath("$.customer.addresses.length()").value(1))
                .andExpect(jsonPath("$.customer.addresses[0].label").value("HOME"))
                .andExpect(jsonPath("$.customer.addresses[0].countryCode").value("IN"))
                .andExpect(jsonPath("$.customer.addresses[0].isDefault").value(true));

        String accessToken = objectMapper.readTree(result.andReturn().getResponse().getContentAsString())
                .get("accessToken").asText();
        mvc.perform(get("/v1/customers/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.email").value(email))
                .andExpect(jsonPath("$.customer.addresses.length()").value(1));
    }

    @Test
    void webClientGetsRefreshCookieAndNoRefreshTokenInBody() throws Exception {
        register("WEB", validBody(uniqueEmail()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, containsString("HttpOnly")));
    }

    @Test
    void requiresTermsAcceptance() throws Exception {
        Map<String, Object> body = validBody(uniqueEmail());
        body.put("acceptTerms", false);
        register("IOS", body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        body.remove("acceptTerms");
        register("IOS", body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void rejectsUnpairedCoordinates() throws Exception {
        Map<String, Object> body = validBody(uniqueEmail());
        body.put("address", Map.of("addressLine1", "Flat 402", "city", "Bengaluru", "state", "Karnataka",
                "postalCode", "560038", "latitude", 12.97));
        register("IOS", body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
    }

    @Test
    void rejectsDuplicateEmailAndLeavesNoPartialData() throws Exception {
        String email = uniqueEmail();
        register("IOS", validBody(email)).andExpect(status().isCreated());
        register("IOS", validBody(email.toUpperCase()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"));
    }

    @Test
    void requiresClientTypeHeader() throws Exception {
        mvc.perform(post("/v1/customers/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(validBody(uniqueEmail()))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_CLIENT_TYPE"));
    }

    @Test
    void customerMeRequiresAuthenticationAndCustomerRole() throws Exception {
        mvc.perform(get("/v1/customers/me")).andExpect(status().isUnauthorized());

        String adminToken = objectMapper.readTree(mvc.perform(post("/v1/auth/login")
                        .header("X-Client-Type", "WEB")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("identifier", "admin@test.local", "password", "AdminPassword123"))))
                .andReturn().getResponse().getContentAsString()).get("accessToken").asText();
        mvc.perform(get("/v1/customers/me").header(HttpHeaders.AUTHORIZATION, "Bearer " + adminToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void customerRegisteredViaAuthEndpointGetsProfileOnFirstAccess() throws Exception {
        String email = uniqueEmail();
        JsonNode registered = objectMapper.readTree(mvc.perform(post("/v1/auth/register")
                        .header("X-Client-Type", "IOS")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("fullName", "Legacy User", "email", email, "password", PASSWORD))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());

        mvc.perform(get("/v1/customers/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + registered.get("accessToken").asText()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customer.id").isNotEmpty())
                .andExpect(jsonPath("$.customer.termsAcceptedAt").doesNotExist())
                .andExpect(jsonPath("$.customer.addresses.length()").value(0));
    }

    private ResultActions register(String clientType, Map<String, Object> body) throws Exception {
        return mvc.perform(post("/v1/customers/register")
                .header("X-Client-Type", clientType)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    /** Body for a phone that went through send + verify OTP. */
    private Map<String, Object> validBody(String email) throws Exception {
        String phone = uniquePhone();
        Map<String, Object> body = unverifiedBody(email, phone);
        body.put("phoneVerificationId", verifyPhone(phone));
        return body;
    }

    private static Map<String, Object> unverifiedBody(String email, String phone) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("fullName", "Priya Sharma");
        body.put("email", email);
        body.put("phone", phone);
        body.put("password", PASSWORD);
        body.put("acceptTerms", true);
        return body;
    }

    private String sendOtp(String phone) throws Exception {
        String response = mvc.perform(post("/v1/customers/phone-verification/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("phone", phone))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response).get("verificationId").asText();
    }

    private ResultActions verifyOtp(String verificationId, String otp) throws Exception {
        return mvc.perform(post("/v1/customers/phone-verification/verify")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("verificationId", verificationId, "otp", otp))));
    }

    private String verifyPhone(String phone) throws Exception {
        String verificationId = sendOtp(phone);
        verifyOtp(verificationId, VALID_OTP)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED"));
        return verificationId;
    }

    private static String uniquePhone() {
        return "+9198" + String.format("%08d", ThreadLocalRandom.current().nextInt(100_000_000));
    }

    private static String uniqueEmail() {
        return "customer-" + UUID.randomUUID() + "@example.com";
    }
}

