package com.minishop.order;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.minishop.common.error.ConflictException;
import com.minishop.common.error.FieldViolation;
import com.minishop.common.error.ValidationException;
import com.minishop.product.ProductService;
import com.minishop.product.ProductSnapshot;
import com.minishop.product.ShopProperties;

@Service
public class OrderService {

	private final OrderRepository repository;

	private final ProductService productService;

	private final ShopProperties shop;

	public OrderService(OrderRepository repository, ProductService productService, ShopProperties shop) {
		this.repository = repository;
		this.productService = productService;
		this.shop = shop;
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

}
