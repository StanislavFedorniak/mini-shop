package com.minishop.payment;

import java.nio.charset.StandardCharsets;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

import com.minishop.payment.gateway.PaymentWebhookParser;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Payments")
@RestController
public class PaymentWebhookController {

	private final PaymentWebhookParser parser;

	private final PaymentWebhookService service;

	public PaymentWebhookController(PaymentWebhookParser parser, PaymentWebhookService service) {
		this.parser = parser;
		this.service = service;
	}

	@Operation(summary = "Receive a Stripe event", description = "Called by Stripe. Each event is processed once.",
			requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(required = true,
					content = @Content(mediaType = "application/json", schema = @Schema(type = "object"))))
	@SecurityRequirements
	@ApiResponse(responseCode = "200", description = "Event accepted")
	@ApiResponse(responseCode = "400", description = "Invalid signature")
	@ApiResponse(responseCode = "502", description = "Refund failed, Stripe will retry the event")
	@PostMapping("/api/payments/stripe/webhook")
	public ResponseEntity<Void> stripe(@RequestBody byte[] payload,
			@Parameter(description = "Signature of the raw request body", required = true)
			@RequestHeader(name = "Stripe-Signature", required = false) String signature) {
		service.handle(parser.parse(new String(payload, StandardCharsets.UTF_8), signature));
		return ResponseEntity.ok().build();
	}

}
