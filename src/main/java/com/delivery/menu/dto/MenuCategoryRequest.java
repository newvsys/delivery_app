package com.delivery.menu.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Create / replace a menu category. */
public record MenuCategoryRequest(
        @Schema(example = "Biryani")
        @NotBlank @Size(max = 100)
        String name,

        @Schema(example = "Slow cooked dum biryanis")
        @Size(max = 300)
        String description,

        @Schema(description = "Position in the menu (lower first); defaults to the end of the menu", example = "1")
        @Min(0) @Max(10_000)
        Integer displayOrder,

        @Schema(description = "false hides the category and its items from customers; defaults to true", example = "true")
        Boolean active) {
}

