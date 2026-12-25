package com.minishop.order;

import java.net.URI;

import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.minishop.common.PageResponse;
import com.minishop.order.dto.CreateOrderRequest;
import com.minishop.order.dto.OrderResponse;
import com.minishop.order.dto.OrderSummaryResponse;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

	private final OrderService service;

	public OrderController(OrderService service) {
		this.service = service;
	}

	@PostMapping
	public ResponseEntity<OrderResponse> create(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody CreateOrderRequest request) {
		OrderResponse order = service.create(Long.parseLong(jwt.getSubject()), request);
		URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
				.buildAndExpand(order.id()).toUri();
		return ResponseEntity.created(location).body(order);
	}

	@GetMapping
	public PageResponse<OrderSummaryResponse> list(@AuthenticationPrincipal Jwt jwt, Pageable pageable) {
		return service.listForUser(Long.parseLong(jwt.getSubject()), pageable);
	}

	@GetMapping("/{id}")
	public OrderResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		return service.getForUser(Long.parseLong(jwt.getSubject()), id);
	}

	@PostMapping("/{id}/cancel")
	public OrderResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		return service.cancelForUser(Long.parseLong(jwt.getSubject()), id);
	}

}
