package com.minishop.order;

import com.minishop.common.error.ConflictException;

public class InvalidOrderTransitionException extends ConflictException {

	public InvalidOrderTransitionException(OrderStatus from, OrderStatus to) {
		super("Cannot change order status from " + from + " to " + to);
	}

}
