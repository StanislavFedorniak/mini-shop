package com.minishop.payment.gateway;

public interface PaymentWebhookParser {

	PaymentEvent parse(String payload, String signature);

}
