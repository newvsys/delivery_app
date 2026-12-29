package com.delivery.merchant.dto;

import com.delivery.user.dto.UserResponse;

public record FulfilmentCenterProfileResponse(UserResponse user, FulfilmentCenterResponse center) {
}

