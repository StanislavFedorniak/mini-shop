package com.minishop.order;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.minishop.common.PageResponse;
import com.minishop.common.error.ConflictException;
import com.minishop.common.error.FieldViolation;
import com.minishop.common.error.NotFoundException;
import com.minishop.common.error.ValidationException;
import com.minishop.order.dto.AdminOrderResponse;
import com.minishop.order.dto.AdminOrderSummaryResponse;
import com.minishop.order.dto.CreateOrderRequest;
import com.minishop.order.dto.OrderItemRequest;
import com.minishop.order.dto.OrderResponse;
import com.minishop.order.dto.OrderSummaryResponse;
import com.minishop.product.ProductService;
import com.minishop.product.ProductSnapshot;
import com.minishop.product.ShopProperties;

@Service
public class OrderService {

	private final OrderRepository repository;

	private final ProductService productService;

	private final ShopProperties shop;

	private final ObjectProvider<OrderPaymentCanceller> paymentCanceller;

	public OrderService(OrderRepository repository, ProductService productService, ShopProperties shop,
			ObjectProvider<OrderPaymentCanceller> paymentCanceller) {
		this.repository = repository;
		this.productService = productService;
		this.shop = shop;
		this.paymentCanceller = paymentCanceller;
	}

	@Transactional
	public OrderResponse create(long userId, CreateOrderRequest request) {
		List<OrderItemRequest> items = request.items();
		Set<Long> ids = new HashSet<>();
		for (OrderItemRequest item : items) {
			if (!ids.add(item.productId())) {
				throw new ValidationException("items", "Duplicate productId: " + item.productId());
			}
		}

		Map<Long, ProductSnapshot> products = productService.findActiveByIds(ids);
		List<FieldViolation> missing = new ArrayList<>();
		for (int i = 0; i < items.size(); i++) {
			if (!products.containsKey(items.get(i).productId())) {
				missing.add(new FieldViolation("items[" + i + "].productId", "Product not found"));
			}
		}
		if (!missing.isEmpty()) {
			throw new ValidationException(missing);
		}

		Order order = new Order(userId, shop.currency());
		for (OrderItemRequest item : items) {
			ProductSnapshot product = products.get(item.productId());
			if (item.quantity() > product.stock()) {
				throw new ConflictException("Insufficient stock for product " + product.id());
			}
			order.addItem(product.id(), product.name(), product.price(), item.quantity());
		}
		return OrderResponse.from(repository.save(order));
	}

	@Transactional(readOnly = true)
	public PageResponse<OrderSummaryResponse> listForUser(long userId, Pageable pageable) {
		return PageResponse.from(repository.findSummariesByUserId(userId, unsorted(pageable)),
				OrderSummaryResponse::from);
	}

	@Transactional(readOnly = true)
	public OrderResponse getForUser(long userId, Long id) {
		return repository.findByIdAndUserId(id, userId).map(OrderResponse::from).orElseThrow(OrderService::notFound);
	}

	@Transactional
	public OrderResponse cancelForUser(long userId, Long id) {
		Order order = repository.findByIdAndUserId(id, userId).orElseThrow(OrderService::notFound);
		boolean awaitingPayment = order.getStatus() == OrderStatus.PENDING_PAYMENT;
		order.cancel();
		if (awaitingPayment) {
			paymentCanceller.getObject().cancelOpenPayment(order.getId());
		}
		return OrderResponse.from(order);
	}

	@Transactional
	public PayableOrder beginPaymentForUser(long userId, Long id) {
		Order order = repository.findByIdAndUserId(id, userId).orElseThrow(OrderService::notFound);
		boolean resumed = order.getStatus() == OrderStatus.PENDING_PAYMENT;
		if (!resumed) {
			order.startPayment();
		}
		Map<Long, ProductSnapshot> products = productService.findActiveByIds(
				order.getItems().stream().map(OrderItem::getProductId).toList());
		for (OrderItem item : order.getItems()) {
			ProductSnapshot product = products.get(item.getProductId());
			if (product == null) {
				throw new ConflictException("Product " + item.getProductId() + " is no longer available");
			}
			if (item.getQuantity() > product.stock()) {
				throw new ConflictException("Insufficient stock for product " + product.id());
			}
		}
		repository.flush();
		return PayableOrder.from(order, resumed);
	}

	@Transactional
	public PaymentConfirmation confirmPayment(long orderId) {
		Order order = repository.findWithItemsById(orderId).orElseThrow(OrderService::notFound);
		if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
			return PaymentConfirmation.NOT_PENDING;
		}
		Map<Long, Integer> quantities = order.getItems().stream()
				.collect(Collectors.toMap(OrderItem::getProductId, OrderItem::getQuantity));
		if (!productService.decreaseStock(quantities)) {
			order.markFailed();
			return PaymentConfirmation.OUT_OF_STOCK;
		}
		order.markPaid();
		return PaymentConfirmation.PAID;
	}

	@Transactional
	public boolean failPayment(long orderId) {
		Order order = repository.findById(orderId).orElseThrow(OrderService::notFound);
		if (order.getStatus() != OrderStatus.PENDING_PAYMENT) {
			return false;
		}
		order.markFailed();
		return true;
	}

	@Transactional(readOnly = true)
	public PageResponse<AdminOrderSummaryResponse> listAll(Pageable pageable) {
		return PageResponse.from(repository.findAllSummaries(unsorted(pageable)), AdminOrderSummaryResponse::from);
	}

	@Transactional(readOnly = true)
	public AdminOrderResponse getAny(Long id) {
		return repository.findWithItemsById(id).map(AdminOrderResponse::from).orElseThrow(OrderService::notFound);
	}

	private static Pageable unsorted(Pageable pageable) {
		return PageRequest.of(pageable.getPageNumber(), pageable.getPageSize());
	}

	private static NotFoundException notFound() {
		return new NotFoundException("Order not found");
	}

}
