package com.minishop.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class ProductTest {

	@Test
	void decreaseStock_reducesStock() {
		Product product = new Product("Lamp", "", 1999, 5);

		product.decreaseStock(5);

		assertThat(product.getStock()).isZero();
	}

	@Test
	void decreaseStock_whenQuantityExceedsStock_throwsAndKeepsStock() {
		Product product = new Product("Lamp", "", 1999, 2);

		assertThatThrownBy(() -> product.decreaseStock(3)).isInstanceOf(IllegalStateException.class);
		assertThat(product.getStock()).isEqualTo(2);
	}

	@Test
	void decreaseStock_withNonPositiveQuantity_throws() {
		Product product = new Product("Lamp", "", 1999, 2);

		assertThatThrownBy(() -> product.decreaseStock(0)).isInstanceOf(IllegalArgumentException.class);
	}

}
