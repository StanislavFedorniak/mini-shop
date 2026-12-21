package com.minishop.order;

import java.time.Instant;

public record OrderSummaryResponse(Long id, OrderStatus status, long total, String currency, int itemCount,
		Instant createdAt) {

	static OrderSummaryResponse from(OrderSummary summary) {
		return new OrderSummaryResponse(summary.id(), summary.status(), summary.total(), summary.currency(),
				summary.itemCount(), summary.createdAt());
	}

}
