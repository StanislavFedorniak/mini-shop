package com.minishop.order.dto;

import java.time.Instant;
import java.util.List;

import com.minishop.order.Order;
import com.minishop.order.OrderStatus;

public record AdminOrderResponse(Long id, Long userId, OrderStatus status, List<OrderItemResponse> items, long total,
		String currency, Instant createdAt) {

	public static AdminOrderResponse from(Order order) {
		return new AdminOrderResponse(order.getId(), order.getUserId(), order.getStatus(),
				order.getItems().stream().map(OrderItemResponse::from).toList(), order.getTotal(),
				order.getCurrency(), order.getCreatedAt());
	}

}
