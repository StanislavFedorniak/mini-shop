package com.minishop.payment.gateway;

import com.minishop.common.error.BadGatewayException;

public class PaymentProviderException extends BadGatewayException {

	public PaymentProviderException() {
		super("Payment provider request failed");
	}

}
