package com.minishop.order;

import java.util.List;

public record PayableOrder(long id, String currency, long total, List<Item> items, boolean resumed) {

	public PayableOrder {
		items = List.copyOf(items);
	}

	public record Item(String name, long unitPrice, int quantity) {
	}

	static PayableOrder from(Order order, boolean resumed) {
		return new PayableOrder(order.getId(), order.getCurrency(), order.getTotal(),
				order.getItems().stream()
						.map(i -> new Item(i.getProductName(), i.getUnitPrice(), i.getQuantity()))
						.toList(),
				resumed);
	}

}
