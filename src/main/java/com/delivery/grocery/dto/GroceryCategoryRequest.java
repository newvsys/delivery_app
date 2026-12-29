package com.delivery.grocery.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/** Create / update a grocery category or subcategory. */
public record GroceryCategoryRequest(
        @Schema(description = "Parent (top-level) category for a subcategory; omit for a top-level category")
        UUID parentId,

        @Schema(example = "Dairy, Bread & Eggs")
        @NotBlank @Size(max = 100)
        String name,

        @Size(max = 300)
        String description,

        @Schema(description = "Position among its siblings (lower first); defaults to the end", example = "1")
        @Min(0) @Max(10_000)
        Integer displayOrder,

        @Schema(description = "false hides the category (and its subcategories / products); defaults to true")
        Boolean active,

        @Schema(description = "Optional fileId of an uploaded GROCERY_IMAGE; on update, a different fileId replaces "
                + "the image and null keeps the current one")
        UUID imageFileId) {
}

