package com.delivery.fleet;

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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
class DeliveryFleetIntegrationTest {

    private static final String PASSWORD = "Str0ngPassw0rd";
    private static final String OTP = "1234";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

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

    // ================================================================ delivery partner

    @Test
    void registersDeliveryPartnerPendingVerification() throws Exception {
        Map<String, Object> body = partnerBody();
        body.put("bankAccount", Map.of("accountHolderName", "Speedy Logistics", "accountNumber", "123456789012",
                "ifsc", "hdfc0001234"));
        body.put("documents", List.of(Map.of("documentType", "GST_CERTIFICATE",
                "fileId", uploadForRegistration(body), "documentNumber", body.get("gstin"))));

        String json = postJson("/v1/delivery-partners/register", "ANDROID", body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.refreshToken").isNotEmpty())
                .andExpect(jsonPath("$.user.role").value("DELIVERY_PARTNER"))
                .andExpect(jsonPath("$.user.phoneVerified").value(true))
                .andExpect(jsonPath("$.partner.partnerCode", startsWith("DP")))
                .andExpect(jsonPath("$.partner.verificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.partner.pan").value("ABCDE1234F"))
                .andExpect(jsonPath("$.partner.address.countryCode").value("IN"))
                .andExpect(jsonPath("$.partner.bankAccount.accountNumber").value("XXXXXXXX9012"))
                .andExpect(jsonPath("$.partner.bankAccount.ifsc").value("HDFC0001234"))
                .andExpect(jsonPath("$.partner.documents.length()").value(1))
                .andExpect(jsonPath("$.partner.documents[0].status").value("PENDING"))
                .andExpect(jsonPath("$.partner.documents[0].contentType").value("application/pdf"))
                .andExpect(jsonPath("$.partner.documents[0].fileUrl", startsWith("https://res.cloudinary.test/signed/")))
                .andReturn().getResponse().getContentAsString();
        String token = objectMapper.readTree(json).get("accessToken").asText();

        call(get("/v1/delivery-partners/me"), token, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.partner.businessName").value("Speedy Logistics Pvt Ltd"));

        String panFile = uploadAsUser(token, "REGISTRATION_DOCUMENT");
        call(post("/v1/delivery-partners/me/documents"), token,
                Map.of("documentType", "PAN_CARD", "fileId", panFile))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.documentType").value("PAN_CARD"))
                .andExpect(jsonPath("$.fileId").value(panFile));

        // an upload can only be used once
        call(post("/v1/delivery-partners/me/documents"), token,
                Map.of("documentType", "PAN_CARD", "fileId", panFile))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_FILE_REFERENCE"));

        // same GSTIN again -> conflict
        Map<String, Object> duplicate = partnerBody();
        duplicate.put("gstin", body.get("gstin"));
        postJson("/v1/delivery-partners/register", "ANDROID", duplicate)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("GSTIN_ALREADY_REGISTERED"));
    }

    @Test
    void partnerRegistrationRequiresVerifiedPhoneAndValidData() throws Exception {
        Map<String, Object> body = partnerBody();
        body.put("phoneVerificationId", UUID.randomUUID().toString());
        postJson("/v1/delivery-partners/register", "ANDROID", body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("PHONE_VERIFICATION_REQUIRED"));

        Map<String, Object> invalid = partnerBody();
        invalid.put("pan", "12345");
        invalid.put("gstin", "NOTAGSTIN");
        invalid.remove("businessType");
        postJson("/v1/delivery-partners/register", "ANDROID", invalid)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.length()").value(3));
    }

    // ================================================================ delivery person

    @Test
    void registersRiderWithVehicleDocumentsAndPartnerRequest() throws Exception {
        Partner partner = approvedPartner();
        String registration = uniqueRegistration();

        Map<String, Object> body = riderBody();
        body.put("vehicle", Map.of("vehicleType", "SCOOTER", "registrationNumber", registration.toLowerCase(),
                "make", "Honda", "model", "Activa"));
        body.put("documents", List.of(
                Map.of("documentType", "AADHAAR", "documentNumber", "1234 5678 9012",
                        "fileId", uploadForRegistration(body)),
                Map.of("documentType", "DRIVING_LICENCE", "documentNumber", "KA0120200012345",
                        "fileId", uploadForRegistration(body),
                        "expiresOn", LocalDate.now().plusYears(5).toString())));
        body.put("profilePhotoFileId", upload((String) body.get("phoneVerificationId"), null, "PROFILE_PHOTO"));
        body.put("partnerCode", partner.code().toLowerCase());

        String json = postJson("/v1/delivery-persons/register", "IOS", body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("DELIVERY_PERSON"))
                .andExpect(jsonPath("$.deliveryPerson.verificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.deliveryPerson.availabilityStatus").value("OFFLINE"))
                .andExpect(jsonPath("$.deliveryPerson.profilePhotoUrl", startsWith("https://res.cloudinary.test/")))
                .andExpect(jsonPath("$.deliveryPerson.vehicles[0].registrationNumber")
                        .value(registration.replace(" ", "")))
                .andExpect(jsonPath("$.deliveryPerson.documents[0].documentNumber").value("XXXXXXXX9012"))
                .andExpect(jsonPath("$.deliveryPerson.partners[0].partnerCode").value(partner.code()))
                .andExpect(jsonPath("$.deliveryPerson.partners[0].status").value("PENDING"))
                .andReturn().getResponse().getContentAsString();
        String riderToken = objectMapper.readTree(json).get("accessToken").asText();

        // partner sees the request and approves it
        String associationId = objectMapper.readTree(call(get("/v1/delivery-partners/me/riders?status=PENDING"),
                        partner.token(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].fullName").value("Arjun Singh"))
                .andReturn().getResponse().getContentAsString()).get("content").get(0).get("associationId").asText();

        call(patch("/v1/delivery-partners/me/riders/" + associationId), partner.token(), Map.of("status", "ACTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.joinedAt").isNotEmpty());

        call(get("/v1/delivery-persons/me"), riderToken, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deliveryPerson.partners[0].status").value("ACTIVE"));

        // replace the profile photo with a new upload
        String newPhoto = uploadAsUser(riderToken, "PROFILE_PHOTO");
        call(put("/v1/delivery-persons/me/profile-photo"), riderToken, Map.of("fileId", newPhoto))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deliveryPerson.profilePhotoUrl", startsWith("https://res.cloudinary.test/")));

        // a PENDING -> ACTIVE transition cannot be repeated; ACTIVE -> ENDED removes the rider
        call(patch("/v1/delivery-partners/me/riders/" + associationId), partner.token(), Map.of("status", "REJECTED"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("OPERATION_NOT_ALLOWED"));
        call(patch("/v1/delivery-partners/me/riders/" + associationId), partner.token(), Map.of("status", "ENDED"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ENDED"));
    }

    @Test
    void validatesRiderRegistration() throws Exception {
        Map<String, Object> minor = riderBody();
        minor.put("dateOfBirth", LocalDate.now().minusYears(17).toString());
        postJson("/v1/delivery-persons/register", "ANDROID", minor)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].message").value("delivery person must be at least 18 years old"));

        Map<String, Object> noPlate = riderBody();
        noPlate.put("vehicle", Map.of("vehicleType", "MOTORCYCLE"));
        postJson("/v1/delivery-persons/register", "ANDROID", noPlate)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        Map<String, Object> bicycle = riderBody();
        bicycle.put("vehicle", Map.of("vehicleType", "BICYCLE"));
        postJson("/v1/delivery-persons/register", "ANDROID", bicycle).andExpect(status().isCreated());

        // partner exists but is not approved yet
        String pendingCode = objectMapper.readTree(postJson("/v1/delivery-partners/register", "ANDROID", partnerBody())
                .andReturn().getResponse().getContentAsString()).get("partner").get("partnerCode").asText();
        Map<String, Object> withPendingPartner = riderBody();
        withPendingPartner.put("partnerCode", pendingCode);
        postJson("/v1/delivery-persons/register", "ANDROID", withPendingPartner)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARTNER_CODE"));

        // duplicate vehicle registration
        String registration = uniqueRegistration();
        Map<String, Object> first = riderBody();
        first.put("vehicle", Map.of("vehicleType", "SCOOTER", "registrationNumber", registration));
        postJson("/v1/delivery-persons/register", "ANDROID", first).andExpect(status().isCreated());
        Map<String, Object> second = riderBody();
        second.put("vehicle", Map.of("vehicleType", "SCOOTER", "registrationNumber", registration.replace(" ", "-")));
        postJson("/v1/delivery-persons/register", "ANDROID", second)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("VEHICLE_ALREADY_REGISTERED"));
    }

    @Test
    void riderCanJoinAndLeaveAPartner() throws Exception {
        Partner partner = approvedPartner();
        String rider = activeRider();

        call(post("/v1/delivery-persons/me/partner"), rider, Map.of("partnerCode", partner.code()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.businessName").value("Speedy Logistics Pvt Ltd"));
        call(post("/v1/delivery-persons/me/partner"), rider, Map.of("partnerCode", partner.code()))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_WITH_PARTNER"));

        call(delete("/v1/delivery-persons/me/partner"), rider, null).andExpect(status().isNoContent());
        call(delete("/v1/delivery-persons/me/partner"), rider, null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("PARTNER_ASSOCIATION_NOT_FOUND"));

        // re-joining re-opens the same association
        call(post("/v1/delivery-persons/me/partner"), rider, Map.of("partnerCode", partner.code()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING"));

        call(post("/v1/delivery-persons/me/vehicles"), rider,
                Map.of("vehicleType", "ELECTRIC_SCOOTER", "registrationNumber", uniqueRegistration()))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.verificationStatus").value("PENDING"));
    }

    // ================================================================ direct delivery person

    @Test
    void registersDirectRiderWithoutPartner() throws Exception {
        Map<String, Object> body = riderBody();
        body.put("vehicle", Map.of("vehicleType", "SCOOTER", "registrationNumber", uniqueRegistration()));
        body.put("bankAccount", Map.of("accountHolderName", "Arjun Singh", "accountNumber", "123456789012",
                "ifsc", "hdfc0001234"));

        String json = postJson("/v1/delivery-persons/register/direct", "ANDROID", body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.role").value("DELIVERY_PERSON"))
                .andExpect(jsonPath("$.deliveryPerson.engagementType").value("DIRECT"))
                .andExpect(jsonPath("$.deliveryPerson.verificationStatus").value("PENDING"))
                .andExpect(jsonPath("$.deliveryPerson.vehicles.length()").value(1))
                .andExpect(jsonPath("$.deliveryPerson.partners.length()").value(0))
                .andReturn().getResponse().getContentAsString();
        JsonNode registered = objectMapper.readTree(json);
        String rider = registered.get("accessToken").asText();
        String personId = registered.get("deliveryPerson").get("id").asText();

        call(get("/v1/delivery-persons/me"), rider, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deliveryPerson.engagementType").value("DIRECT"));

        // a direct rider can never join a partner
        Partner partner = approvedPartner();
        call(post("/v1/delivery-persons/me/partner"), rider, Map.of("partnerCode", partner.code()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DIRECT_RIDER_CANNOT_JOIN_PARTNER"));

        // admin can filter by engagement type
        String admin = adminToken();
        String directList = call(get("/v1/admin/delivery-persons?engagementType=DIRECT&size=1000"), admin, null)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        boolean found = false;
        for (JsonNode p : objectMapper.readTree(directList).get("content")) {
            assertEquals("DIRECT", p.get("deliveryPerson").get("engagementType").asText());
            found |= personId.equals(p.get("deliveryPerson").get("id").asText());
        }
        assertTrue(found);

        // general registration still creates PARTNER riders
        postJson("/v1/delivery-persons/register", "ANDROID", riderBody())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.deliveryPerson.engagementType").value("PARTNER"));
    }

    @Test
    void directRiderRequiresVehicleAndBankAccount() throws Exception {
        postJson("/v1/delivery-persons/register/direct", "ANDROID", riderBody())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors.length()").value(2));
    }

    // ================================================================ admin

    @Test
    void adminVerifiesRiderAndDocuments() throws Exception {
        Map<String, Object> body = riderBody();
        body.put("vehicle", Map.of("vehicleType", "MOTORCYCLE", "registrationNumber", uniqueRegistration()));
        body.put("documents", List.of(
                Map.of("documentType", "DRIVING_LICENCE", "fileId", uploadForRegistration(body)),
                Map.of("documentType", "PAN_CARD", "fileId", uploadForRegistration(body))));
        JsonNode registered = objectMapper.readTree(postJson("/v1/delivery-persons/register", "ANDROID", body)
                .andReturn().getResponse().getContentAsString());
        String rider = registered.get("accessToken").asText();
        String personId = registered.get("deliveryPerson").get("id").asText();
        String licenceId = registered.get("deliveryPerson").get("documents").get(0).get("id").asText();
        String panId = registered.get("deliveryPerson").get("documents").get(1).get("id").asText();
        String admin = adminToken();

        call(get("/v1/admin/delivery-persons?status=PENDING&size=100"), admin, null)
                .andExpect(status().isOk());
        call(get("/v1/admin/onboarding/pending-summary"), admin, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deliveryPersons").isNumber());

        // document review
        call(patch("/v1/admin/delivery-persons/" + personId + "/documents/" + licenceId), admin,
                Map.of("status", "REJECTED"))
                .andExpect(status().isBadRequest());
        call(patch("/v1/admin/delivery-persons/" + personId + "/documents/" + licenceId), admin,
                Map.of("status", "REJECTED", "reason", "Image is blurred"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("Image is blurred"));

        // cannot activate while a document is still pending review
        call(patch("/v1/admin/delivery-persons/" + personId + "/verification"), admin, Map.of("status", "ACTIVE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DOCUMENTS_PENDING_REVIEW"));
        // PENDING -> SUSPENDED is not a valid change
        call(patch("/v1/admin/delivery-persons/" + personId + "/verification"), admin,
                Map.of("status", "SUSPENDED", "note", "x"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_STATUS_TRANSITION"));

        call(patch("/v1/admin/delivery-persons/" + personId + "/documents/" + panId), admin,
                Map.of("status", "VERIFIED"))
                .andExpect(status().isOk());
        call(patch("/v1/admin/delivery-persons/" + personId + "/verification"), admin, Map.of("status", "ACTIVE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deliveryPerson.verificationStatus").value("ACTIVE"))
                .andExpect(jsonPath("$.deliveryPerson.verifiedAt").isNotEmpty())
                .andExpect(jsonPath("$.deliveryPerson.vehicles[0].verificationStatus").value("ACTIVE"));

        // the rider sees the new status and can now operate
        call(get("/v1/me/onboarding-status"), rider, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.canOperate").value(true));
        call(post("/v1/delivery-persons/me/vehicles"), rider,
                Map.of("vehicleType", "SCOOTER", "registrationNumber", uniqueRegistration()))
                .andExpect(status().isCreated());

        // suspension requires a note and blocks operations again
        call(patch("/v1/admin/delivery-persons/" + personId + "/verification"), admin, Map.of("status", "SUSPENDED"))
                .andExpect(status().isBadRequest());
        call(patch("/v1/admin/delivery-persons/" + personId + "/verification"), admin,
                Map.of("status", "SUSPENDED", "note", "Customer complaints"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deliveryPerson.verificationStatus").value("SUSPENDED"));
        call(post("/v1/delivery-persons/me/vehicles"), rider,
                Map.of("vehicleType", "SCOOTER", "registrationNumber", uniqueRegistration()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_ACTIVE"));

        call(get("/v1/admin/delivery-persons/" + UUID.randomUUID()), admin, null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("DELIVERY_PERSON_NOT_FOUND"));
    }

    @Test
    void pendingAccountsCanSignInAndSeeStatusButNotOperate() throws Exception {
        Map<String, Object> body = partnerBody();
        body.put("documents", List.of(Map.of("documentType", "PAN_CARD", "fileId", uploadForRegistration(body))));
        JsonNode registered = objectMapper.readTree(postJson("/v1/delivery-partners/register", "ANDROID", body)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.partner.verificationStatus").value("PENDING"))
                .andReturn().getResponse().getContentAsString());
        String partner = registered.get("accessToken").asText();
        String partnerId = registered.get("partner").get("id").asText();
        String documentId = registered.get("partner").get("documents").get(0).get("id").asText();

        // can sign in again and see the status
        mvc.perform(post("/v1/auth/login")
                        .header("X-Client-Type", "ANDROID")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                Map.of("identifier", body.get("email"), "password", PASSWORD))))
                .andExpect(status().isOk());
        call(get("/v1/me/onboarding-status"), partner, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountType").value("DELIVERY_PARTNER"))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.canOperate").value(false))
                .andExpect(jsonPath("$.documents.total").value(1))
                .andExpect(jsonPath("$.documents.pending").value(1));
        call(get("/v1/delivery-partners/me"), partner, null).andExpect(status().isOk());

        // but cannot operate
        call(get("/v1/delivery-partners/me/riders"), partner, null)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCOUNT_NOT_ACTIVE"));

        // admin rejects; a new document re-opens the review
        String admin = adminToken();
        call(patch("/v1/admin/delivery-partners/" + partnerId + "/documents/" + documentId), admin,
                Map.of("status", "REJECTED", "reason", "Unreadable"))
                .andExpect(status().isOk());
        call(patch("/v1/admin/delivery-partners/" + partnerId + "/verification"), admin,
                Map.of("status", "REJECTED", "note", "PAN card unreadable"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.partner.verificationStatus").value("REJECTED"));
        call(get("/v1/me/onboarding-status"), partner, null)
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.verificationNote").value("PAN card unreadable"));

        call(post("/v1/delivery-partners/me/documents"), partner,
                Map.of("documentType", "PAN_CARD", "fileId", uploadAsUser(partner, "REGISTRATION_DOCUMENT")))
                .andExpect(status().isCreated());
        call(get("/v1/me/onboarding-status"), partner, null)
                .andExpect(jsonPath("$.status").value("PENDING"));

        // customers have no onboarding status
        call(get("/v1/admin/onboarding/pending-summary"), partner, null).andExpect(status().isForbidden());
    }

    @Test
    void endpointsAreRestrictedByRole() throws Exception {
        String rider = tokenOf(postJson("/v1/delivery-persons/register", "ANDROID", riderBody()));
        String partner = tokenOf(postJson("/v1/delivery-partners/register", "ANDROID", partnerBody()));

        mvc.perform(get("/v1/delivery-persons/me")).andExpect(status().isUnauthorized());
        call(get("/v1/delivery-partners/me"), rider, null).andExpect(status().isForbidden());
        call(get("/v1/delivery-persons/me"), partner, null).andExpect(status().isForbidden());
        call(get("/v1/admin/delivery-partners"), partner, null).andExpect(status().isForbidden());
        call(get("/v1/customers/me"), rider, null).andExpect(status().isForbidden());
    }

    // ================================================================ helpers

    private record Partner(String token, String id, String code) {
    }

    private Partner approvedPartner() throws Exception {
        Map<String, Object> body = partnerBody();
        body.put("documents", List.of(Map.of("documentType", "PAN_CARD", "fileId", uploadForRegistration(body))));
        JsonNode registered = objectMapper.readTree(postJson("/v1/delivery-partners/register", "ANDROID", body)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        String id = registered.get("partner").get("id").asText();
        String documentId = registered.get("partner").get("documents").get(0).get("id").asText();
        String admin = adminToken();
        call(patch("/v1/admin/delivery-partners/" + id + "/documents/" + documentId), admin, Map.of("status", "VERIFIED"))
                .andExpect(status().isOk());
        call(patch("/v1/admin/delivery-partners/" + id + "/verification"), admin,
                Map.of("status", "ACTIVE", "note", "KYC ok"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.partner.verificationStatus").value("ACTIVE"));
        return new Partner(registered.get("accessToken").asText(), id,
                registered.get("partner").get("partnerCode").asText());
    }

    /** Registers a rider with one document, verifies it and activates the rider; returns the rider token. */
    private String activeRider() throws Exception {
        Map<String, Object> body = riderBody();
        body.put("documents", List.of(Map.of("documentType", "DRIVING_LICENCE", "fileId", uploadForRegistration(body))));
        JsonNode registered = objectMapper.readTree(postJson("/v1/delivery-persons/register", "ANDROID", body)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        String personId = registered.get("deliveryPerson").get("id").asText();
        String documentId = registered.get("deliveryPerson").get("documents").get(0).get("id").asText();
        String admin = adminToken();
        call(patch("/v1/admin/delivery-persons/" + personId + "/documents/" + documentId), admin,
                Map.of("status", "VERIFIED"))
                .andExpect(status().isOk());
        call(patch("/v1/admin/delivery-persons/" + personId + "/verification"), admin, Map.of("status", "ACTIVE"))
                .andExpect(status().isOk());
        return registered.get("accessToken").asText();
    }

    private Map<String, Object> partnerBody() throws Exception {
        String phone = uniquePhone();
        Map<String, Object> body = new HashMap<>();
        body.put("fullName", "Ravi Kumar");
        body.put("email", "partner-" + UUID.randomUUID() + "@example.com");
        body.put("phone", phone);
        body.put("phoneVerificationId", verifyPhone(phone));
        body.put("password", PASSWORD);
        body.put("businessName", "Speedy Logistics Pvt Ltd");
        body.put("businessType", "PRIVATE_LIMITED");
        body.put("gstin", uniqueGstin());
        body.put("pan", "abcde1234f");
        body.put("address", Map.of("addressLine1", "No. 12, HSR Layout", "city", "Bengaluru",
                "state", "Karnataka", "postalCode", "560102"));
        body.put("acceptTerms", true);
        return body;
    }

    private Map<String, Object> riderBody() throws Exception {
        String phone = uniquePhone();
        Map<String, Object> body = new HashMap<>();
        body.put("fullName", "Arjun Singh");
        body.put("email", "rider-" + UUID.randomUUID() + "@example.com");
        body.put("phone", phone);
        body.put("phoneVerificationId", verifyPhone(phone));
        body.put("password", PASSWORD);
        body.put("dateOfBirth", "1998-06-15");
        body.put("gender", "MALE");
        body.put("address", Map.of("addressLine1", "Flat 7, BTM Layout", "city", "Bengaluru",
                "state", "Karnataka", "postalCode", "560076"));
        body.put("emergencyContactName", "Meena Singh");
        body.put("emergencyContactPhone", "9123456789");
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

    /** Uploads a PDF document for the registration in {@code body} (uses its phoneVerificationId). */
    private String uploadForRegistration(Map<String, Object> body) throws Exception {
        return upload((String) body.get("phoneVerificationId"), null, "REGISTRATION_DOCUMENT");
    }

    private String uploadAsUser(String token, String purpose) throws Exception {
        return upload(null, token, purpose);
    }

    private String upload(String phoneVerificationId, String token, String purpose) throws Exception {
        boolean document = "REGISTRATION_DOCUMENT".equals(purpose);
        byte[] content = document
                ? "%PDF-1.4 test document".getBytes(StandardCharsets.US_ASCII)
                : new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F'};
        MockMultipartFile file = new MockMultipartFile("file", document ? "doc.pdf" : "photo.jpg",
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
        return "+9197" + String.format("%08d", ThreadLocalRandom.current().nextInt(100_000_000));
    }

    private static String uniqueRegistration() {
        return "KA 01 " + letters(2) + " " + String.format("%04d", ThreadLocalRandom.current().nextInt(10_000));
    }

    private static String uniqueGstin() {
        return "29" + letters(5) + String.format("%04d", ThreadLocalRandom.current().nextInt(10_000)) + "F1Z5";
    }

    private static String letters(int count) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < count; i++) {
            sb.append((char) ('A' + ThreadLocalRandom.current().nextInt(26)));
        }
        return sb.toString();
    }
}

