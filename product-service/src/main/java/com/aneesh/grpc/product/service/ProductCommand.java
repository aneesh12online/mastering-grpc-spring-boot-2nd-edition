package com.aneesh.grpc.product.service;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/** Input for create and update. Bean Validation runs before the service body. */
public record ProductCommand(
        @NotBlank @Size(max = 100) String name,
        @Size(max = 1000) String description,
        @PositiveOrZero long priceCents,
        @NotBlank @Size(max = 50) String category) {
}
