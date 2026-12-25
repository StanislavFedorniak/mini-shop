package com.minishop.payment.gateway;

public record PaymentEvent(PaymentProvider provider, String eventId, String type, PaymentEventKind kind,
		String sessionId) {
}
