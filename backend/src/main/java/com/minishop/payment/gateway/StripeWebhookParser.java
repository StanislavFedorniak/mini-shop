package com.minishop.payment.gateway;

import org.springframework.stereotype.Component;

import com.stripe.exception.EventDataObjectDeserializationException;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.model.Event;
import com.stripe.model.EventDataObjectDeserializer;
import com.stripe.model.StripeObject;
import com.stripe.model.checkout.Session;
import com.stripe.net.Webhook;

@Component
class StripeWebhookParser implements PaymentWebhookParser {

	private static final String SESSION_EVENT_PREFIX = "checkout.session.";

	private final StripeProperties properties;

	StripeWebhookParser(StripeProperties properties) {
		this.properties = properties;
	}

	@Override
	public PaymentEvent parse(String payload, String signature) {
		if (signature == null || signature.isBlank()) {
			throw new InvalidWebhookSignatureException();
		}
		Event event;
		try {
			event = Webhook.constructEvent(payload, signature, properties.webhookSecret());
		}
		catch (SignatureVerificationException ex) {
			throw new InvalidWebhookSignatureException();
		}

		String type = event.getType();
		if (type == null || !type.startsWith(SESSION_EVENT_PREFIX)) {
			return new PaymentEvent(PaymentProvider.STRIPE, event.getId(), type, PaymentEventKind.IGNORED, null);
		}
		Session session = session(event);
		PaymentEventKind kind = switch (type) {
			case "checkout.session.completed" ->
				"paid".equals(session.getPaymentStatus()) ? PaymentEventKind.SUCCEEDED : PaymentEventKind.IGNORED;
			case "checkout.session.async_payment_succeeded" -> PaymentEventKind.SUCCEEDED;
			case "checkout.session.async_payment_failed" -> PaymentEventKind.FAILED;
			case "checkout.session.expired" -> PaymentEventKind.EXPIRED;
			default -> PaymentEventKind.IGNORED;
		};
		return new PaymentEvent(PaymentProvider.STRIPE, event.getId(), type, kind, session.getId());
	}

	private static Session session(Event event) {
		EventDataObjectDeserializer deserializer = event.getDataObjectDeserializer();
		StripeObject object;
		try {
			object = deserializer.getObject().isPresent() ? deserializer.getObject().get()
					: deserializer.deserializeUnsafe();
		}
		catch (EventDataObjectDeserializationException ex) {
			throw new IllegalStateException("Cannot deserialize Stripe event " + event.getId(), ex);
		}
		if (!(object instanceof Session session)) {
			throw new IllegalStateException("Stripe event " + event.getId() + " does not carry a checkout session");
		}
		return session;
	}

}
