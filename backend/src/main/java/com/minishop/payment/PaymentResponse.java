package com.minishop.payment;

import java.time.Instant;

public record PaymentResponse(Long paymentId, String paymentUrl, Instant expiresAt) {

	static PaymentResponse from(Payment payment) {
		return new PaymentResponse(payment.getId(), payment.getCheckoutUrl(), payment.getExpiresAt());
	}

}
