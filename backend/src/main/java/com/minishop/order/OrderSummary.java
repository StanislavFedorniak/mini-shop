package com.minishop.order;

import java.time.Instant;

public record OrderSummary(Long id, Long userId, OrderStatus status, long total, String currency, int itemCount,
		Instant createdAt) {
}
