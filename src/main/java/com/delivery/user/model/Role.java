package com.delivery.user.model;

/**
 * Application roles. Public self-registration creates {@link #CUSTOMER}, {@link #DELIVERY_PARTNER}
 * (via /v1/delivery-partners/register), {@link #DELIVERY_PERSON} (via /v1/delivery-persons/register),
 * {@link #FOOD_VENDOR} (via /v1/food-vendors/register) or {@link #FULFILMENT_CENTER}
 * (via /v1/fulfilment-centers/register); other roles are granted by an administrator.
 */
public enum Role {
    CUSTOMER,
    /** Delivery partner company / fleet owner. */
    DELIVERY_PARTNER,
    /** Individual rider who delivers orders. */
    DELIVERY_PERSON,
    RESTAURANT_OWNER,
    /** Food delivery: restaurant, cloud kitchen, cafe, bakery, ... (one account per outlet). */
    FOOD_VENDOR,
    /** Instant grocery: dark store / grocery fulfilment center (one account per center). */
    FULFILMENT_CENTER,
    /** Customer care: answers live support chats handed over by the chatbot (granted by an administrator). */
    SUPPORT_AGENT,
    ADMIN
}
