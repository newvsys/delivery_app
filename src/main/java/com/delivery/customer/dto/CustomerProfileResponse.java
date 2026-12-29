package com.delivery.customer.dto;

import com.delivery.user.dto.UserResponse;

public record CustomerProfileResponse(UserResponse user, CustomerResponse customer) {
}

