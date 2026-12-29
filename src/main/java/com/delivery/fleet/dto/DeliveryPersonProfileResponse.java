package com.delivery.fleet.dto;

import com.delivery.user.dto.UserResponse;

public record DeliveryPersonProfileResponse(UserResponse user, DeliveryPersonResponse deliveryPerson) {
}

