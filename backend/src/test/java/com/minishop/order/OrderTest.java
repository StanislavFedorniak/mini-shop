package com.minishop.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class OrderTest {

	@Test
	void newOrder_hasStatusNewAndZeroTotal() {
		Order order = new Order(1L, "USD");

		assertThat(order.getStatus()).isEqualTo(OrderStatus.NEW);
		assertThat(order.getTotal()).isZero();
		assertThat(order.getItems()).isEmpty();
	}

	@Test
	void addItem_totalEqualsSumOfLineTotals() {
		Order order = new Order(1L, "USD");

		order.addItem(10L, "Lamp", 1999, 3);
		order.addItem(11L, "Desk", 12999, 1);

		assertThat(order.getItems()).extracting(OrderItem::getLineTotal).containsExactly(5997L, 12999L);
		assertThat(order.getTotal()).isEqualTo(5997L + 12999L);
	}

	@Test
	void addItem_whenLineTotalOverflows_throws() {
		Order order = new Order(1L, "USD");

		assertThatThrownBy(() -> order.addItem(10L, "Gold", Long.MAX_VALUE, 2))
				.isInstanceOf(ArithmeticException.class);
	}

	@Test
	void addItem_withNonPositiveQuantity_throws() {
		Order order = new Order(1L, "USD");

		assertThatThrownBy(() -> order.addItem(10L, "Lamp", 1999, 0))
				.isInstanceOf(IllegalArgumentException.class);
	}

}
