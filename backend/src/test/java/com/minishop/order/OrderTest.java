package com.minishop.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

class OrderTest {

	@ParameterizedTest(name = "{0} -> {1}: allowed={2}")
	@CsvSource({
			"NEW,             PENDING_PAYMENT, true",
			"NEW,             PAID,            false",
			"NEW,             FAILED,          false",
			"NEW,             CANCELLED,       true",
			"PENDING_PAYMENT, PENDING_PAYMENT, false",
			"PENDING_PAYMENT, PAID,            true",
			"PENDING_PAYMENT, FAILED,          true",
			"PENDING_PAYMENT, CANCELLED,       true",
			"FAILED,          PENDING_PAYMENT, true",
			"FAILED,          PAID,            false",
			"FAILED,          FAILED,          false",
			"FAILED,          CANCELLED,       true",
			"PAID,            PENDING_PAYMENT, false",
			"PAID,            PAID,            false",
			"PAID,            FAILED,          false",
			"PAID,            CANCELLED,       false",
			"CANCELLED,       PENDING_PAYMENT, false",
			"CANCELLED,       PAID,            false",
			"CANCELLED,       FAILED,          false",
			"CANCELLED,       CANCELLED,       false",
	})
	void transition_followsMatrix(OrderStatus from, OrderStatus to, boolean allowed) {
		Order order = orderIn(from);

		if (allowed) {
			apply(order, to);
			assertThat(order.getStatus()).isEqualTo(to);
		}
		else {
			assertThatThrownBy(() -> apply(order, to)).isInstanceOf(InvalidOrderTransitionException.class);
			assertThat(order.getStatus()).isEqualTo(from);
		}
	}

	@ParameterizedTest
	@EnumSource(OrderStatus.class)
	void noStatus_canReturnToNew(OrderStatus from) {
		assertThat(from.canTransitionTo(OrderStatus.NEW)).isFalse();
	}

	@Test
	void cancel_whenPaid_throws() {
		Order order = orderIn(OrderStatus.PAID);

		assertThatThrownBy(order::cancel).isInstanceOf(InvalidOrderTransitionException.class)
				.hasMessageContaining("PAID").hasMessageContaining("CANCELLED");
	}

	@Test
	void startPayment_whenFailed_allowsRetry() {
		Order order = orderIn(OrderStatus.FAILED);

		order.startPayment();

		assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING_PAYMENT);
	}

	private static Order orderIn(OrderStatus status) {
		Order order = new Order(1L, "USD");
		switch (status) {
			case NEW -> {
			}
			case PENDING_PAYMENT -> order.startPayment();
			case PAID -> {
				order.startPayment();
				order.markPaid();
			}
			case FAILED -> {
				order.startPayment();
				order.markFailed();
			}
			case CANCELLED -> order.cancel();
		}
		return order;
	}

	private static void apply(Order order, OrderStatus target) {
		switch (target) {
			case PENDING_PAYMENT -> order.startPayment();
			case PAID -> order.markPaid();
			case FAILED -> order.markFailed();
			case CANCELLED -> order.cancel();
			case NEW -> throw new IllegalArgumentException("No transition to NEW");
		}
	}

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
