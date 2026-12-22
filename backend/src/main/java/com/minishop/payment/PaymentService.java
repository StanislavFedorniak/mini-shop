package com.minishop.payment;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.minishop.order.OrderPaymentCanceller;
import com.minishop.order.OrderService;
import com.minishop.order.PayableOrder;
import com.minishop.payment.gateway.CheckoutLineItem;
import com.minishop.payment.gateway.CheckoutRequest;
import com.minishop.payment.gateway.CheckoutSession;
import com.minishop.payment.gateway.PaymentGateway;

@Service
public class PaymentService implements OrderPaymentCanceller {

	private static final Duration MIN_REMAINING_LIFETIME = Duration.ofMinutes(1);

	private final OrderService orderService;

	private final PaymentRepository repository;

	private final PaymentGateway gateway;

	public PaymentService(OrderService orderService, PaymentRepository repository, PaymentGateway gateway) {
		this.orderService = orderService;
		this.repository = repository;
		this.gateway = gateway;
	}

	@Transactional
	public PaymentStart start(long userId, Long orderId) {
		PayableOrder order = orderService.beginPaymentForUser(userId, orderId);
		Optional<Payment> open = repository.findByOrderIdAndStatus(order.id(), PaymentStatus.OPEN);
		if (open.isPresent()) {
			Payment payment = open.get();
			if (order.resumed() && payment.isUsableAt(Instant.now().plus(MIN_REMAINING_LIFETIME))) {
				return new PaymentStart(order.id(), PaymentResponse.from(payment), false);
			}
			if (payment.isUsableAt(Instant.now())) {
				gateway.expireCheckoutSession(payment.getProviderSessionId());
			}
			payment.markExpired();
			repository.flush();
		}

		long attempt = repository.countByOrderId(order.id()) + 1;
		CheckoutSession session = gateway.createCheckoutSession(new CheckoutRequest(order.id(), order.currency(),
				order.items().stream()
						.map(i -> new CheckoutLineItem(i.name(), i.unitPrice(), i.quantity()))
						.toList(),
				"checkout-order-" + order.id() + "-attempt-" + attempt));
		Payment payment = repository.saveAndFlush(new Payment(order.id(), order.total(), order.currency(), session));
		return new PaymentStart(order.id(), PaymentResponse.from(payment), true);
	}

	@Override
	@Transactional
	public void cancelOpenPayment(long orderId) {
		repository.findByOrderIdAndStatus(orderId, PaymentStatus.OPEN).ifPresent(payment -> {
			gateway.expireCheckoutSession(payment.getProviderSessionId());
			payment.markExpired();
		});
	}

}
