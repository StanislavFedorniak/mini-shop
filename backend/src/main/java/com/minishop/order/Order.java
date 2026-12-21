package com.minishop.order;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "orders")
public class Order {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "user_id", nullable = false)
	private Long userId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private OrderStatus status;

	@Column(nullable = false)
	private long total;

	@Column(nullable = false)
	private String currency;

	@OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
	@OrderBy("id")
	private List<OrderItem> items = new ArrayList<>();

	@Version
	@Column(nullable = false)
	private long version;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Order() {
	}

	public Order(Long userId, String currency) {
		this.userId = userId;
		this.currency = currency;
		this.status = OrderStatus.NEW;
		this.createdAt = Instant.now();
		this.updatedAt = this.createdAt;
	}

	public void addItem(Long productId, String productName, long unitPrice, int quantity) {
		OrderItem item = new OrderItem(this, productId, productName, unitPrice, quantity);
		items.add(item);
		total = Math.addExact(total, item.getLineTotal());
	}

	public void startPayment() {
		transitionTo(OrderStatus.PENDING_PAYMENT);
	}

	public void markPaid() {
		transitionTo(OrderStatus.PAID);
	}

	public void markFailed() {
		transitionTo(OrderStatus.FAILED);
	}

	public void cancel() {
		transitionTo(OrderStatus.CANCELLED);
	}

	private void transitionTo(OrderStatus target) {
		if (!status.canTransitionTo(target)) {
			throw new InvalidOrderTransitionException(status, target);
		}
		status = target;
		updatedAt = Instant.now();
	}

	public Long getId() {
		return id;
	}

	public Long getUserId() {
		return userId;
	}

	public OrderStatus getStatus() {
		return status;
	}

	public long getTotal() {
		return total;
	}

	public String getCurrency() {
		return currency;
	}

	public List<OrderItem> getItems() {
		return Collections.unmodifiableList(items);
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

}
