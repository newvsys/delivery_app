package com.delivery.order;

import com.delivery.order.service.GroceryOrderPaymentService;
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
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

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

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class GroceryOrderIntegrationTest {

    private static final String OTP = "1234";
    private static final String KEY_SECRET = "test-key-secret";
    private static final String WEBHOOK_SECRET = "test-webhook-secret";
    private static final AtomicInteger RAZORPAY_IDS = new AtomicInteger();

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private GroceryOrderPaymentService orderPaymentService;

    @MockBean
    private Msg91OtpClient msg91;

    @MockBean
    private MediaStorage mediaStorage;

    @MockBean
    private PaymentGateway gateway;

    private double latitude;
    private double longitude;
    /** Token of the fulfilment center created by {@link #setUpStoreWithMilk()}. */
    private String centerToken;

    @BeforeEach
    void mocks() {
        when(msg91.sendOtp(anyString())).thenAnswer(inv -> "req-" + UUID.randomUUID());
        when(msg91.verifyOtp(anyString(), anyString())).thenAnswer(inv -> OTP.equals(inv.getArgument(1)));
        when(gateway.keyId()).thenReturn("rzp_test_dummy");
        when(gateway.createOrder(anyLong(), anyString(), anyString(), anyMap())).thenAnswer(inv ->
                new PaymentGateway.GatewayOrder("order_T" + RAZORPAY_IDS.incrementAndGet(), inv.getArgument(0), "INR"));
        when(gateway.refund(anyString(), anyLong(), anyMap())).thenReturn("rfnd_T1");
        when(gateway.findCapturedPayment(anyString())).thenReturn(Optional.empty());
        // real signature checks with the test secrets
        when(gateway.isValidPaymentSignature(any(), any(), any())).thenAnswer(inv -> HmacSignatures.matches(
                inv.getArgument(0) + "|" + inv.getArgument(1), KEY_SECRET, inv.getArgument(2)));
        when(gateway.isValidWebhookSignature(any(), any())).thenAnswer(inv -> HmacSignatures.matches(
                inv.getArgument(0), WEBHOOK_SECRET, inv.getArgument(1)));
        // a unique location so other tests' stores do not interfere
        latitude = 26 + ThreadLocalRandom.current().nextDouble(3);
        longitude = 86 + ThreadLocalRandom.current().nextDouble(3);
    }

    @Test
    void customerSearchesAddsToCartPaysOnlineAndCancelsWithRefund() throws Exception {
        String productId = setUpStoreWithMilk();
        String customer = registerCustomer();
        String addressId = addAddress(customer);

        // search at the store serving the location
        mvc.perform(get("/v1/catalog/grocery/search").param("latitude", "" + latitude)
                        .param("longitude", "" + longitude).param("q", "taaza"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.store.centerName").value("QuickMart Test"))
                .andExpect(jsonPath("$.products.content[0].id").value(productId))
                .andExpect(jsonPath("$.products.content[0].maxOrderQuantity").value(6));

        // cart: below the minimum order value first
        call(post("/v1/customers/me/grocery-cart/items"), customer, Map.of("productId", productId, "quantity", 3))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].quantity").value(3))
                .andExpect(jsonPath("$.bill.itemTotal").value(90.0))
                .andExpect(jsonPath("$.canCheckout").value(false))
                .andExpect(jsonPath("$.issues[0]").value("MIN_ORDER_VALUE_NOT_MET"));
        call(post("/v1/customers/me/grocery-orders"), customer, Map.of("addressId", addressId, "paymentMethod", "ONLINE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MIN_ORDER_VALUE_NOT_MET"));
        call(post("/v1/customers/me/grocery-cart/items"), customer, Map.of("productId", productId, "quantity", 4))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));
        call(put("/v1/customers/me/grocery-cart/items/" + productId), customer, Map.of("quantity", 4))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itemCount").value(4))
                .andExpect(jsonPath("$.bill.itemTotal").value(120.0))
                .andExpect(jsonPath("$.bill.mrpTotal").value(128.0))
                .andExpect(jsonPath("$.bill.savings").value(8.0))
                .andExpect(jsonPath("$.bill.deliveryFee").value(30.0))
                .andExpect(jsonPath("$.bill.handlingFee").value(5.0))
                .andExpect(jsonPath("$.bill.grandTotal").value(155.0))
                .andExpect(jsonPath("$.canCheckout").value(true));

        // checkout: stock reserved, cart emptied, Razorpay checkout options returned
        JsonNode checkout = json(call(post("/v1/customers/me/grocery-orders"), customer,
                Map.of("addressId", addressId, "paymentMethod", "ONLINE", "customerNote", "Ring the bell"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.order.status").value("PAYMENT_PENDING"))
                .andExpect(jsonPath("$.order.paymentStatus").value("PENDING"))
                .andExpect(jsonPath("$.order.bill.totalAmount").value(155.0))
                .andExpect(jsonPath("$.order.items[0].quantity").value(4))
                .andExpect(jsonPath("$.payment.keyId").value("rzp_test_dummy"))
                .andExpect(jsonPath("$.payment.amount").value(15500))
                .andExpect(jsonPath("$.payment.currency").value("INR")));
        String orderId = checkout.get("order").get("id").asText();
        String razorpayOrderId = checkout.get("payment").get("razorpayOrderId").asText();
        assertEquals(6, stockOf(productId));
        call(get("/v1/customers/me/grocery-cart"), customer, null)
                .andExpect(jsonPath("$.items.length()").value(0))
                .andExpect(jsonPath("$.issues[0]").value("EMPTY"));

        // retrying the payment reuses the open Razorpay order
        call(post("/v1/customers/me/grocery-orders/" + orderId + "/payment"), customer, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.razorpayOrderId").value(razorpayOrderId));

        // failed attempt is recorded, a tampered signature is rejected
        call(post("/v1/customers/me/grocery-orders/" + orderId + "/payment/failure"), customer,
                Map.of("razorpayOrderId", razorpayOrderId, "code", "BAD_REQUEST_ERROR", "description", "Declined"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PAYMENT_PENDING"));
        call(post("/v1/customers/me/grocery-orders/" + orderId + "/payment/verify"), customer,
                Map.of("razorpay_order_id", razorpayOrderId, "razorpay_payment_id", "pay_T1",
                        "razorpay_signature", "deadbeef"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAYMENT_SIGNATURE"));

        // successful payment (idempotent)
        Map<String, Object> success = Map.of("razorpay_order_id", razorpayOrderId, "razorpay_payment_id", "pay_T1",
                "razorpay_signature", HmacSignatures.sign(razorpayOrderId + "|pay_T1", KEY_SECRET));
        for (int i = 0; i < 2; i++) {
            call(post("/v1/customers/me/grocery-orders/" + orderId + "/payment/verify"), customer, success)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.status").value("PLACED"))
                    .andExpect(jsonPath("$.paymentStatus").value("PAID"))
                    .andExpect(jsonPath("$.paidAt").isNotEmpty());
        }
        call(post("/v1/customers/me/grocery-orders/" + orderId + "/payment"), customer, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("PAYMENT_NOT_PENDING"));

        // history
        call(get("/v1/customers/me/grocery-orders"), customer, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(orderId))
                .andExpect(jsonPath("$.content[0].storeName").value("QuickMart Test"));

        // cancel: stock released and the payment refunded
        call(post("/v1/customers/me/grocery-orders/" + orderId + "/cancel"), customer, Map.of("reason", "Changed mind"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledBy").value("CUSTOMER"))
                .andExpect(jsonPath("$.paymentStatus").value("REFUNDED"));
        verify(gateway).refund(eq("pay_T1"), eq(15500L), anyMap());
        assertEquals(10, stockOf(productId));
        call(post("/v1/customers/me/grocery-orders/" + orderId + "/cancel"), customer, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_CANCELLABLE"));

        // other customers cannot see the order
        call(get("/v1/customers/me/grocery-orders/" + orderId), registerCustomer(), null)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
    }

    @Test
    void webhookConfirmsPaymentAndUnpaidOrdersExpire() throws Exception {
        String productId = setUpStoreWithMilk();
        String customer = registerCustomer();
        String addressId = addAddress(customer);

        // paid via webhook (the app never called verify)
        JsonNode first = placeOnlineOrder(customer, productId, addressId, 5);
        String razorpayOrderId = first.get("payment").get("razorpayOrderId").asText();
        String event = objectMapper.writeValueAsString(Map.of("event", "payment.captured", "payload",
                Map.of("payment", Map.of("entity", Map.of("id", "pay_W1", "order_id", razorpayOrderId,
                        "amount", 18500, "status", "captured")))));
        mvc.perform(post("/v1/payments/razorpay/webhook").contentType(MediaType.APPLICATION_JSON).content(event)
                        .header("X-Razorpay-Signature", "bad"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PAYMENT_SIGNATURE"));
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/v1/payments/razorpay/webhook").contentType(MediaType.APPLICATION_JSON).content(event)
                            .header("X-Razorpay-Signature", HmacSignatures.sign(event, WEBHOOK_SECRET)))
                    .andExpect(status().isOk());
        }
        call(get("/v1/customers/me/grocery-orders/" + first.get("order").get("id").asText()), customer, null)
                .andExpect(jsonPath("$.status").value("PLACED"))
                .andExpect(jsonPath("$.paymentStatus").value("PAID"));
        assertEquals(5, stockOf(productId));

        // unpaid order expires: cancelled by the system and the stock released
        JsonNode second = placeOnlineOrder(customer, productId, addressId, 4);
        String secondId = second.get("order").get("id").asText();
        assertEquals(1, stockOf(productId));
        jdbc.update("update grocery_orders set payment_expires_at = payment_expires_at - interval '1' hour "
                + "where id = ?::uuid", secondId);
        orderPaymentService.expireIfOverdue(UUID.fromString(secondId));
        call(get("/v1/customers/me/grocery-orders/" + secondId), customer, null)
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledBy").value("SYSTEM"))
                .andExpect(jsonPath("$.paymentStatus").value("VOID"));
        assertEquals(5, stockOf(productId));

        // cash on delivery is placed at once
        call(post("/v1/customers/me/grocery-cart/items"), customer, Map.of("productId", productId, "quantity", 4))
                .andExpect(status().isOk());
        call(post("/v1/customers/me/grocery-orders"), customer,
                Map.of("addressId", addressId, "paymentMethod", "CASH_ON_DELIVERY"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.order.status").value("PLACED"))
                .andExpect(jsonPath("$.payment").doesNotExist());
    }

    @Test
    void storePacksAndRiderPicksUpAndDeliversWithOtp() throws Exception {
        String productId = setUpStoreWithMilk();
        String store = centerToken;
        String customer = registerCustomer();
        String addressId = addAddress(customer);
        String rider = registerActiveRider();

        // cash on delivery order: 4 x 30 + 30 delivery + 5 handling = 155
        call(post("/v1/customers/me/grocery-cart/items"), customer, Map.of("productId", productId, "quantity", 4))
                .andExpect(status().isOk());
        String orderId = json(call(post("/v1/customers/me/grocery-orders"), customer,
                Map.of("addressId", addressId, "paymentMethod", "CASH_ON_DELIVERY"))
                .andExpect(status().isCreated())).get("order").get("id").asText();

        // rider must be online with a location
        call(get("/v1/delivery-persons/me/delivery-requests"), rider, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("RIDER_OFFLINE"));
        call(put("/v1/delivery-persons/me/duty"), rider, Map.of("status", "ONLINE"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("LOCATION_REQUIRED"));
        call(put("/v1/delivery-persons/me/duty"), rider,
                Map.of("status", "ONLINE", "latitude", latitude + 0.01, "longitude", longitude))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availabilityStatus").value("ONLINE"));

        // not offered before the store accepts
        call(get("/v1/delivery-persons/me/delivery-requests"), rider, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.orderId == '" + orderId + "')]").isEmpty());
        call(get("/v1/fulfilment-centers/me/orders").param("status", "PLACED"), store, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].id").value(orderId));
        call(post("/v1/fulfilment-centers/me/orders/" + orderId + "/accept"), store, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.deliveryOtp").doesNotExist());

        // delivery request with payout (distance ~0.75 km -> 25 + 1 x 6) and cash to collect
        call(get("/v1/delivery-persons/me/delivery-requests"), rider, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].orderId").value(orderId))
                .andExpect(jsonPath("$[0].pickup.storeName").value("QuickMart Test"))
                .andExpect(jsonPath("$[0].payout").value(31.0))
                .andExpect(jsonPath("$[0].amountToCollect").value(155.0))
                .andExpect(jsonPath("$[0].readyForPickup").value(false));
        call(post("/v1/delivery-persons/me/delivery-requests/" + orderId + "/accept"), rider, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.drop.phone").doesNotExist())
                .andExpect(jsonPath("$.items[0].quantity").value(4));
        call(get("/v1/delivery-persons/me/duty"), rider, null)
                .andExpect(jsonPath("$.availabilityStatus").value("BUSY"))
                .andExpect(jsonPath("$.activeDeliveries").value(1));
        call(post("/v1/delivery-persons/me/delivery-requests/" + orderId + "/accept"), registerOnlineRider(), null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_ALREADY_ASSIGNED"));
        call(put("/v1/delivery-persons/me/duty"), rider, Map.of("status", "OFFLINE"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("HAS_ACTIVE_DELIVERIES"));

        // pickup only once packed
        call(post("/v1/delivery-persons/me/deliveries/" + orderId + "/pickup"), rider, null)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ORDER_STATUS_CONFLICT"));
        call(post("/v1/fulfilment-centers/me/orders/" + orderId + "/packed"), store, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PACKED"));
        call(post("/v1/delivery-persons/me/deliveries/" + orderId + "/pickup"), rider, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OUT_FOR_DELIVERY"))
                .andExpect(jsonPath("$.pickedUpAt").isNotEmpty());

        // live tracking for the customer, who also sees the delivery OTP
        call(put("/v1/delivery-persons/me/location"), rider,
                Map.of("latitude", latitude + 0.004, "longitude", longitude + 0.004))
                .andExpect(status().isNoContent());
        JsonNode tracked = json(call(get("/v1/customers/me/grocery-orders/" + orderId), customer, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("OUT_FOR_DELIVERY"))
                .andExpect(jsonPath("$.deliveryPartner.name").value("Arjun Singh"))
                .andExpect(jsonPath("$.deliveryPartner.latitude").isNumber()));
        String otp = tracked.get("deliveryOtp").asText();
        assertEquals(4, otp.length());
        call(get("/v1/fulfilment-centers/me/orders/" + orderId), store, null)
                .andExpect(jsonPath("$.deliveryOtp").doesNotExist());

        // hand-over: wrong code, missing cash confirmation, then success
        call(post("/v1/delivery-persons/me/deliveries/" + orderId + "/arrived"), rider, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.arrivedAt").isNotEmpty())
                .andExpect(jsonPath("$.drop.phone").doesNotExist()); // customer registered without a phone
        String wrongOtp = otp.equals("0000") ? "1111" : "0000";
        call(post("/v1/delivery-persons/me/deliveries/" + orderId + "/deliver"), rider, Map.of("otp", wrongOtp))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_DELIVERY_OTP"));
        assertEquals(1, jdbc.queryForObject("select delivery_otp_attempts from grocery_orders where id = ?::uuid",
                Integer.class, orderId));
        call(post("/v1/delivery-persons/me/deliveries/" + orderId + "/deliver"), rider, Map.of("otp", otp))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
        call(post("/v1/delivery-persons/me/deliveries/" + orderId + "/deliver"), rider,
                Map.of("otp", otp, "cashCollected", true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DELIVERED"))
                .andExpect(jsonPath("$.paymentStatus").value("PAID"))
                .andExpect(jsonPath("$.payout").value(31.0));

        call(get("/v1/customers/me/grocery-orders/" + orderId), customer, null)
                .andExpect(jsonPath("$.status").value("DELIVERED"))
                .andExpect(jsonPath("$.deliveredAt").isNotEmpty())
                .andExpect(jsonPath("$.deliveryOtp").doesNotExist());
        call(get("/v1/delivery-persons/me/duty"), rider, null)
                .andExpect(jsonPath("$.availabilityStatus").value("ONLINE"))
                .andExpect(jsonPath("$.activeDeliveries").value(0))
                .andExpect(jsonPath("$.totalDeliveries").value(1));
        call(get("/v1/delivery-persons/me/deliveries").param("active", "false"), rider, null)
                .andExpect(jsonPath("$.content[0].orderId").value(orderId));
        call(get("/v1/delivery-persons/me/earnings"), rider, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.deliveries").value(1))
                .andExpect(jsonPath("$.totalPayout").value(31.0))
                .andExpect(jsonPath("$.cashCollected").value(155.0));

        // store cancels an order after a rider took it: the rider is freed
        call(post("/v1/customers/me/grocery-cart/items"), customer, Map.of("productId", productId, "quantity", 4))
                .andExpect(status().isOk());
        String second = json(call(post("/v1/customers/me/grocery-orders"), customer,
                Map.of("addressId", addressId, "paymentMethod", "CASH_ON_DELIVERY"))
                .andExpect(status().isCreated())).get("order").get("id").asText();
        call(post("/v1/fulfilment-centers/me/orders/" + second + "/accept"), store, null).andExpect(status().isOk());
        call(post("/v1/delivery-persons/me/delivery-requests/" + second + "/accept"), rider, null)
                .andExpect(status().isOk());
        call(post("/v1/fulfilment-centers/me/orders/" + second + "/cancel"), store, Map.of("reason", "Milk damaged"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.cancelledBy").value("STORE"));
        call(get("/v1/delivery-persons/me/duty"), rider, null)
                .andExpect(jsonPath("$.availabilityStatus").value("ONLINE"));
        call(put("/v1/delivery-persons/me/duty"), rider, Map.of("status", "OFFLINE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availabilityStatus").value("OFFLINE"));
    }

    private String registerOnlineRider() throws Exception {
        String token = registerActiveRider();
        call(put("/v1/delivery-persons/me/duty"), token,
                Map.of("status", "ONLINE", "latitude", latitude, "longitude", longitude))
                .andExpect(status().isOk());
        return token;
    }

    // ================================================================ helpers

    private String registerActiveRider() throws Exception {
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
        return registered.get("accessToken").asText();
    }

    private JsonNode placeOnlineOrder(String customer, String productId, String addressId, int quantity) throws Exception {
        call(post("/v1/customers/me/grocery-cart/items"), customer,
                Map.of("productId", productId, "quantity", quantity)).andExpect(status().isOk());
        return json(call(post("/v1/customers/me/grocery-orders"), customer,
                Map.of("addressId", addressId, "paymentMethod", "ONLINE")).andExpect(status().isCreated()));
    }

    /** Active 24-hour store at the test location with one product: price 30, MRP 32, stock 10, max 6 per order. */
    private String setUpStoreWithMilk() throws Exception {
        String phone = "+9196" + String.format("%08d", ThreadLocalRandom.current().nextInt(100_000_000));
        Map<String, Object> body = new HashMap<>();
        body.put("fullName", "Rahul Verma");
        body.put("email", "fc-" + UUID.randomUUID() + "@example.com");
        body.put("phone", phone);
        body.put("phoneVerificationId", verifyPhone(phone));
        body.put("password", "Str0ngPassw0rd");
        body.put("centerName", "QuickMart Test");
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
        centerToken = token;
        jdbc.update("update fulfilment_centers set verification_status = 'ACTIVE', accepting_orders = true "
                + "where id = ?::uuid", registered.get("center").get("id").asText());

        String categoryId = json(call(post("/v1/fulfilment-centers/me/catalog/categories"), token,
                Map.of("name", "Dairy")).andExpect(status().isCreated())).get("id").asText();
        Map<String, Object> product = new HashMap<>();
        product.put("categoryId", categoryId);
        product.put("name", "Amul Taaza Toned Milk");
        product.put("brand", "Amul");
        product.put("sku", "AMUL-TAAZA-500");
        product.put("quantityValue", 500);
        product.put("unit", "ML");
        product.put("storageType", "AMBIENT");
        product.put("foodType", "VEG");
        product.put("price", 30);
        product.put("mrp", 32);
        product.put("stockQuantity", 10);
        product.put("maxPerOrder", 6);
        return json(call(post("/v1/fulfilment-centers/me/catalog/products"), token, product)
                .andExpect(status().isCreated())).get("id").asText();
    }

    private String registerCustomer() throws Exception {
        return json(mvc.perform(post("/v1/auth/register")
                        .header("X-Client-Type", "ANDROID")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("fullName", "Priya Sharma",
                                "email", "shopper-" + UUID.randomUUID() + "@example.com",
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

    private int stockOf(String productId) {
        return jdbc.queryForObject("select stock_quantity from grocery_products where id = ?::uuid", Integer.class,
                productId);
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


