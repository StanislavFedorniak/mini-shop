package com.minishop.payment.gateway;

import com.minishop.common.error.ConflictException;

public class CheckoutSessionCompletedException extends ConflictException {

	public CheckoutSessionCompletedException() {
		super("Payment for this order has already been completed at the provider");
	}

}
