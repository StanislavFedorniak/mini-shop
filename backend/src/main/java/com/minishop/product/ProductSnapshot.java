package com.minishop.product;

public record ProductSnapshot(Long id, String name, long price, int stock) {

	static ProductSnapshot from(Product product) {
		return new ProductSnapshot(product.getId(), product.getName(), product.getPrice(), product.getStock());
	}

}
