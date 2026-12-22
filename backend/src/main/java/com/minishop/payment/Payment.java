package com.minishop.payment;

import java.time.Instant;

import com.minishop.payment.gateway.CheckoutSession;
import com.minishop.payment.gateway.PaymentProvider;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "payments")
public class Payment {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Column(name = "order_id", nullable = false)
	private Long orderId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private PaymentProvider provider;

	@Column(name = "provider_session_id", nullable = false)
	private String providerSessionId;

	@Column(name = "checkout_url", nullable = false)
	private String checkoutUrl;

	@Column(nullable = false)
	private long amount;

	@Column(nullable = false)
	private String currency;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private PaymentStatus status;

	@Column(name = "expires_at", nullable = false)
	private Instant expiresAt;

	@Version
	@Column(nullable = false)
	private long version;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Payment() {
	}

	Payment(long orderId, long amount, String currency, CheckoutSession session) {
		this.orderId = orderId;
		this.amount = amount;
		this.currency = currency;
		this.provider = session.provider();
		this.providerSessionId = session.id();
		this.checkoutUrl = session.url();
		this.expiresAt = session.expiresAt();
		this.status = PaymentStatus.OPEN;
		this.createdAt = Instant.now();
		this.updatedAt = this.createdAt;
	}

	boolean isUsableAt(Instant moment) {
		return status == PaymentStatus.OPEN && expiresAt.isAfter(moment);
	}

	boolean isOpen() {
		return status == PaymentStatus.OPEN;
	}

	void markExpired() {
		closeAs(PaymentStatus.EXPIRED);
	}

	void markPaid() {
		closeAs(PaymentStatus.PAID);
	}

	void markFailed() {
		closeAs(PaymentStatus.FAILED);
	}

	void markRefunded() {
		closeAs(PaymentStatus.REFUNDED);
	}

	private void closeAs(PaymentStatus target) {
		if (status != PaymentStatus.OPEN) {
			throw new IllegalStateException("Only an open payment can become " + target + ", was " + status);
		}
		status = target;
		updatedAt = Instant.now();
	}

	public Long getId() {
		return id;
	}

	public Long getOrderId() {
		return orderId;
	}

	public String getProviderSessionId() {
		return providerSessionId;
	}

	public String getCheckoutUrl() {
		return checkoutUrl;
	}

	public long getAmount() {
		return amount;
	}

	public PaymentStatus getStatus() {
		return status;
	}

	public Instant getExpiresAt() {
		return expiresAt;
	}

}
