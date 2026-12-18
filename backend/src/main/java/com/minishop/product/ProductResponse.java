package com.minishop.product;

public record ProductResponse(Long id, String name, String description, long price, String currency, int stock) {

	static ProductResponse from(Product product, String currency) {
		return new ProductResponse(product.getId(), product.getName(), product.getDescription(),
				product.getPrice(), currency, product.getStock());
	}

}
