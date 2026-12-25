package com.minishop.payment.gateway;

import java.time.Instant;
import java.util.Locale;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import com.stripe.StripeClient;
import com.stripe.exception.InvalidRequestException;
import com.stripe.exception.StripeException;
import com.stripe.model.checkout.Session;
import com.stripe.net.RequestOptions;
import com.stripe.param.RefundCreateParams;
import com.stripe.param.checkout.SessionCreateParams;
import com.stripe.param.checkout.SessionCreateParams.AdaptivePricing;
import com.stripe.param.checkout.SessionCreateParams.LineItem;
import com.stripe.param.checkout.SessionCreateParams.LineItem.PriceData;
import com.stripe.param.checkout.SessionCreateParams.LineItem.PriceData.ProductData;

@Component
class StripePaymentGateway implements PaymentGateway {

	private static final Logger log = LoggerFactory.getLogger(StripePaymentGateway.class);

	private final StripeClient client;

	private final StripeProperties properties;

	StripePaymentGateway(StripeProperties properties) {
		this.client = new StripeClient(properties.secretKey());
		this.properties = properties;
	}

	@Override
	public CheckoutSession createCheckoutSession(CheckoutRequest request) {
		String orderId = String.valueOf(request.orderId());
		String currency = request.currency().toLowerCase(Locale.ROOT);
		SessionCreateParams.Builder params = SessionCreateParams.builder()
				.setMode(SessionCreateParams.Mode.PAYMENT)
				.setSuccessUrl(properties.successUrl())
				.setCancelUrl(properties.cancelUrl())
				.setAdaptivePricing(AdaptivePricing.builder().setEnabled(false).build())
				.setClientReferenceId(orderId)
				.putMetadata("orderId", orderId);
		for (CheckoutLineItem item : request.items()) {
			params.addLineItem(LineItem.builder()
					.setQuantity((long) item.quantity())
					.setPriceData(PriceData.builder()
							.setCurrency(currency)
							.setUnitAmount(item.unitAmount())
							.setProductData(ProductData.builder().setName(item.name()).build())
							.build())
					.build());
		}
		RequestOptions options = RequestOptions.builder().setIdempotencyKey(request.idempotencyKey()).build();
		try {
			Session session = client.v1().checkout().sessions().create(params.build(), options);
			return new CheckoutSession(PaymentProvider.STRIPE, session.getId(), session.getUrl(),
					Instant.ofEpochSecond(session.getExpiresAt()));
		}
		catch (StripeException ex) {
			log.warn("Stripe checkout session creation failed for order {}: status={}, code={}, requestId={}",
					orderId, ex.getStatusCode(), ex.getCode(), ex.getRequestId());
			throw new PaymentProviderException();
		}
	}

	@Override
	public void expireCheckoutSession(String sessionId) {
		try {
			client.v1().checkout().sessions().expire(sessionId);
		}
		catch (InvalidRequestException ex) {
			String status = retrieveStatus(sessionId);
			switch (status) {
				case "expired" -> {
				}
				case "complete" -> throw new CheckoutSessionCompletedException();
				default -> {
					log.warn("Stripe checkout session {} could not be expired: status={}, code={}", sessionId, status,
							ex.getCode());
					throw new PaymentProviderException();
				}
			}
		}
		catch (StripeException ex) {
			log.warn("Stripe checkout session {} expire failed: status={}, code={}, requestId={}", sessionId,
					ex.getStatusCode(), ex.getCode(), ex.getRequestId());
			throw new PaymentProviderException();
		}
	}

	@Override
	public void refundCheckoutSession(String sessionId, String idempotencyKey) {
		try {
			String paymentIntent = client.v1().checkout().sessions().retrieve(sessionId).getPaymentIntent();
			if (paymentIntent == null) {
				log.warn("Stripe checkout session {} has no payment intent to refund", sessionId);
				throw new PaymentProviderException();
			}
			RequestOptions options = RequestOptions.builder().setIdempotencyKey(idempotencyKey).build();
			client.v1().refunds().create(RefundCreateParams.builder().setPaymentIntent(paymentIntent).build(),
					options);
		}
		catch (StripeException ex) {
			log.warn("Stripe refund for checkout session {} failed: status={}, code={}, requestId={}", sessionId,
					ex.getStatusCode(), ex.getCode(), ex.getRequestId());
			throw new PaymentProviderException();
		}
	}

	private String retrieveStatus(String sessionId) {
		try {
			return client.v1().checkout().sessions().retrieve(sessionId).getStatus();
		}
		catch (StripeException ex) {
			log.warn("Stripe checkout session {} retrieve failed: status={}, code={}, requestId={}", sessionId,
					ex.getStatusCode(), ex.getCode(), ex.getRequestId());
			throw new PaymentProviderException();
		}
	}

}
