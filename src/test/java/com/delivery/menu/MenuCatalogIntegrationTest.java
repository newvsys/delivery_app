package com.delivery.menu;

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

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.hamcrest.Matchers.startsWith;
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
class MenuCatalogIntegrationTest {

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
    void mocks() {
        when(msg91.sendOtp(anyString())).thenAnswer(inv -> "req-" + UUID.randomUUID());
        when(msg91.verifyOtp(anyString(), anyString())).thenAnswer(inv -> OTP.equals(inv.getArgument(1)));
        when(mediaStorage.upload(any(), anyString(), anyString(), anyString(), anyBoolean())).thenAnswer(inv -> {
            String publicId = inv.getArgument(1) + "/" + UUID.randomUUID();
            return new MediaStorage.StoredMedia("CLOUDINARY", publicId, inv.getArgument(2), "upload",
                    inv.getArgument(3), "https://res.cloudinary.test/" + publicId, ((byte[]) inv.getArgument(0)).length);
        });
    }

    @Test
    void vendorManagesMenuAndCustomersBrowseIt() throws Exception {
        // a unique location so other tests' outlets do not show up
        double latitude = 20 + ThreadLocalRandom.current().nextDouble(5);
        double longitude = 75 + ThreadLocalRandom.current().nextDouble(5);
        JsonNode registered = register(latitude, longitude);
        String token = registered.get("accessToken").asText();
        String vendorId = registered.get("vendor").get("id").asText();

        // outlet settings
        Map<String, Object> outlet = new HashMap<>();
        outlet.put("outletName", "Spice Garden Express");
        outlet.put("foodPreference", "VEG_AND_NON_VEG");
        outlet.put("cuisines", List.of("Biryani", "North Indian"));
        outlet.put("avgPreparationMinutes", 15);
        outlet.put("minOrderAmount", 99);
        call(put("/v1/food-vendors/me/outlet"), token, outlet)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.vendor.outletName").value("Spice Garden Express"))
                .andExpect(jsonPath("$.vendor.avgPreparationMinutes").value(15))
                .andExpect(jsonPath("$.vendor.openingTime").doesNotExist());

        // categories
        String biryani = idOf(call(post("/v1/food-vendors/me/menu/categories"), token, Map.of("name", " Biryani "))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Biryani"))
                .andExpect(jsonPath("$.active").value(true)));
        call(post("/v1/food-vendors/me/menu/categories"), token, Map.of("name", "biryani"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MENU_CATEGORY_ALREADY_EXISTS"));
        String desserts = idOf(call(post("/v1/food-vendors/me/menu/categories"), token,
                Map.of("name", "Desserts", "description", "Sweet endings"))
                .andExpect(status().isCreated()));
        String hidden = idOf(call(post("/v1/food-vendors/me/menu/categories"), token,
                Map.of("name", "Staff meals", "active", false))
                .andExpect(status().isCreated()));

        // items: with variants, MRP and photo
        Map<String, Object> chicken = new HashMap<>();
        chicken.put("categoryId", biryani);
        chicken.put("name", "Chicken Dum Biryani");
        chicken.put("foodType", "NON_VEG");
        chicken.put("tags", List.of("Spicy", "spicy", " Chef's  special"));
        chicken.put("bestseller", true);
        chicken.put("imageFileId", upload(token, "MENU_ITEM_IMAGE"));
        chicken.put("variants", List.of(
                Map.of("name", "Half", "price", 199, "mrp", 249),
                Map.of("name", "Full", "price", 329, "mrp", 379, "defaultVariant", true)));
        JsonNode chickenItem = json(call(post("/v1/food-vendors/me/menu/items"), token, chicken)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.price").value(329))
                .andExpect(jsonPath("$.mrp").value(379))
                .andExpect(jsonPath("$.discountPercent").value(13))
                .andExpect(jsonPath("$.tags.length()").value(2))
                .andExpect(jsonPath("$.tags[1]").value("Chef's special"))
                .andExpect(jsonPath("$.variants.length()").value(2))
                .andExpect(jsonPath("$.variants[0].defaultVariant").value(false))
                .andExpect(jsonPath("$.variants[1].defaultVariant").value(true))
                .andExpect(jsonPath("$.imageUrl", startsWith("https://res.cloudinary.test/")))
                .andExpect(jsonPath("$.available").value(true)));
        String chickenId = chickenItem.get("id").asText();
        String halfId = chickenItem.get("variants").get(0).get("id").asText();

        String vegId = idOf(call(post("/v1/food-vendors/me/menu/items"), token, Map.of("categoryId", biryani,
                "name", "Veg Biryani", "foodType", "VEG", "price", 179))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.mrp").doesNotExist()));
        idOf(call(post("/v1/food-vendors/me/menu/items"), token, Map.of("categoryId", desserts,
                "name", "Gulab Jamun", "foodType", "VEG", "price", 69, "description", "Two pieces, served warm"))
                .andExpect(status().isCreated()));
        idOf(call(post("/v1/food-vendors/me/menu/items"), token, Map.of("categoryId", hidden,
                "name", "Staff Thali", "foodType", "VEG", "price", 50))
                .andExpect(status().isCreated()));

        // validation
        call(post("/v1/food-vendors/me/menu/items"), token, Map.of("categoryId", biryani, "name", "No price",
                "foodType", "VEG", "mrp", 10))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        call(post("/v1/food-vendors/me/menu/items"), token, Map.of("categoryId", UUID.randomUUID(), "name", "X",
                "foodType", "VEG", "price", 10))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MENU_CATEGORY_NOT_FOUND"));

        // update keeps the variant id that is sent back, drops the other one
        chicken.put("imageFileId", null);
        chicken.put("variants", List.of(Map.of("id", halfId, "name", "Half", "price", 189),
                Map.of("name", "Family pack", "price", 599)));
        call(put("/v1/food-vendors/me/menu/items/" + chickenId), token, chicken)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variants.length()").value(2))
                .andExpect(jsonPath("$.variants[0].id").value(halfId))
                .andExpect(jsonPath("$.variants[0].defaultVariant").value(true))
                .andExpect(jsonPath("$.price").value(189))
                .andExpect(jsonPath("$.imageUrl", startsWith("https://res.cloudinary.test/")));

        // stock toggles
        call(patch("/v1/food-vendors/me/menu/items/" + vegId + "/stock"), token, Map.of("inStock", false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.available").value(false));
        call(patch("/v1/food-vendors/me/menu/items/" + chickenId + "/variants/" + halfId + "/stock"), token,
                Map.of("inStock", false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.variants[0].inStock").value(false))
                .andExpect(jsonPath("$.available").value(true));

        // non-empty category cannot be deleted
        call(delete("/v1/food-vendors/me/menu/categories/" + desserts), token, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MENU_CATEGORY_NOT_EMPTY"));

        // reorder: desserts first
        call(put("/v1/food-vendors/me/menu/categories/order"), token, Map.of("ids", List.of(desserts, biryani)))
                .andExpect(status().isBadRequest());
        call(put("/v1/food-vendors/me/menu/categories/order"), token, Map.of("ids", List.of(desserts, biryani, hidden)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categories[0].id").value(desserts))
                .andExpect(jsonPath("$.itemCount").value(4));

        // not visible to customers until approved
        mvc.perform(get("/v1/catalog/food-vendors/" + vendorId + "/menu")).andExpect(status().isNotFound());
        jdbc.update("update food_vendors set verification_status = 'ACTIVE', accepting_orders = true where id = ?::uuid",
                vendorId);

        // customer browsing: public, an invalid token is ignored
        mvc.perform(get("/v1/catalog/food-vendors")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer expired.token.value")
                        .param("latitude", String.valueOf(latitude + 0.01))
                        .param("longitude", String.valueOf(longitude)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].id").value(vendorId))
                .andExpect(jsonPath("$.content[0].openNow").value(true))
                .andExpect(jsonPath("$.content[0].distanceKm").isNumber())
                .andExpect(jsonPath("$.content[0].pan").doesNotExist());
        mvc.perform(get("/v1/catalog/food-vendors").param("latitude", String.valueOf(latitude))
                        .param("longitude", String.valueOf(longitude)).param("vegOnly", "true"))
                .andExpect(jsonPath("$.totalElements").value(0));
        mvc.perform(get("/v1/catalog/food-vendors").param("latitude", String.valueOf(latitude))
                        .param("longitude", String.valueOf(longitude)).param("cuisine", "biryani"))
                .andExpect(jsonPath("$.totalElements").value(1));
        mvc.perform(get("/v1/catalog/food-vendors").param("latitude", String.valueOf(latitude))
                        .param("longitude", String.valueOf(longitude)).param("radiusKm", "50"))
                .andExpect(status().isBadRequest());

        mvc.perform(get("/v1/catalog/food-vendors/" + vendorId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outletName").value("Spice Garden Express"))
                .andExpect(jsonPath("$.distanceKm").doesNotExist());

        mvc.perform(get("/v1/catalog/food-vendors/" + vendorId + "/menu"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.categories.length()").value(2))
                .andExpect(jsonPath("$.categories[0].name").value("Desserts"))
                .andExpect(jsonPath("$.categories[1].items[0].name").value("Chicken Dum Biryani"))
                .andExpect(jsonPath("$.categories[1].items[1].available").value(false));
        mvc.perform(get("/v1/catalog/food-vendors/" + vendorId + "/menu").param("vegOnly", "true"))
                .andExpect(jsonPath("$.itemCount").value(2));
        mvc.perform(get("/v1/catalog/food-vendors/" + vendorId + "/menu/search").param("q", "warm"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Gulab Jamun"));

        mvc.perform(get("/v1/catalog/food-items/search").param("q", "biryani")
                        .param("latitude", String.valueOf(latitude)).param("longitude", String.valueOf(longitude)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].item.name").value("Chicken Dum Biryani"))
                .andExpect(jsonPath("$.content[0].vendor.id").value(vendorId));
        mvc.perform(get("/v1/catalog/food-items/search").param("q", "staff")
                        .param("latitude", String.valueOf(latitude)).param("longitude", String.valueOf(longitude)))
                .andExpect(jsonPath("$.totalElements").value(0));

        // menu management is restricted to food vendors
        mvc.perform(get("/v1/food-vendors/me/menu")).andExpect(status().isUnauthorized());
        call(delete("/v1/food-vendors/me/menu/items/" + vegId), token, null).andExpect(status().isNoContent());
        call(get("/v1/food-vendors/me/menu/items/" + vegId), token, null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MENU_ITEM_NOT_FOUND"));
    }

    // ================================================================ helpers

    private JsonNode register(double latitude, double longitude) throws Exception {
        String phone = "+9197" + String.format("%08d", ThreadLocalRandom.current().nextInt(100_000_000));
        Map<String, Object> body = new HashMap<>();
        body.put("fullName", "Priya Sharma");
        body.put("email", "menu-" + UUID.randomUUID() + "@example.com");
        body.put("phone", phone);
        body.put("phoneVerificationId", verifyPhone(phone));
        body.put("password", "Str0ngPassw0rd");
        body.put("outletName", "Spice Garden");
        body.put("vendorType", "RESTAURANT");
        body.put("foodPreference", "VEG_AND_NON_VEG");
        body.put("cuisines", List.of("North Indian"));
        body.put("avgPreparationMinutes", 20);
        body.put("legalName", "Spice Garden Foods Pvt Ltd");
        body.put("businessType", "PRIVATE_LIMITED");
        body.put("pan", "ABCDE1234F");
        body.put("fssaiLicenceNumber",
                String.format("%014d", ThreadLocalRandom.current().nextLong(10_000_000_000_000L, 99_999_999_999_999L)));
        body.put("fssaiLicenceExpiresOn", LocalDate.now().plusYears(2).toString());
        body.put("address", Map.of("addressLine1", "No. 12", "city", "Pune", "state", "Maharashtra",
                "postalCode", "411001"));
        body.put("latitude", latitude);
        body.put("longitude", longitude);
        body.put("acceptTerms", true);
        return json(mvc.perform(post("/v1/food-vendors/register")
                        .header("X-Client-Type", "ANDROID")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated()));
    }

    private String verifyPhone(String phone) throws Exception {
        String id = json(mvc.perform(post("/v1/phone-verification/send")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("phone", phone))))).get("verificationId").asText();
        mvc.perform(post("/v1/phone-verification/verify")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("verificationId", id, "otp", OTP))))
                .andExpect(status().isOk());
        return id;
    }

    private String upload(String token, String purpose) throws Exception {
        byte[] jpeg = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F'};
        return json(mvc.perform(multipart("/v1/uploads")
                        .file(new MockMultipartFile("file", "dish.jpg", "image/jpeg", jpeg))
                        .param("purpose", purpose)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isCreated())).get("fileId").asText();
    }

    private ResultActions call(MockHttpServletRequestBuilder request, String token, Object body) throws Exception {
        request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
        }
        return mvc.perform(request);
    }

    private String idOf(ResultActions result) throws Exception {
        return json(result).get("id").asText();
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }
}

