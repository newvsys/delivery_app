package com.delivery.order.model;

/**
 * Business vertical of an order. Food and grocery orders are separate orders end to end (own cart, checkout,
 * merchant flow and delivery): a rider never carries orders of both types at the same time.
 */
public enum OrderType {
    GROCERY,
    FOOD
}


