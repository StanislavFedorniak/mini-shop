package com.minishop.payment;

import java.time.Instant;

import com.minishop.payment.gateway.PaymentProvider;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "processed_webhook_events")
public class ProcessedWebhookEvent {

	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	private PaymentProvider provider;

	@Column(name = "event_id", nullable = false)
	private String eventId;

	@Column(name = "event_type", nullable = false)
	private String eventType;

	@Column(name = "received_at", nullable = false)
	private Instant receivedAt;

	protected ProcessedWebhookEvent() {
	}

	public Long getId() {
		return id;
	}

	public PaymentProvider getProvider() {
		return provider;
	}

	public String getEventId() {
		return eventId;
	}

	public String getEventType() {
		return eventType;
	}

	public Instant getReceivedAt() {
		return receivedAt;
	}

}
