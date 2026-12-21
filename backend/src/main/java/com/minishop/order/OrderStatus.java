package com.minishop.order;

public enum OrderStatus {

	NEW, PENDING_PAYMENT, PAID, FAILED, CANCELLED;

	public boolean canTransitionTo(OrderStatus target) {
		return switch (this) {
			case NEW -> target == PENDING_PAYMENT || target == CANCELLED;
			case PENDING_PAYMENT -> target == PAID || target == FAILED || target == CANCELLED;
			case FAILED -> target == PENDING_PAYMENT || target == CANCELLED;
			case PAID, CANCELLED -> false;
		};
	}

}
