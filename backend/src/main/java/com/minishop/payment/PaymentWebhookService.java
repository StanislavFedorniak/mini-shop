package com.minishop.payment;

import java.time.Instant;
import java.util.function.Consumer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.minishop.order.OrderService;
import com.minishop.order.PaymentConfirmation;
import com.minishop.payment.gateway.PaymentEvent;
import com.minishop.payment.gateway.PaymentGateway;

@Service
public class PaymentWebhookService {

	private static final Logger log = LoggerFactory.getLogger(PaymentWebhookService.class);

	private final ProcessedWebhookEventRepository events;

	private final PaymentRepository payments;

	private final OrderService orderService;

	private final PaymentGateway gateway;

	public PaymentWebhookService(ProcessedWebhookEventRepository events, PaymentRepository payments,
			OrderService orderService, PaymentGateway gateway) {
		this.events = events;
		this.payments = payments;
		this.orderService = orderService;
		this.gateway = gateway;
	}

	@Transactional
	public void handle(PaymentEvent event) {
		int recorded = events.insertIfAbsent(event.provider().name(), event.eventId(), event.type(), Instant.now());
		if (recorded == 0) {
			log.info("Webhook event {} ({}) already processed, skipping", event.eventId(), event.type());
			return;
		}
		switch (event.kind()) {
			case IGNORED -> log.debug("Webhook event {} ({}) ignored", event.eventId(), event.type());
			case SUCCEEDED -> withOpenPayment(event, this::confirm);
			case FAILED -> withOpenPayment(event, payment -> fail(payment, false));
			case EXPIRED -> withOpenPayment(event, payment -> fail(payment, true));
		}
	}

	private void withOpenPayment(PaymentEvent event, Consumer<Payment> action) {
		Payment payment = payments.findByProviderAndProviderSessionId(event.provider(), event.sessionId())
				.orElse(null);
		if (payment == null) {
			log.warn("Webhook event {} ({}) refers to unknown session {}", event.eventId(), event.type(),
					event.sessionId());
			return;
		}
		if (!payment.isOpen()) {
			log.warn("Webhook event {} ({}) does not fit payment {} in status {}", event.eventId(), event.type(),
					payment.getId(), payment.getStatus());
			return;
		}
		action.accept(payment);
	}

	private void confirm(Payment payment) {
		PaymentConfirmation confirmation = orderService.confirmPayment(payment.getOrderId());
		switch (confirmation) {
			case PAID -> {
				payment.markPaid();
				log.info("Order {} paid by payment {}", payment.getOrderId(), payment.getId());
			}
			case OUT_OF_STOCK -> {
				gateway.refundCheckoutSession(payment.getProviderSessionId(), "refund-payment-" + payment.getId());
				payment.markRefunded();
				log.warn("Order {} failed: stock ran out before payment {} was confirmed, payment refunded",
						payment.getOrderId(), payment.getId());
			}
			case NOT_PENDING -> log.warn("Payment {} succeeded but order {} is not awaiting payment",
					payment.getId(), payment.getOrderId());
		}
	}

	private void fail(Payment payment, boolean expired) {
		if (expired) {
			payment.markExpired();
		}
		else {
			payment.markFailed();
		}
		if (orderService.failPayment(payment.getOrderId())) {
			log.info("Order {} failed: payment {} {}", payment.getOrderId(), payment.getId(),
					expired ? "expired" : "failed");
		}
	}

}
