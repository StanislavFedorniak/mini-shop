package com.minishop.order.dto;

import java.time.Instant;
import java.util.List;

import com.minishop.order.Order;
import com.minishop.order.OrderStatus;

public record OrderResponse(Long id, OrderStatus status, List<OrderItemResponse> items, long total, String currency,
		Instant createdAt) {

	public static OrderResponse from(Order order) {
		return new OrderResponse(order.getId(), order.getStatus(),
				order.getItems().stream().map(OrderItemResponse::from).toList(), order.getTotal(),
				order.getCurrency(), order.getCreatedAt());
	}

}
