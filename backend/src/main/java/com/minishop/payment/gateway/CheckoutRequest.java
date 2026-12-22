package com.minishop.payment.gateway;

import java.util.List;

public record CheckoutRequest(long orderId, String currency, List<CheckoutLineItem> items, String idempotencyKey) {

	public CheckoutRequest {
		items = List.copyOf(items);
	}

}
