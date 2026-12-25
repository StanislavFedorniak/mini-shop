package com.minishop.order.dto;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateOrderRequest(
		@NotNull @Size(min = 1, max = CreateOrderRequest.MAX_ITEMS) List<@Valid @NotNull OrderItemRequest> items) {

	static final int MAX_ITEMS = 50;

}
