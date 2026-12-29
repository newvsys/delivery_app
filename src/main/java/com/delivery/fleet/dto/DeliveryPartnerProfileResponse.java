package com.delivery.fleet.dto;

import com.delivery.user.dto.UserResponse;

public record DeliveryPartnerProfileResponse(UserResponse user, DeliveryPartnerResponse partner) {
}

