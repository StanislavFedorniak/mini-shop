package com.minishop.payment;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Payments")
@RestController
public class PaymentController {

	private final PaymentService service;

	public PaymentController(PaymentService service) {
		this.service = service;
	}

	@Operation(summary = "Start paying for own order",
			description = "Open paymentUrl in a browser to pay on the page hosted by Stripe.")
	@ApiResponse(responseCode = "200", description = "A payment is already open, its link is returned")
	@ApiResponse(responseCode = "201", description = "Payment created")
	@ApiResponse(responseCode = "404", description = "Order not found or belongs to another user")
	@ApiResponse(responseCode = "409", description = "Order cannot be paid or its products are out of stock")
	@ApiResponse(responseCode = "502", description = "Payment provider is unavailable")
	@PostMapping("/api/orders/{orderId}/payments")
	public ResponseEntity<PaymentResponse> start(@AuthenticationPrincipal Jwt jwt, @PathVariable Long orderId) {
		PaymentStart start = service.start(Long.parseLong(jwt.getSubject()), orderId);
		if (!start.created()) {
			return ResponseEntity.ok(start.payment());
		}
		URI location = ServletUriComponentsBuilder.fromCurrentContextPath().path("/api/orders/{id}")
				.buildAndExpand(start.orderId()).toUri();
		return ResponseEntity.created(location).body(start.payment());
	}

}
