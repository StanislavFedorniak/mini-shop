package com.minishop.payment.gateway;

import java.time.Instant;

public record CheckoutSession(PaymentProvider provider, String id, String url, Instant expiresAt) {
}
