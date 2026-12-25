package com.minishop.order.dto;

import java.time.Instant;

import com.minishop.order.OrderStatus;
import com.minishop.order.OrderSummary;

public record AdminOrderSummaryResponse(Long id, Long userId, OrderStatus status, long total, String currency,
		int itemCount, Instant createdAt) {

	public static AdminOrderSummaryResponse from(OrderSummary summary) {
		return new AdminOrderSummaryResponse(summary.id(), summary.userId(), summary.status(), summary.total(),
				summary.currency(), summary.itemCount(), summary.createdAt());
	}

}
