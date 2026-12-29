package com.delivery.merchant;

import com.delivery.storage.service.MediaStorage;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MerchantIntegrationTest {

    private static final String PASSWORD = "Str0ngPassw0rd";
    private static final String OTP = "1234";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @MockBean
    private Msg91OtpClient msg91;

    @MockBean
    private MediaStorage mediaStorage;

    @BeforeEach
    void mockMsg91() {
        when(msg91.sendOtp(anyString())).thenAnswer(inv -> "req-" + UUID.randomUUID());
        when(msg91.verifyOtp(anyString(), anyString())).thenAnswer(inv -> OTP.equals(inv.getArgument(1)));
    }

    @BeforeEach
    void mockMediaStorage() {
        when(mediaStorage.upload(any(), anyString(), anyString(), anyString(), anyBoolean())).thenAnswer(inv -> {
            String publicId = inv.getArgument(1) + "/" + UUID.randomUUID();
            String deliveryType = (boolean) inv.getArgument(4) ? "authenticated" : "upload";
            return new MediaStorage.StoredMedia("CLOUDINARY", publicId, inv.getArgument(2), deliveryType,
                    inv.getArgument(3), "https://res.cloudinary.test/" + publicId, ((byte[]) inv.getArgument(0)).length);
        });
        when(mediaStorage.privateUrl(anyString(), any(), anyString(), any()))
                .thenAnswer(inv -> "https://res.cloudinary.test/signed/" + inv.getArgument(0));
    }

    // ================================================================ food vendor

    @Test
    void registersFoodVendorAndAdminApprovesIt() throws Exception {
        Map<String, Object> body = vendorBody();
        String verificationId = (String) body.get("phoneVerificationId");
        body.put("cuisines", List.of(" North  Indian ", "Chinese", "north indian"));
        body.put("bankAccount", Map.of("accountHolderName", "Spice Garden Foods", "accountNumber", "123456789012",
                "ifsc", "hdfc0001234"));
        body.put("documents", List.of(Map.of("documentType", "FSSAI_LICENCE",
                "fileId", upload(verificationId, null, "REGISTRATION_DOCUMENT"),
                "documentNumber", body.get("fssaiLicenceNumber"))));
        body.put("logoFileId", upload(verificationId, null, "BUSINESS_LOGO"));
        body.put("coverImageFileId", upload(verificationId, null, "BUSINESS_IMAGE"));

        JsonNode registered = objectMapper.readTree(postJson("/v1/food-vendors/register", "ANDROID", body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.user.role").value("FOOD_VENDOR"))
                .andExpect(jsonPath("$.user.phoneVerified").value(true))
                .andExpect(jsonPath("$.vendor.outletName").value("Spice Garden - HSR Layout"))
                .andExpect(jsonPath("$.vendor.vendorType").value("RESTAURANT"))
                .andExpect(jsonPath("$.vendor.cuisines.length()").value(2))
                .andExpect(jsonPath("$.vendor.cuisines[0]").value("North Indian"))
                .andExpect(jsonPath("$.vendor.pan").value("ABCDE1234F"))
                .andExpect(jsonPath("$.vendor.latitude").value(12.9116))
                .andExpect(jsonPath("$.vendor.acceptingOrders").value(false))
                .andExpect(jsonPath("$.vendor.verificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.vendor.bankAccount.accountNumber").value("XXXXXXXX9012"))
                .andExpect(jsonPath("$.vendor.documents.length()").value(1))
                .andExpect(jsonPath("$.vendor.documents[0].fileUrl", startsWith("https://res.cloudinary.test/signed/")))
                .andExpect(jsonPath("$.vendor.logoUrl", startsWith("https://res.cloudinary.test/")))
                .andExpect(jsonPath("$.vendor.coverImageUrl", startsWith("https://res.cloudinary.test/")))
                .andReturn().getResponse().getContentAsString());
        String token = registered.get("accessToken").asText();
        String vendorId = registered.get("vendor").get("id").asText();
        String documentId = registered.get("vendor").get("documents").get(0).get("id").asText();
        String oldLogoUrl = registered.get("vendor").get("logoUrl").asText();

        // the Cloudinary URLs are stored on the vendor and document rows for reference
        Map<String, Object> vendorRow = jdbc.queryForMap(
                "select logo_url, cover_image_url from food_vendors where id = ?::uuid", vendorId);
        assertEquals(oldLogoUrl, vendorRow.get("logo_url"));
        assertEquals(registered.get("vendor").get("coverImageUrl").asText(), vendorRow.get("cover_image_url"));
        String documentUrl = jdbc.queryForObject(
                "select d.file_url from food_vendor_documents d join stored_files f on f.id = d.file_id "
                        + "where d.id = ?::uuid and d.file_url = f.secure_url", String.class, documentId);
        assertTrue(documentUrl.startsWith("https://res.cloudinary.test/"));

        call(get("/v1/food-vendors/me"), token, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vendor.id").value(vendorId));

        String menuId = objectMapper.readTree(call(post("/v1/food-vendors/me/documents"), token,
                        Map.of("documentType", "MENU", "fileId", upload(null, token, "REGISTRATION_DOCUMENT")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.documentType").value("MENU"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        // replace the logo; an image uploaded for another purpose is rejected
        call(put("/v1/food-vendors/me/images"), token,
                Map.of("logoFileId", upload(null, token, "BUSINESS_IMAGE")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_FILE_REFERENCE"));
        String newLogoUrl = objectMapper.readTree(call(put("/v1/food-vendors/me/images"), token,
                        Map.of("logoFileId", upload(null, token, "BUSINESS_LOGO")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).get("vendor").get("logoUrl").asText();
        assertNotEquals(oldLogoUrl, newLogoUrl);
        assertEquals(newLogoUrl, jdbc.queryForObject(
                "select logo_url from food_vendors where id = ?::uuid", String.class, vendorId));

        // pending: can see the status but cannot open for orders
        call(get("/v1/me/onboarding-status"), token, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountType").value("FOOD_VENDOR"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.canOperate").value(false))
                .andExpect(jsonPath("$.documents.pending").value(2));
        call(patch("/v1/food-vendors/me/accepting-orders"), token, Map.of("acceptingOrders", true))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_ACTIVE"));

        String admin = adminToken();
        call(patch("/v1/admin/food-vendors/" + vendorId + "/documents/" + documentId), admin,
                Map.of("status", "VERIFIED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("VERIFIED"));
        // the menu is still pending review
        call(patch("/v1/admin/food-vendors/" + vendorId + "/verification"), admin, Map.of("status", "ACTIVE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DOCUMENTS_PENDING_REVIEW"));
        call(patch("/v1/admin/food-vendors/" + vendorId + "/documents/" + menuId), admin,
                Map.of("status", "VERIFIED"))
                .andExpect(status().isOk());
        call(patch("/v1/admin/food-vendors/" + vendorId + "/verification"), admin, Map.of("status", "ACTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vendor.verificationStatus").value("ACTIVE"));
        call(get("/v1/me/onboarding-status"), token, null)
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.canOperate").value(true));

        call(patch("/v1/food-vendors/me/accepting-orders"), token, Map.of("acceptingOrders", true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vendor.acceptingOrders").value(true));

        // suspension closes the outlet
        call(patch("/v1/admin/food-vendors/" + vendorId + "/verification"), admin,
                Map.of("status", "SUSPENDED", "note", "FSSAI licence expired"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vendor.acceptingOrders").value(false));

        call(get("/v1/admin/food-vendors?status=SUSPENDED&size=100"), admin, null).andExpect(status().isOk());

        // same FSSAI licence again -> conflict
        Map<String, Object> duplicate = vendorBody();
        duplicate.put("fssaiLicenceNumber", body.get("fssaiLicenceNumber"));
        postJson("/v1/food-vendors/register", "ANDROID", duplicate)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FSSAI_LICENCE_ALREADY_REGISTERED"));
    }

    @Test
    void validatesFoodVendorRegistration() throws Exception {
        Map<String, Object> body = vendorBody();
        body.put("phoneVerificationId", UUID.randomUUID().toString());
        postJson("/v1/food-vendors/register", "ANDROID", body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PHONE_VERIFICATION_REQUIRED"));

        Map<String, Object> invalid = vendorBody();
        invalid.put("fssaiLicenceNumber", "1234");
        invalid.put("cuisines", List.of());
        invalid.put("openingTime", "10:00");
        invalid.remove("closingTime");
        postJson("/v1/food-vendors/register", "ANDROID", invalid)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.length()").value(3));

        // 24 hours (no opening / closing time) is allowed
        Map<String, Object> allDay = vendorBody();
        allDay.remove("openingTime");
        allDay.remove("closingTime");
        postJson("/v1/food-vendors/register", "ANDROID", allDay)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.vendor.openingTime").doesNotExist());
    }

    // ================================================================ fulfilment center

    @Test
    void registersFulfilmentCenterAndAdminApprovesIt() throws Exception {
        Map<String, Object> body = centerBody();
        String verificationId = (String) body.get("phoneVerificationId");
        body.put("documents", List.of(Map.of("documentType", "FIRE_NOC",
                "fileId", upload(verificationId, null, "REGISTRATION_DOCUMENT"),
                "expiresOn", LocalDate.now().plusYears(1).toString())));
        body.put("imageFileId", upload(verificationId, null, "BUSINESS_IMAGE"));

        JsonNode registered = objectMapper.readTree(postJson("/v1/fulfilment-centers/register", "IOS", body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("FULFILMENT_CENTER"))
                .andExpect(jsonPath("$.center.centerCode", startsWith("FC")))
                .andExpect(jsonPath("$.center.centerName").value("QuickMart HSR Layout"))
                .andExpect(jsonPath("$.center.serviceRadiusKm").value(3.0))
                .andExpect(jsonPath("$.center.hasChilledStorage").value(true))
                .andExpect(jsonPath("$.center.hasFrozenStorage").value(false))
                .andExpect(jsonPath("$.center.gstin").value(((String) body.get("gstin")).toUpperCase()))
                .andExpect(jsonPath("$.center.verificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.center.acceptingOrders").value(false))
                .andExpect(jsonPath("$.center.documents[0].documentType").value("FIRE_NOC"))
                .andExpect(jsonPath("$.center.imageUrl", startsWith("https://res.cloudinary.test/")))
                .andReturn().getResponse().getContentAsString());
        String token = registered.get("accessToken").asText();
        String centerId = registered.get("center").get("id").asText();
        String fireNocId = registered.get("center").get("documents").get(0).get("id").asText();

        call(get("/v1/fulfilment-centers/me"), token, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.center.id").value(centerId));

        call(put("/v1/fulfilment-centers/me/image"), token,
                Map.of("fileId", upload(null, token, "BUSINESS_IMAGE")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.center.imageUrl", startsWith("https://res.cloudinary.test/")));

        call(patch("/v1/fulfilment-centers/me/accepting-orders"), token, Map.of("acceptingOrders", true))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_ACTIVE"));

        String admin = adminToken();
        call(get("/v1/admin/onboarding/pending-summary"), admin, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fulfilmentCenters").isNumber());
        call(patch("/v1/admin/fulfilment-centers/" + centerId + "/documents/" + fireNocId), admin,
                Map.of("status", "VERIFIED"))
                .andExpect(status().isOk());
        call(patch("/v1/admin/fulfilment-centers/" + centerId + "/verification"), admin,
                Map.of("status", "ACTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.center.verificationStatus").value("ACTIVE"));

        call(patch("/v1/fulfilment-centers/me/accepting-orders"), token, Map.of("acceptingOrders", true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.center.acceptingOrders").value(true));

        // the FSSAI licence of a fulfilment center cannot be reused by a food vendor
        Map<String, Object> vendor = vendorBody();
        vendor.put("fssaiLicenceNumber", body.get("fssaiLicenceNumber"));
        postJson("/v1/food-vendors/register", "ANDROID", vendor)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("FSSAI_LICENCE_ALREADY_REGISTERED"));
    }

    @Test
    void validatesFulfilmentCenterRegistration() throws Exception {
        Map<String, Object> invalid = centerBody();
        invalid.remove("gstin");
        invalid.put("serviceRadiusKm", 25);
        invalid.put("latitude", 120);
        postJson("/v1/fulfilment-centers/register", "ANDROID", invalid)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.length()").value(3));
    }

    @Test
    void merchantEndpointsAreRestrictedByRole() throws Exception {
        String vendor = tokenOf(postJson("/v1/food-vendors/register", "ANDROID", vendorBody()));
        String center = tokenOf(postJson("/v1/fulfilment-centers/register", "ANDROID", centerBody()));

        mvc.perform(get("/v1/food-vendors/me")).andExpect(status().isUnauthorized());
        call(get("/v1/fulfilment-centers/me"), vendor, null).andExpect(status().isForbidden());
        call(get("/v1/food-vendors/me"), center, null).andExpect(status().isForbidden());
        call(get("/v1/admin/food-vendors"), vendor, null).andExpect(status().isForbidden());
        call(get("/v1/delivery-partners/me"), center, null).andExpect(status().isForbidden());
        call(get("/v1/admin/fulfilment-centers/" + UUID.randomUUID()), adminToken(), null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("FULFILMENT_CENTER_NOT_FOUND"));
    }

    // ================================================================ helpers

    private Map<String, Object> vendorBody() throws Exception {
        Map<String, Object> body = accountBody("vendor");
        body.put("fullName", "Priya Sharma");
        body.put("outletName", "Spice Garden - HSR Layout");
        body.put("vendorType", "RESTAURANT");
        body.put("foodPreference", "VEG_AND_NON_VEG");
        body.put("cuisines", List.of("North Indian", "Biryani"));
        body.put("avgPreparationMinutes", 20);
        body.put("minOrderAmount", 149);
        body.put("packagingCharge", 15);
        body.put("legalName", "Spice Garden Foods Pvt Ltd");
        body.put("businessType", "PRIVATE_LIMITED");
        body.put("openingTime", "10:00");
        body.put("closingTime", "23:00");
        return body;
    }

    private Map<String, Object> centerBody() throws Exception {
        Map<String, Object> body = accountBody("center");
        body.put("fullName", "Rahul Verma");
        body.put("centerName", "QuickMart HSR Layout");
        body.put("serviceRadiusKm", 3.0);
        body.put("storageAreaSqFt", 3500);
        body.put("hasChilledStorage", true);
        body.put("avgDispatchMinutes", 3);
        body.put("maxOrdersPerHour", 250);
        body.put("legalName", "QuickMart Retail Pvt Ltd");
        body.put("businessType", "PRIVATE_LIMITED");
        body.put("gstin", uniqueGstin().toLowerCase());
        body.put("openingTime", "06:00");
        body.put("closingTime", "02:00");
        return body;
    }

    private Map<String, Object> accountBody(String prefix) throws Exception {
        String phone = uniquePhone();
        Map<String, Object> body = new HashMap<>();
        body.put("email", prefix + "-" + UUID.randomUUID() + "@example.com");
        body.put("phone", phone);
        body.put("phoneVerificationId", verifyPhone(phone));
        body.put("password", PASSWORD);
        body.put("pan", "abcde1234f");
        body.put("fssaiLicenceNumber", uniqueFssai());
        body.put("fssaiLicenceExpiresOn", LocalDate.now().plusYears(2).toString());
        body.put("address", Map.of("addressLine1", "No. 12, HSR Layout", "city", "Bengaluru",
                "state", "Karnataka", "postalCode", "560102"));
        body.put("latitude", 12.9116);
        body.put("longitude", 77.6389);
        body.put("acceptTerms", true);
        return body;
    }

    private String verifyPhone(String phone) throws Exception {
        String id = objectMapper.readTree(mvc.perform(post("/v1/phone-verification/send")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("phone", phone))))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("verificationId").asText();
        mvc.perform(post("/v1/phone-verification/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("verificationId", id, "otp", OTP))))
                .andExpect(status().isOk());
        return id;
    }

    private String adminToken() throws Exception {
        return tokenOf(mvc.perform(post("/v1/auth/login")
                .header("X-Client-Type", "WEB")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                        Map.of("identifier", "admin@test.local", "password", "AdminPassword123")))));
    }

    private ResultActions postJson(String url, String clientType, Object body) throws Exception {
        return mvc.perform(post(url)
                .header("X-Client-Type", clientType)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    private ResultActions call(MockHttpServletRequestBuilder request, String token, Object body) throws Exception {
        request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
        }
        return mvc.perform(request);
    }

    private String tokenOf(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString()).get("accessToken").asText();
    }

    /** Uploads a file (PDF for documents, JPEG otherwise) during registration (token null) or as a signed-in user. */
    private String upload(String phoneVerificationId, String token, String purpose) throws Exception {
        boolean document = "REGISTRATION_DOCUMENT".equals(purpose);
        byte[] content = document
                ? "%PDF-1.4 test document".getBytes(StandardCharsets.US_ASCII)
                : new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F'};
        MockMultipartFile file = new MockMultipartFile("file", document ? "doc.pdf" : "image.jpg",
                document ? "application/pdf" : "image/jpeg", content);
        MockMultipartHttpServletRequestBuilder request = token == null
                ? multipart("/v1/uploads/registration")
                : multipart("/v1/uploads");
        request.file(file).param("purpose", purpose);
        if (token == null) {
            request.param("phoneVerificationId", phoneVerificationId);
        } else {
            request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        }
        return objectMapper.readTree(mvc.perform(request)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString()).get("fileId").asText();
    }

    private static String uniquePhone() {
        return "+9196" + String.format("%08d", ThreadLocalRandom.current().nextInt(100_000_000));
    }

    private static String uniqueFssai() {
        return String.format("%014d", ThreadLocalRandom.current().nextLong(10_000_000_000_000L, 99_999_999_999_999L));
    }

    private static String uniqueGstin() {
        StringBuilder letters = new StringBuilder();
        for (int i = 0; i < 5; i++) {
            letters.append((char) ('A' + ThreadLocalRandom.current().nextInt(26)));
        }
        return "29" + letters + String.format("%04d", ThreadLocalRandom.current().nextInt(10_000)) + "F1Z5";
    }
}

