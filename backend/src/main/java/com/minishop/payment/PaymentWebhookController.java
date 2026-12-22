package com.minishop.payment;

import java.nio.charset.StandardCharsets;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.minishop.payment.gateway.PaymentWebhookParser;

@RestController
public class PaymentWebhookController {

	private final PaymentWebhookParser parser;

	private final PaymentWebhookService service;

	public PaymentWebhookController(PaymentWebhookParser parser, PaymentWebhookService service) {
		this.parser = parser;
		this.service = service;
	}

	@PostMapping("/api/payments/stripe/webhook")
	public ResponseEntity<Void> stripe(@RequestBody byte[] payload,
			@RequestHeader(name = "Stripe-Signature", required = false) String signature) {
		service.handle(parser.parse(new String(payload, StandardCharsets.UTF_8), signature));
		return ResponseEntity.ok().build();
	}

}
