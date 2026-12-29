package com.delivery.merchant.dto;

import com.delivery.user.dto.UserResponse;

public record FoodVendorProfileResponse(UserResponse user, FoodVendorResponse vendor) {
}

