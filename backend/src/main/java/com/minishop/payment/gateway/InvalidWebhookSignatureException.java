package com.minishop.payment.gateway;

import com.minishop.common.error.BadRequestException;

public class InvalidWebhookSignatureException extends BadRequestException {

	public InvalidWebhookSignatureException() {
		super("Invalid webhook signature");
	}

}
