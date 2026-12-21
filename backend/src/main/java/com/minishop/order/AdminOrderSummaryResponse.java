package com.minishop.order;

import java.time.Instant;

public record AdminOrderSummaryResponse(Long id, Long userId, OrderStatus status, long total, String currency,
		int itemCount, Instant createdAt) {

	static AdminOrderSummaryResponse from(OrderSummary summary) {
		return new AdminOrderSummaryResponse(summary.id(), summary.userId(), summary.status(), summary.total(),
				summary.currency(), summary.itemCount(), summary.createdAt());
	}

}
