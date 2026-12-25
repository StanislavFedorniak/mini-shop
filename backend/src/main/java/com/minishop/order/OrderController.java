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

import com.minishop.common.PageParameters;
import com.minishop.common.PageResponse;
import com.minishop.order.dto.CreateOrderRequest;
import com.minishop.order.dto.OrderResponse;
import com.minishop.order.dto.OrderSummaryResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@Tag(name = "Orders")
@RestController
@RequestMapping("/api/orders")
public class OrderController {

	private final OrderService service;

	public OrderController(OrderService service) {
		this.service = service;
	}

	@Operation(summary = "Place an order",
			description = "Prices and the total are calculated by the server. Stock is checked but not reserved.")
	@ApiResponse(responseCode = "201", description = "Order created")
	@ApiResponse(responseCode = "400", description = "Validation failed, duplicate or unknown product")
	@ApiResponse(responseCode = "409", description = "Insufficient stock")
	@PostMapping
	public ResponseEntity<OrderResponse> create(@AuthenticationPrincipal Jwt jwt,
			@Valid @RequestBody CreateOrderRequest request) {
		OrderResponse order = service.create(Long.parseLong(jwt.getSubject()), request);
		URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
				.buildAndExpand(order.id()).toUri();
		return ResponseEntity.created(location).body(order);
	}

	@Operation(summary = "List own orders, newest first")
	@PageParameters
	@GetMapping
	public PageResponse<OrderSummaryResponse> list(@AuthenticationPrincipal Jwt jwt,
			@Parameter(hidden = true) Pageable pageable) {
		return service.listForUser(Long.parseLong(jwt.getSubject()), pageable);
	}

	@Operation(summary = "Get own order")
	@ApiResponse(responseCode = "200", description = "Order with its items")
	@ApiResponse(responseCode = "404", description = "Order not found or belongs to another user")
	@GetMapping("/{id}")
	public OrderResponse get(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		return service.getForUser(Long.parseLong(jwt.getSubject()), id);
	}

	@Operation(summary = "Cancel an unpaid order")
	@ApiResponse(responseCode = "200", description = "Order cancelled")
	@ApiResponse(responseCode = "404", description = "Order not found or belongs to another user")
	@ApiResponse(responseCode = "409", description = "Order is already paid or cancelled")
	@ApiResponse(responseCode = "502", description = "Payment provider is unavailable")
	@PostMapping("/{id}/cancel")
	public OrderResponse cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
		return service.cancelForUser(Long.parseLong(jwt.getSubject()), id);
	}

}
