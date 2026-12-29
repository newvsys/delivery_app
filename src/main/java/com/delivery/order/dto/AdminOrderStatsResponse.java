package com.delivery.order.dto;

import java.util.Map;

/** Number of orders per status (grocery and food), e.g. for the admin dashboard. */
public record AdminOrderStatsResponse(
        Map<String, Long> grocery,
        Map<String, Long> food) {
}

