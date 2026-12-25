package com.minishop.order;

import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.minishop.common.PageParameters;
import com.minishop.common.PageResponse;
import com.minishop.order.dto.AdminOrderResponse;
import com.minishop.order.dto.AdminOrderSummaryResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Orders (admin)")
@RestController
@RequestMapping("/api/admin/orders")
@PreAuthorize("hasRole('ADMIN')")
public class AdminOrderController {

	private final OrderService service;

	public AdminOrderController(OrderService service) {
		this.service = service;
	}

	@Operation(summary = "List orders of all users, newest first")
	@PageParameters
	@ApiResponse(responseCode = "200", description = "Page of orders")
	@ApiResponse(responseCode = "403", description = "Not an admin")
	@GetMapping
	public PageResponse<AdminOrderSummaryResponse> list(@Parameter(hidden = true) Pageable pageable) {
		return service.listAll(pageable);
	}

	@Operation(summary = "Get any order")
	@ApiResponse(responseCode = "200", description = "Order with its items and owner")
	@ApiResponse(responseCode = "403", description = "Not an admin")
	@ApiResponse(responseCode = "404", description = "Order not found")
	@GetMapping("/{id}")
	public AdminOrderResponse get(@PathVariable Long id) {
		return service.getAny(id);
	}

}
