package com.minishop.order;

import java.time.Instant;
import java.util.List;

public record AdminOrderResponse(Long id, Long userId, OrderStatus status, List<OrderItemResponse> items, long total,
		String currency, Instant createdAt) {

	static AdminOrderResponse from(Order order) {
		return new AdminOrderResponse(order.getId(), order.getUserId(), order.getStatus(),
				order.getItems().stream().map(OrderItemResponse::from).toList(), order.getTotal(),
				order.getCurrency(), order.getCreatedAt());
	}

}
