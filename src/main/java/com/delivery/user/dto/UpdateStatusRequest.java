package com.delivery.user.dto;

import com.delivery.user.model.UserStatus;
import jakarta.validation.constraints.NotNull;

public record UpdateStatusRequest(@NotNull UserStatus status) {
}

