package com.minishop.order;

import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.minishop.common.PageResponse;
import com.minishop.order.dto.AdminOrderResponse;
import com.minishop.order.dto.AdminOrderSummaryResponse;

@RestController
@RequestMapping("/api/admin/orders")
@PreAuthorize("hasRole('ADMIN')")
public class AdminOrderController {

	private final OrderService service;

	public AdminOrderController(OrderService service) {
		this.service = service;
	}

	@GetMapping
	public PageResponse<AdminOrderSummaryResponse> list(Pageable pageable) {
		return service.listAll(pageable);
	}

	@GetMapping("/{id}")
	public AdminOrderResponse get(@PathVariable Long id) {
		return service.getAny(id);
	}

}
