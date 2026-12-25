package com.minishop.order.dto;

import java.time.Instant;

import com.minishop.order.OrderStatus;
import com.minishop.order.OrderSummary;

public record OrderSummaryResponse(Long id, OrderStatus status, long total, String currency, int itemCount,
		Instant createdAt) {

	public static OrderSummaryResponse from(OrderSummary summary) {
		return new OrderSummaryResponse(summary.id(), summary.status(), summary.total(), summary.currency(),
				summary.itemCount(), summary.createdAt());
	}

}
