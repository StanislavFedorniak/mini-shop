package com.minishop.order;

public record OrderItemResponse(Long productId, String productName, long unitPrice, int quantity, long lineTotal) {

	static OrderItemResponse from(OrderItem item) {
		return new OrderItemResponse(item.getProductId(), item.getProductName(), item.getUnitPrice(),
				item.getQuantity(), item.getLineTotal());
	}

}
