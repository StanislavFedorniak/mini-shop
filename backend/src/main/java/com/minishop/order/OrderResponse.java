package com.minishop.order;

import java.time.Instant;
import java.util.List;

public record OrderResponse(Long id, OrderStatus status, List<OrderItemResponse> items, long total, String currency,
		Instant createdAt) {

	static OrderResponse from(Order order) {
		return new OrderResponse(order.getId(), order.getStatus(),
				order.getItems().stream().map(OrderItemResponse::from).toList(), order.getTotal(),
				order.getCurrency(), order.getCreatedAt());
	}

}
