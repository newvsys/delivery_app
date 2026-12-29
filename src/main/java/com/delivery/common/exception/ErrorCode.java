package com.delivery.common.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * Stable, machine-readable error codes returned to clients in the {@code code} property
 * of every error response, so web / iOS / Android apps can branch on them reliably.
 */
@Getter
public enum ErrorCode {

    VALIDATION_FAILED(HttpStatus.BAD_REQUEST, "Request validation failed."),
    MALFORMED_REQUEST(HttpStatus.BAD_REQUEST, "Request body is missing or malformed."),
    INVALID_CLIENT_TYPE(HttpStatus.BAD_REQUEST, "Header X-Client-Type is required and must be one of WEB, IOS, ANDROID."),
    INVALID_PASSWORD(HttpStatus.BAD_REQUEST, "Password does not meet the password policy."),
    OPERATION_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "This operation is not allowed."),
    PHONE_VERIFICATION_REQUIRED(HttpStatus.BAD_REQUEST, "The phone number must be verified with an OTP before registration."),
    INVALID_OTP(HttpStatus.BAD_REQUEST, "The OTP is invalid."),
    PHONE_VERIFICATION_EXPIRED(HttpStatus.BAD_REQUEST, "The phone verification has expired or was already used. Please request a new OTP."),
    ACCOUNT_HAS_NO_PHONE(HttpStatus.BAD_REQUEST, "This account has no mobile number to send an OTP to. Please contact customer support."),
    ADDRESS_LIMIT_REACHED(HttpStatus.BAD_REQUEST, "The maximum number of saved addresses has been reached."),
    LIMIT_REACHED(HttpStatus.BAD_REQUEST, "The maximum number of items has been reached."),
    INVALID_PARTNER_CODE(HttpStatus.BAD_REQUEST, "No active delivery partner exists with this partner code."),
    DIRECT_RIDER_CANNOT_JOIN_PARTNER(HttpStatus.BAD_REQUEST, "A direct delivery person cannot join a delivery partner."),
    INVALID_STATUS_TRANSITION(HttpStatus.BAD_REQUEST, "This status change is not allowed."),
    DOCUMENTS_PENDING_REVIEW(HttpStatus.BAD_REQUEST, "All documents must be reviewed (verified or rejected) and at least one verified before the account can be activated."),
    INVALID_FILE(HttpStatus.BAD_REQUEST, "The file is empty or its type is not supported."),
    INVALID_FILE_REFERENCE(HttpStatus.BAD_REQUEST, "The file does not exist, does not belong to you, was already used or was uploaded for another purpose."),
    STORAGE_NOT_SUPPORTED(HttpStatus.BAD_REQUEST, "The fulfilment center has no storage of this type (chilled / frozen)."),
    CART_EMPTY(HttpStatus.BAD_REQUEST, "The cart is empty."),
    MIN_ORDER_VALUE_NOT_MET(HttpStatus.BAD_REQUEST, "The item total is below the minimum order value."),
    ADDRESS_NOT_SERVICEABLE(HttpStatus.BAD_REQUEST, "The store does not deliver to this address."),
    INVALID_PAYMENT_SIGNATURE(HttpStatus.BAD_REQUEST, "The payment could not be verified."),
    INVALID_DELIVERY_OTP(HttpStatus.BAD_REQUEST, "The delivery OTP is incorrect. Ask the customer for the code shown in their app."),
    LOCATION_REQUIRED(HttpStatus.BAD_REQUEST, "Share your current location first."),

    UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "Authentication is required or the access token is invalid or expired."),
    INVALID_CREDENTIALS(HttpStatus.UNAUTHORIZED, "Invalid email/phone or password."),
    INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "Refresh token is invalid, expired or revoked. Please sign in again."),

    ACCESS_DENIED(HttpStatus.FORBIDDEN, "You do not have permission to perform this action."),
    ACCOUNT_DISABLED(HttpStatus.FORBIDDEN, "This account has been disabled."),
    ACCOUNT_NOT_ACTIVE(HttpStatus.FORBIDDEN, "Your account is not active yet. An administrator must review and approve your details and documents before you can use this feature."),

    USER_NOT_FOUND(HttpStatus.NOT_FOUND, "User not found."),
    ACCOUNT_NOT_REGISTERED(HttpStatus.NOT_FOUND, "No account is registered with this email address or mobile number."),
    PHONE_VERIFICATION_NOT_FOUND(HttpStatus.NOT_FOUND, "Phone verification not found."),
    ADDRESS_NOT_FOUND(HttpStatus.NOT_FOUND, "Address not found."),
    DELIVERY_PARTNER_NOT_FOUND(HttpStatus.NOT_FOUND, "Delivery partner not found."),
    DELIVERY_PERSON_NOT_FOUND(HttpStatus.NOT_FOUND, "Delivery person not found."),
    DOCUMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "Document not found."),
    PARTNER_ASSOCIATION_NOT_FOUND(HttpStatus.NOT_FOUND, "Partner association not found."),
    FOOD_VENDOR_NOT_FOUND(HttpStatus.NOT_FOUND, "Food vendor not found."),
    FULFILMENT_CENTER_NOT_FOUND(HttpStatus.NOT_FOUND, "Grocery fulfilment center not found."),
    MENU_CATEGORY_NOT_FOUND(HttpStatus.NOT_FOUND, "Menu category not found."),
    MENU_ITEM_NOT_FOUND(HttpStatus.NOT_FOUND, "Menu item not found."),
    MENU_ITEM_VARIANT_NOT_FOUND(HttpStatus.NOT_FOUND, "Menu item variant not found."),
    GROCERY_CATEGORY_NOT_FOUND(HttpStatus.NOT_FOUND, "Grocery category not found."),
    GROCERY_PRODUCT_NOT_FOUND(HttpStatus.NOT_FOUND, "Grocery product not found."),
    GROCERY_NOT_SERVICEABLE(HttpStatus.NOT_FOUND, "Grocery delivery is not available at this location yet."),
    CART_ITEM_NOT_FOUND(HttpStatus.NOT_FOUND, "The product is not in the cart."),
    ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "Order not found."),
    PAYMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "Payment not found."),
    SUPPORT_CONVERSATION_NOT_FOUND(HttpStatus.NOT_FOUND, "Support conversation not found."),
    SUPPORT_AGENT_NOT_FOUND(HttpStatus.NOT_FOUND, "Support agent not found."),



    EMAIL_ALREADY_REGISTERED(HttpStatus.CONFLICT, "An account with this email already exists."),
    PHONE_ALREADY_REGISTERED(HttpStatus.CONFLICT, "An account with this phone number already exists."),
    ACCOUNT_ALREADY_EXISTS(HttpStatus.CONFLICT, "An account with these details already exists."),
    GSTIN_ALREADY_REGISTERED(HttpStatus.CONFLICT, "A delivery partner with this GSTIN already exists."),
    VEHICLE_ALREADY_REGISTERED(HttpStatus.CONFLICT, "A vehicle with this registration number already exists."),
    ALREADY_WITH_PARTNER(HttpStatus.CONFLICT, "The delivery person already has an active or pending delivery partner."),
    FSSAI_LICENCE_ALREADY_REGISTERED(HttpStatus.CONFLICT, "A business with this FSSAI licence number is already registered."),
    MENU_CATEGORY_ALREADY_EXISTS(HttpStatus.CONFLICT, "A menu category with this name already exists."),
    MENU_CATEGORY_NOT_EMPTY(HttpStatus.CONFLICT, "The menu category still contains items. Move or delete them first."),
    GROCERY_CATEGORY_ALREADY_EXISTS(HttpStatus.CONFLICT, "A grocery category with this name already exists."),
    GROCERY_CATEGORY_NOT_EMPTY(HttpStatus.CONFLICT, "The grocery category still contains products or subcategories. Move or delete them first."),
    SKU_ALREADY_EXISTS(HttpStatus.CONFLICT, "A product with this SKU already exists in this fulfilment center."),
    INSUFFICIENT_STOCK(HttpStatus.CONFLICT, "Not enough stock for this change."),
    CART_STORE_MISMATCH(HttpStatus.CONFLICT, "Your cart has products from another store. Clear the cart or add with replaceCart=true."),
    CART_VENDOR_MISMATCH(HttpStatus.CONFLICT, "Your food cart has dishes from another restaurant. Clear the cart or add with replaceCart=true."),
    CART_ITEMS_UNAVAILABLE(HttpStatus.CONFLICT, "Some products in the cart are unavailable or exceed the available quantity. Please review the cart."),
    STORE_CLOSED(HttpStatus.CONFLICT, "The store is not accepting orders right now."),
    RESTAURANT_CLOSED(HttpStatus.CONFLICT, "The restaurant is not accepting orders right now."),
    ORDER_NOT_CANCELLABLE(HttpStatus.CONFLICT, "The order can no longer be cancelled."),
    PAYMENT_NOT_PENDING(HttpStatus.CONFLICT, "The order is not awaiting an online payment."),
    ORDER_STATUS_CONFLICT(HttpStatus.CONFLICT, "The order is not in a state that allows this action."),
    ORDER_ALREADY_ASSIGNED(HttpStatus.CONFLICT, "Another delivery partner has already accepted this order."),
    RIDER_OFFLINE(HttpStatus.CONFLICT, "Go online to receive and accept delivery requests."),
    ACTIVE_DELIVERY_LIMIT_REACHED(HttpStatus.CONFLICT, "Finish your current deliveries before accepting another one."),
    ORDER_TYPE_MISMATCH(HttpStatus.CONFLICT, "Food and grocery orders are picked up and delivered separately. Finish your current deliveries before accepting this one."),
    HAS_ACTIVE_DELIVERIES(HttpStatus.CONFLICT, "Finish or release your active deliveries before going offline."),
    CONCURRENT_MODIFICATION(HttpStatus.CONFLICT, "The resource was modified concurrently. Please retry."),
    EMAIL_NOT_CONFIGURED(HttpStatus.CONFLICT, "E-mail notifications are disabled or not fully configured."),
    PUSH_NOT_CONFIGURED(HttpStatus.CONFLICT, "Push notifications are disabled or Firebase is not configured."),
    SUPPORT_CONVERSATION_CLOSED(HttpStatus.CONFLICT, "This support conversation is closed. Please start a new chat."),
    SUPPORT_CONVERSATION_ALREADY_ASSIGNED(HttpStatus.CONFLICT, "Another support agent is already handling this conversation."),
    SUPPORT_CONVERSATION_STATE_CONFLICT(HttpStatus.CONFLICT, "The support conversation is not in a state that allows this action."),
    SUPPORT_AGENT_UNAVAILABLE(HttpStatus.CONFLICT, "The support agent is not online or has no free chat slot."),


    ACCOUNT_LOCKED(HttpStatus.LOCKED, "Too many failed sign-in attempts. Please try again later."),

    FILE_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "The file is too large."),
    OTP_LIMIT_EXCEEDED(HttpStatus.TOO_MANY_REQUESTS, "Too many OTP requests or attempts. Please try again later."),

    OTP_PROVIDER_ERROR(HttpStatus.BAD_GATEWAY, "Could not send or verify the OTP right now. Please try again."),
    STORAGE_UNAVAILABLE(HttpStatus.BAD_GATEWAY, "Could not store or retrieve the file right now. Please try again."),
    PAYMENT_GATEWAY_ERROR(HttpStatus.BAD_GATEWAY, "The payment gateway could not be reached. Please try again."),
    EMAIL_PROVIDER_ERROR(HttpStatus.BAD_GATEWAY, "The e-mail provider rejected the request or could not be reached."),

    INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.");

    private final HttpStatus status;
    private final String defaultMessage;

    ErrorCode(HttpStatus status, String defaultMessage) {
        this.status = status;
        this.defaultMessage = defaultMessage;
    }
}

