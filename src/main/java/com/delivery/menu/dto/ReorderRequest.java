package com.delivery.menu.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

/** New order of all menu categories (first id = top of the menu). */
public record ReorderRequest(
        @Schema(description = "Every category id of the outlet, in the new order")
        @NotEmpty @Size(max = 500)
        List<@NotNull UUID> ids) {
}

