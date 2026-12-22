package com.minishop.payment;

import java.net.URI;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

@RestController
public class PaymentController {

	private final PaymentService service;

	public PaymentController(PaymentService service) {
		this.service = service;
	}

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
