package com.delivery.order;

import com.delivery.payment.gateway.HmacSignatures;
import com.delivery.payment.gateway.PaymentGateway;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Food orders are separate from grocery orders: own cart, checkout, restaurant flow and rider delivery. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FoodOrderIntegrationTest {

    private static final String OTP = "1234";
    private static final String WEBHOOK_SECRET = "test-webhook-secret";
    private static final AtomicInteger RAZORPAY_IDS = new AtomicInteger();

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

    @MockBean
    private PaymentGateway gateway;

    private double latitude;
    private double longitude;
    private String storeToken;
    private String restaurantToken;

    @BeforeEach
    void mocks() {
        when(msg91.sendOtp(anyString())).thenAnswer(inv -> "req-" + UUID.randomUUID());
        when(msg91.verifyOtp(anyString(), anyString())).thenAnswer(inv -> OTP.equals(inv.getArgument(1)));
        when(gateway.keyId()).thenReturn("rzp_test_dummy");
        when(gateway.createOrder(anyLong(), anyString(), anyString(), anyMap())).thenAnswer(inv ->
                new PaymentGateway.GatewayOrder("order_F" + RAZORPAY_IDS.incrementAndGet(), inv.getArgument(0), "INR"));
        when(gateway.refund(anyString(), anyLong(), anyMap())).thenReturn("rfnd_F1");
        when(gateway.findCapturedPayment(anyString())).thenReturn(Optional.empty());
        when(gateway.isValidWebhookSignature(any(), any())).thenAnswer(inv -> HmacSignatures.matches(
                inv.getArgument(0), WEBHOOK_SECRET, inv.getArgument(1)));
        // a unique location so other tests' stores / restaurants do not interfere
        latitude = 12 + ThreadLocalRandom.current().nextDouble(3);
        longitude = 92 + ThreadLocalRandom.current().nextDouble(3);
    }

    @Test
    void foodAndGroceryAreSeparateOrdersAndNeverDeliveredTogether() throws Exception {
        String milkId = setUpStoreWithMilk();
        String biryaniId = setUpRestaurantWithBiryani();
        String customer = registerCustomer();
        String addressId = addAddress(customer);

        // separate carts: adding food does not touch the grocery cart
        call(post("/v1/customers/me/grocery-cart/items"), customer, Map.of("productId", milkId, "quantity", 4))
                .andExpect(status().isOk());
        call(post("/v1/customers/me/food-cart/items"), customer, Map.of("menuItemId", biryaniId, "quantity", 1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderType").value("FOOD"))
                .andExpect(jsonPath("$.restaurant.outletName").value("Biryani House"))
                .andExpect(jsonPath("$.items[0].variantName").value("Full"))
                .andExpect(jsonPath("$.bill.itemTotal").value(200.0))
                .andExpect(jsonPath("$.bill.deliveryFee").value(35.0))
                .andExpect(jsonPath("$.bill.platformFee").value(5.0))
                .andExpect(jsonPath("$.bill.grandTotal").value(240.0))
                .andExpect(jsonPath("$.canCheckout").value(true));
        // a grocery product id is not a dish
        call(post("/v1/customers/me/food-cart/items"), customer, Map.of("menuItemId", milkId, "quantity", 1))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MENU_ITEM_NOT_FOUND"));

        // food checkout creates a food order only; the grocery cart is untouched
        String foodOrderId = json(call(post("/v1/customers/me/food-orders"), customer,
                Map.of("addressId", addressId, "paymentMethod", "CASH_ON_DELIVERY"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.order.orderType").value("FOOD"))
                .andExpect(jsonPath("$.order.orderNumber", startsWith("F")))
                .andExpect(jsonPath("$.order.status").value("PLACED"))
                .andExpect(jsonPath("$.order.items.length()").value(1))
                .andExpect(jsonPath("$.order.bill.totalAmount").value(240.0))).get("order").get("id").asText();
        call(get("/v1/customers/me/grocery-cart"), customer, null)
                .andExpect(jsonPath("$.itemCount").value(4));
        call(get("/v1/customers/me/food-cart"), customer, null)
                .andExpect(jsonPath("$.issues[0]").value("EMPTY"));

        // grocery checkout is a separate order
        String groceryOrderId = json(call(post("/v1/customers/me/grocery-orders"), customer,
                Map.of("addressId", addressId, "paymentMethod", "CASH_ON_DELIVERY"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.order.orderNumber", startsWith("G")))).get("order").get("id").asText();
        call(get("/v1/customers/me/food-orders"), customer, null)
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(foodOrderId));
        call(get("/v1/customers/me/grocery-orders"), customer, null)
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(groceryOrderId));

        // the restaurant only sees the food order; the store only the grocery order
        call(get("/v1/food-vendors/me/orders/" + groceryOrderId), restaurantToken, null)
                .andExpect(status().isNotFound());
        call(get("/v1/fulfilment-centers/me/orders/" + foodOrderId), storeToken, null)
                .andExpect(status().isNotFound());
        call(post("/v1/food-vendors/me/orders/" + foodOrderId + "/accept"), restaurantToken,
                Map.of("preparationMinutes", 15))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.estimatedReadyAt").isNotEmpty())
                .andExpect(jsonPath("$.deliveryOtp").doesNotExist());
        call(post("/v1/fulfilment-centers/me/orders/" + groceryOrderId + "/accept"), storeToken, null)
                .andExpect(status().isOk());

        // rider takes the food order: grocery requests disappear and cannot be accepted meanwhile
        String rider = registerOnlineRider();
        call(get("/v1/delivery-persons/me/food-delivery-requests"), rider, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].orderId").value(foodOrderId))
                .andExpect(jsonPath("$[0].orderType").value("FOOD"))
                .andExpect(jsonPath("$[0].pickup.restaurantName").value("Biryani House"))
                .andExpect(jsonPath("$[0].amountToCollect").value(240.0));
        call(post("/v1/delivery-persons/me/food-delivery-requests/" + foodOrderId + "/accept"), rider, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderType").value("FOOD"))
                .andExpect(jsonPath("$.items[0].variantName").value("Full"));
        call(get("/v1/delivery-persons/me/delivery-requests"), rider, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        call(post("/v1/delivery-persons/me/delivery-requests/" + groceryOrderId + "/accept"), rider, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_TYPE_MISMATCH"));
        call(get("/v1/delivery-persons/me/duty"), rider, null)
                .andExpect(jsonPath("$.availabilityStatus").value("BUSY"))
                .andExpect(jsonPath("$.activeDeliveries").value(1));

        // pickup only once the food is ready, then deliver with the customer's OTP
        call(post("/v1/delivery-persons/me/food-deliveries/" + foodOrderId + "/pickup"), rider, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_STATUS_CONFLICT"));
        call(post("/v1/food-vendors/me/orders/" + foodOrderId + "/ready"), restaurantToken, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("READY"));
        call(post("/v1/delivery-persons/me/food-deliveries/" + foodOrderId + "/pickup"), rider, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OUT_FOR_DELIVERY"));
        String otp = json(call(get("/v1/customers/me/food-orders/" + foodOrderId), customer, null)
                .andExpect(jsonPath("$.deliveryPartner.name").value("Arjun Singh"))).get("deliveryOtp").asText();
        call(post("/v1/delivery-persons/me/food-deliveries/" + foodOrderId + "/deliver"), rider,
                Map.of("otp", otp, "cashCollected", true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED"))
                .andExpect(jsonPath("$.paymentStatus").value("PAID"))
                .andExpect(jsonPath("$.payout").value(31.0));

        // once the food order is delivered, the rider can take the grocery order (as its own delivery)
        call(post("/v1/delivery-persons/me/delivery-requests/" + groceryOrderId + "/accept"), rider, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderType").value("GROCERY"));
        call(get("/v1/delivery-persons/me/food-delivery-requests"), rider, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
        call(get("/v1/delivery-persons/me/earnings"), rider, null)
                .andExpect(jsonPath("$.deliveries").value(1))
                .andExpect(jsonPath("$.totalPayout").value(31.0))
                .andExpect(jsonPath("$.cashCollected").value(240.0));
    }

    @Test
    void onlineFoodOrderIsPaidViaWebhookAndRefundedOnCancel() throws Exception {
        String biryaniId = setUpRestaurantWithBiryani();
        String customer = registerCustomer();
        String addressId = addAddress(customer);

        // dishes of another restaurant need replaceCart
        call(post("/v1/customers/me/food-cart/items"), customer, Map.of("menuItemId", biryaniId, "quantity", 2))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bill.deliveryFee").value(0.0))
                .andExpect(jsonPath("$.bill.grandTotal").value(405.0));
        String otherDish = setUpRestaurantWithBiryani();
        call(post("/v1/customers/me/food-cart/items"), customer, Map.of("menuItemId", otherDish, "quantity", 1))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CART_VENDOR_MISMATCH"));

        JsonNode checkout = json(call(post("/v1/customers/me/food-orders"), customer,
                Map.of("addressId", addressId, "paymentMethod", "ONLINE"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.order.status").value("PAYMENT_PENDING"))
                .andExpect(jsonPath("$.payment.amount").value(40500)));
        String orderId = checkout.get("order").get("id").asText();
        String razorpayOrderId = checkout.get("payment").get("razorpayOrderId").asText();
        assertEquals(1, jdbc.queryForObject("select count(*) from payments where food_order_id = ?::uuid "
                + "and order_id is null", Integer.class, orderId));

        String event = objectMapper.writeValueAsString(Map.of("event", "payment.captured", "payload",
                Map.of("payment", Map.of("entity", Map.of("id", "pay_F1", "order_id", razorpayOrderId,
                        "amount", 40500, "status", "captured")))));
        mvc.perform(post("/v1/payments/razorpay/webhook").contentType(MediaType.APPLICATION_JSON).content(event)
                        .header("X-Razorpay-Signature", HmacSignatures.sign(event, WEBHOOK_SECRET)))
                .andExpect(status().isOk());
        call(get("/v1/customers/me/food-orders/" + orderId), customer, null)
                .andExpect(jsonPath("$.status").value("PLACED"))
                .andExpect(jsonPath("$.paymentStatus").value("PAID"));

        call(post("/v1/customers/me/food-orders/" + orderId + "/cancel"), customer, Map.of("reason", "Ordered twice"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.paymentStatus").value("REFUNDED"));
        verify(gateway).refund(eq("pay_F1"), eq(40500L), anyMap());
    }

    // ================================================================ helpers

    /** Active 24-hour restaurant at the test location with "Chicken Biryani": Half 120, Full 200 (default). */
    private String setUpRestaurantWithBiryani() throws Exception {
        String phone = "+9197" + String.format("%08d", ThreadLocalRandom.current().nextInt(100_000_000));
        Map<String, Object> body = new HashMap<>();
        body.put("fullName", "Imran Khan");
        body.put("email", "food-" + UUID.randomUUID() + "@example.com");
        body.put("phone", phone);
        body.put("phoneVerificationId", verifyPhone(phone));
        body.put("password", "Str0ngPassw0rd");
        body.put("outletName", "Biryani House");
        body.put("vendorType", "RESTAURANT");
        body.put("foodPreference", "VEG_AND_NON_VEG");
        body.put("cuisines", List.of("Biryani"));
        body.put("avgPreparationMinutes", 20);
        body.put("legalName", "Biryani House Foods Pvt Ltd");
        body.put("businessType", "PRIVATE_LIMITED");
        body.put("pan", "ABCDE1234F");
        body.put("fssaiLicenceNumber",
                String.format("%014d", ThreadLocalRandom.current().nextLong(10_000_000_000_000L, 99_999_999_999_999L)));
        body.put("fssaiLicenceExpiresOn", LocalDate.now().plusYears(2).toString());
        body.put("address", Map.of("addressLine1", "No. 9", "city", "Patna", "state", "Bihar", "postalCode", "800001"));
        body.put("latitude", latitude);
        body.put("longitude", longitude);
        body.put("acceptTerms", true);
        JsonNode registered = json(mvc.perform(post("/v1/food-vendors/register")
                        .header("X-Client-Type", "ANDROID")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated()));
        String token = registered.get("accessToken").asText();
        restaurantToken = token;
        jdbc.update("update food_vendors set verification_status = 'ACTIVE', accepting_orders = true where id = ?::uuid",
                registered.get("vendor").get("id").asText());

        String categoryId = json(call(post("/v1/food-vendors/me/menu/categories"), token, Map.of("name", "Biryani"))
                .andExpect(status().isCreated())).get("id").asText();
        Map<String, Object> dish = new HashMap<>();
        dish.put("categoryId", categoryId);
        dish.put("name", "Chicken Biryani");
        dish.put("foodType", "NON_VEG");
        dish.put("variants", List.of(Map.of("name", "Half", "price", 120),
                Map.of("name", "Full", "price", 200, "defaultVariant", true)));
        return json(call(post("/v1/food-vendors/me/menu/items"), token, dish)
                .andExpect(status().isCreated())).get("id").asText();
    }

    /** Active 24-hour store at the test location with milk: price 30, stock 10. */
    private String setUpStoreWithMilk() throws Exception {
        String phone = "+9196" + String.format("%08d", ThreadLocalRandom.current().nextInt(100_000_000));
        Map<String, Object> body = new HashMap<>();
        body.put("fullName", "Rahul Verma");
        body.put("email", "fc-" + UUID.randomUUID() + "@example.com");
        body.put("phone", phone);
        body.put("phoneVerificationId", verifyPhone(phone));
        body.put("password", "Str0ngPassw0rd");
        body.put("centerName", "QuickMart Food Test");
        body.put("serviceRadiusKm", 3.0);
        body.put("storageAreaSqFt", 3500);
        body.put("avgDispatchMinutes", 3);
        body.put("legalName", "QuickMart Retail Pvt Ltd");
        body.put("businessType", "PRIVATE_LIMITED");
        body.put("gstin", "29ABCDE1234F1Z5");
        body.put("pan", "ABCDE1234F");
        body.put("fssaiLicenceNumber",
                String.format("%014d", ThreadLocalRandom.current().nextLong(10_000_000_000_000L, 99_999_999_999_999L)));
        body.put("fssaiLicenceExpiresOn", LocalDate.now().plusYears(2).toString());
        body.put("address", Map.of("addressLine1", "No. 5", "city", "Patna", "state", "Bihar", "postalCode", "800001"));
        body.put("latitude", latitude);
        body.put("longitude", longitude);
        body.put("acceptTerms", true);
        JsonNode registered = json(mvc.perform(post("/v1/fulfilment-centers/register")
                        .header("X-Client-Type", "ANDROID")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated()));
        String token = registered.get("accessToken").asText();
        storeToken = token;
        jdbc.update("update fulfilment_centers set verification_status = 'ACTIVE', accepting_orders = true "
                + "where id = ?::uuid", registered.get("center").get("id").asText());

        String categoryId = json(call(post("/v1/fulfilment-centers/me/catalog/categories"), token,
                Map.of("name", "Dairy")).andExpect(status().isCreated())).get("id").asText();
        Map<String, Object> product = new HashMap<>();
        product.put("categoryId", categoryId);
        product.put("name", "Toned Milk");
        product.put("sku", "MILK-500");
        product.put("quantityValue", 500);
        product.put("unit", "ML");
        product.put("storageType", "AMBIENT");
        product.put("foodType", "VEG");
        product.put("price", 30);
        product.put("stockQuantity", 10);
        return json(call(post("/v1/fulfilment-centers/me/catalog/products"), token, product)
                .andExpect(status().isCreated())).get("id").asText();
    }

    private String registerOnlineRider() throws Exception {
        String phone = "+9195" + String.format("%08d", ThreadLocalRandom.current().nextInt(100_000_000));
        Map<String, Object> body = new HashMap<>();
        body.put("fullName", "Arjun Singh");
        body.put("email", "rider-" + UUID.randomUUID() + "@example.com");
        body.put("phone", phone);
        body.put("phoneVerificationId", verifyPhone(phone));
        body.put("password", "Str0ngPassw0rd");
        body.put("dateOfBirth", "1998-06-15");
        body.put("address", Map.of("addressLine1", "Flat 7", "city", "Patna", "state", "Bihar", "postalCode", "800001"));
        body.put("vehicle", Map.of("vehicleType", "SCOOTER",
                "registrationNumber", "BR01AB" + ThreadLocalRandom.current().nextInt(1000, 9999)));
        body.put("bankAccount", Map.of("accountHolderName", "Arjun Singh", "accountNumber", "123456789012",
                "ifsc", "hdfc0001234"));
        body.put("acceptTerms", true);
        JsonNode registered = json(mvc.perform(post("/v1/delivery-persons/register/direct")
                        .header("X-Client-Type", "ANDROID")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isCreated()));
        jdbc.update("update delivery_persons set verification_status = 'ACTIVE' where id = ?::uuid",
                registered.get("deliveryPerson").get("id").asText());
        String token = registered.get("accessToken").asText();
        call(put("/v1/delivery-persons/me/duty"), token,
                Map.of("status", "ONLINE", "latitude", latitude + 0.01, "longitude", longitude))
                .andExpect(status().isOk());
        return token;
    }

    private String registerCustomer() throws Exception {
        return json(mvc.perform(post("/v1/auth/register")
                        .header("X-Client-Type", "ANDROID")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("fullName", "Priya Sharma",
                                "email", "eater-" + UUID.randomUUID() + "@example.com",
                                "password", "Str0ngPassw0rd"))))
                .andExpect(status().isCreated())).get("accessToken").asText();
    }

    private String addAddress(String customer) throws Exception {
        return json(call(post("/v1/customers/me/addresses"), customer, Map.of("addressLine1", "Flat 2",
                "city", "Patna", "state", "Bihar", "postalCode", "800001",
                "latitude", latitude + 0.005, "longitude", longitude + 0.005))
                .andExpect(status().isCreated())).get("id").asText();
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

    private ResultActions call(MockHttpServletRequestBuilder request, String token, Object body) throws Exception {
        request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
        }
        return mvc.perform(request);
    }

    private JsonNode json(ResultActions result) throws Exception {
        return objectMapper.readTree(result.andReturn().getResponse().getContentAsString());
    }
}


