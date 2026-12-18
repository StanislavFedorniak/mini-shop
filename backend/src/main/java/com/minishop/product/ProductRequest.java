package com.minishop.product;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

public record ProductRequest(
		@NotBlank @Size(max = 255) String name,
		@Size(max = 2000) String description,
		@NotNull @Positive Long price,
		@NotNull @PositiveOrZero Integer stock) {
}
