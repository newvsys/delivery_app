package com.delivery.customer;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CustomerProfileAndAddressIntegrationTest {

    private static final String ADDRESSES = "/v1/customers/me/addresses";

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    // ---------------------------------------------------------------- customer details

    @Test
    void updatesOnlyTheFieldsThatAreSent() throws Exception {
        String token = registerCustomer();

        call(patch("/v1/customers/me"), token, Map.of(
                "fullName", "  Priya S  ", "dateOfBirth", "1995-04-21", "gender", "FEMALE",
                "preferredLanguage", "hi-IN", "marketingOptIn", true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.user.fullName").value("Priya S"))
                .andExpect(jsonPath("$.customer.dateOfBirth").value("1995-04-21"))
                .andExpect(jsonPath("$.customer.gender").value("FEMALE"))
                .andExpect(jsonPath("$.customer.preferredLanguage").value("hi-IN"))
                .andExpect(jsonPath("$.customer.marketingOptIn").value(true));

        call(patch("/v1/customers/me"), token, Map.of("marketingOptIn", false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.customer.marketingOptIn").value(false))
                .andExpect(jsonPath("$.user.fullName").value("Priya S"))
                .andExpect(jsonPath("$.customer.gender").value("FEMALE"))
                .andExpect(jsonPath("$.customer.preferredLanguage").value("hi-IN"));

        mvc.perform(get("/v1/customers/me").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.user.fullName").value("Priya S"))
                .andExpect(jsonPath("$.customer.marketingOptIn").value(false));
    }

    @Test
    void rejectsInvalidDetails() throws Exception {
        String token = registerCustomer();
        call(patch("/v1/customers/me"), token, Map.of("fullName", "   "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        call(patch("/v1/customers/me"), token, Map.of("dateOfBirth", "2999-01-01"))
                .andExpect(status().isBadRequest());
        call(patch("/v1/customers/me"), token, Map.of("preferredLanguage", "english"))
                .andExpect(status().isBadRequest());
    }

    // ---------------------------------------------------------------- addresses

    @Test
    void keepsExactlyOnePrimaryAddress() throws Exception {
        String token = registerCustomer();

        String a = addAddress(token, address("Flat 1", null)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.isDefault").value(true))      // first address -> primary
                .andReturn().getResponse().getContentAsString();
        String idA = id(a);

        String idB = id(addAddress(token, address("Flat 2", null)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.isDefault").value(false))
                .andReturn().getResponse().getContentAsString());

        String idC = id(addAddress(token, address("Flat 3", true)).andExpect(status().isCreated())
                .andExpect(jsonPath("$.isDefault").value(true))
                .andReturn().getResponse().getContentAsString());
        assertPrimary(token, idC, 3);

        // PUT replaces fields; isDefault=true moves the primary
        Map<String, Object> changed = address("Flat 2B", true);
        changed.put("city", "Mysuru");
        changed.put("label", "WORK");
        call(put(ADDRESSES + "/" + idB), token, changed)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.addressLine1").value("Flat 2B"))
                .andExpect(jsonPath("$.city").value("Mysuru"))
                .andExpect(jsonPath("$.label").value("WORK"))
                .andExpect(jsonPath("$.isDefault").value(true));
        assertPrimary(token, idB, 3);

        // PUT without isDefault keeps the primary status
        call(put(ADDRESSES + "/" + idB), token, address("Flat 2C", null))
                .andExpect(jsonPath("$.isDefault").value(true));

        mvc.perform(patch(ADDRESSES + "/" + idA + "/default").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isDefault").value(true));
        assertPrimary(token, idA, 3);

        // deleting the primary promotes the oldest remaining address (B)
        mvc.perform(delete(ADDRESSES + "/" + idA).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNoContent());
        assertPrimary(token, idB, 2);

        mvc.perform(get(ADDRESSES + "/" + idA).header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ADDRESS_NOT_FOUND"));

        mvc.perform(get("/v1/customers/me").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(jsonPath("$.customer.addresses.length()").value(2))
                .andExpect(jsonPath("$.customer.addresses[0].id").value(idB));

        // delete the rest -> empty list, a new address becomes primary again
        mvc.perform(delete(ADDRESSES + "/" + idB).header(HttpHeaders.AUTHORIZATION, bearer(token)));
        mvc.perform(delete(ADDRESSES + "/" + idC).header(HttpHeaders.AUTHORIZATION, bearer(token)));
        addAddress(token, address("Flat 9", false)).andExpect(jsonPath("$.isDefault").value(true));
    }

    @Test
    void customersCannotAccessOtherCustomersAddresses() throws Exception {
        String owner = registerCustomer();
        String other = registerCustomer();
        String id = id(addAddress(owner, address("Flat 1", null)).andReturn().getResponse().getContentAsString());

        mvc.perform(get(ADDRESSES + "/" + id).header(HttpHeaders.AUTHORIZATION, bearer(other)))
                .andExpect(status().isNotFound());
        call(put(ADDRESSES + "/" + id), other, address("Hacked", null))
                .andExpect(status().isNotFound());
        mvc.perform(patch(ADDRESSES + "/" + id + "/default").header(HttpHeaders.AUTHORIZATION, bearer(other)))
                .andExpect(status().isNotFound());
        mvc.perform(delete(ADDRESSES + "/" + id).header(HttpHeaders.AUTHORIZATION, bearer(other)))
                .andExpect(status().isNotFound());

        mvc.perform(get(ADDRESSES + "/" + id).header(HttpHeaders.AUTHORIZATION, bearer(owner)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.addressLine1").value("Flat 1"));
    }

    @Test
    void validatesAddressAndEnforcesLimit() throws Exception {
        String token = registerCustomer();

        Map<String, Object> invalid = address("Flat 1", null);
        invalid.remove("city");
        invalid.put("latitude", 12.9);
        addAddress(token, invalid)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));

        for (int i = 0; i < 20; i++) {
            addAddress(token, address("Flat " + i, null)).andExpect(status().isCreated());
        }
        addAddress(token, address("One too many", null))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("ADDRESS_LIMIT_REACHED"));
    }

    @Test
    void requiresCustomerAuthentication() throws Exception {
        mvc.perform(get(ADDRESSES)).andExpect(status().isUnauthorized());
        mvc.perform(patch("/v1/customers/me").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isUnauthorized());

        String adminToken = token(mvc.perform(post("/v1/auth/login")
                .header("X-Client-Type", "WEB")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(
                        Map.of("identifier", "admin@test.local", "password", "AdminPassword123")))));
        mvc.perform(get(ADDRESSES).header(HttpHeaders.AUTHORIZATION, bearer(adminToken)))
                .andExpect(status().isForbidden());
    }

    // ---------------------------------------------------------------- helpers

    private void assertPrimary(String token, String expectedId, int expectedCount) throws Exception {
        JsonNode list = objectMapper.readTree(mvc.perform(get(ADDRESSES)
                        .header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
        assertThat(list.size()).isEqualTo(expectedCount);
        List<String> primaries = StreamSupport.stream(list.spliterator(), false)
                .filter(a -> a.get("isDefault").asBoolean())
                .map(a -> a.get("id").asText())
                .toList();
        assertThat(primaries).containsExactly(expectedId);
        assertThat(list.get(0).get("id").asText()).as("primary is listed first").isEqualTo(expectedId);
    }

    private ResultActions addAddress(String token, Map<String, Object> body) throws Exception {
        return call(post(ADDRESSES), token, body);
    }

    private ResultActions call(MockHttpServletRequestBuilder request, String token, Object body) throws Exception {
        return mvc.perform(request
                .header(HttpHeaders.AUTHORIZATION, bearer(token))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(body)));
    }

    private static Map<String, Object> address(String line1, Boolean isDefault) {
        Map<String, Object> body = new HashMap<>();
        body.put("addressLine1", line1);
        body.put("city", "Bengaluru");
        body.put("state", "Karnataka");
        body.put("postalCode", "560038");
        if (isDefault != null) {
            body.put("isDefault", isDefault);
        }
        return body;
    }

    private String registerCustomer() throws Exception {
        return token(mvc.perform(post("/v1/auth/register")
                .header("X-Client-Type", "ANDROID")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of(
                        "fullName", "Priya Sharma",
                        "email", "customer-" + UUID.randomUUID() + "@example.com",
                        "password", "Str0ngPassw0rd")))));
    }

    private String token(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString()).get("accessToken").asText();
    }

    private String id(String json) throws Exception {
        return objectMapper.readTree(json).get("id").asText();
    }

    private static String bearer(String token) {
        return "Bearer " + token;
    }
}

