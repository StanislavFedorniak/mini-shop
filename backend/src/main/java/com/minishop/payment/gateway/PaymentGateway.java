package com.minishop.payment.gateway;

public interface PaymentGateway {

	CheckoutSession createCheckoutSession(CheckoutRequest request);

	void expireCheckoutSession(String sessionId);

	void refundCheckoutSession(String sessionId, String idempotencyKey);

}
