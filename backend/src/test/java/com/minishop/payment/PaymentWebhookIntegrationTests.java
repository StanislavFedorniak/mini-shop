package com.minishop.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HexFormat;
import java.util.UUID;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.minishop.TestcontainersConfiguration;
import com.minishop.payment.gateway.CheckoutSession;
import com.minishop.payment.gateway.PaymentGateway;
import com.minishop.payment.gateway.PaymentProvider;
import com.minishop.payment.gateway.PaymentProviderException;
import com.minishop.product.Product;
import com.minishop.product.ProductRepository;
import com.stripe.Stripe;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class PaymentWebhookIntegrationTests {

	private static final String WEBHOOK_URL = "/api/payments/stripe/webhook";

	private static final String WEBHOOK_SECRET = "whsec_test_secret";

	private static final String PASSWORD = "customer-password";

	@Autowired
	MockMvc mvc;

	@Autowired
	ProductRepository products;

	@Autowired
	JdbcTemplate jdbc;

	@MockitoBean
	PaymentGateway gateway;

	@BeforeEach
	void stubGateway() {
		when(gateway.createCheckoutSession(any())).thenAnswer(invocation -> {
			String id = "cs_test_" + UUID.randomUUID();
			return new CheckoutSession(PaymentProvider.STRIPE, id, "https://checkout.stripe.test/" + id,
					Instant.now().plus(24, ChronoUnit.HOURS).truncatedTo(ChronoUnit.SECONDS));
		});
	}

	@Test
	void webhook_withInvalidSignature_returns400AndChangesNothing() throws Exception {
		PendingOrder order = pendingOrder(10, 3);
		String payload = event("checkout.session.completed", order.sessionId(), "paid");

		mvc.perform(post(WEBHOOK_URL).contentType(MediaType.APPLICATION_JSON).content(payload)
				.header("Stripe-Signature", signature(payload, "whsec_wrong_secret")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.detail").value("Invalid webhook signature"));

		assertThat(orderStatus(order.id())).isEqualTo("PENDING_PAYMENT");
		assertThat(paymentStatus(order.id())).isEqualTo("OPEN");
		assertThat(stock(order.productId())).isEqualTo(10);
		assertThat(processedEvents(eventId(payload))).isZero();
	}

	@Test
	void webhook_withTamperedPayload_returns400() throws Exception {
		PendingOrder order = pendingOrder(10, 1);
		String signed = event("checkout.session.completed", order.sessionId(), "unpaid");
		String tampered = signed.replace("\"unpaid\"", "\"paid\"");

		mvc.perform(post(WEBHOOK_URL).contentType(MediaType.APPLICATION_JSON).content(tampered)
				.header("Stripe-Signature", signature(signed, WEBHOOK_SECRET)))
				.andExpect(status().isBadRequest());

		assertThat(orderStatus(order.id())).isEqualTo("PENDING_PAYMENT");
	}

	@Test
	void webhook_withoutSignature_returns400() throws Exception {
		mvc.perform(post(WEBHOOK_URL).contentType(MediaType.APPLICATION_JSON)
				.content(event("checkout.session.completed", "cs_test_missing", "paid")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400));
	}

	@Test
	void webhook_checkoutCompletedPaid_marksOrderPaidAndReducesStock() throws Exception {
		PendingOrder order = pendingOrder(10, 3);

		mvc.perform(signed(event("checkout.session.completed", order.sessionId(), "paid")))
				.andExpect(status().isOk());

		assertThat(orderStatus(order.id())).isEqualTo("PAID");
		assertThat(paymentStatus(order.id())).isEqualTo("PAID");
		assertThat(stock(order.productId())).isEqualTo(7);
	}

	@Test
	void webhook_duplicateEvent_isProcessedOnce() throws Exception {
		PendingOrder order = pendingOrder(10, 3);
		String payload = event("checkout.session.completed", order.sessionId(), "paid");

		mvc.perform(signed(payload)).andExpect(status().isOk());
		mvc.perform(signed(payload)).andExpect(status().isOk());

		assertThat(orderStatus(order.id())).isEqualTo("PAID");
		assertThat(stock(order.productId())).isEqualTo(7);
		assertThat(processedEvents(eventId(payload))).isEqualTo(1);
	}

	@Test
	void webhook_completedUnpaidThenAsyncSucceeded_marksOrderPaid() throws Exception {
		PendingOrder order = pendingOrder(10, 2);

		mvc.perform(signed(event("checkout.session.completed", order.sessionId(), "unpaid")))
				.andExpect(status().isOk());
		assertThat(orderStatus(order.id())).isEqualTo("PENDING_PAYMENT");
		assertThat(stock(order.productId())).isEqualTo(10);

		mvc.perform(signed(event("checkout.session.async_payment_succeeded", order.sessionId(), "paid")))
				.andExpect(status().isOk());
		assertThat(orderStatus(order.id())).isEqualTo("PAID");
		assertThat(stock(order.productId())).isEqualTo(8);
	}

	@Test
	void webhook_asyncPaymentFailed_marksOrderAndPaymentFailed() throws Exception {
		PendingOrder order = pendingOrder(10, 2);

		mvc.perform(signed(event("checkout.session.async_payment_failed", order.sessionId(), "unpaid")))
				.andExpect(status().isOk());

		assertThat(orderStatus(order.id())).isEqualTo("FAILED");
		assertThat(paymentStatus(order.id())).isEqualTo("FAILED");
		assertThat(stock(order.productId())).isEqualTo(10);
	}

	@Test
	void webhook_sessionExpired_marksOrderFailedAndPaymentExpired() throws Exception {
		PendingOrder order = pendingOrder(10, 2);

		mvc.perform(signed(event("checkout.session.expired", order.sessionId(), "unpaid")))
				.andExpect(status().isOk());

		assertThat(orderStatus(order.id())).isEqualTo("FAILED");
		assertThat(paymentStatus(order.id())).isEqualTo("EXPIRED");
	}

	@Test
	void webhook_whenStockRanOut_refundsPaymentAndFailsOrder() throws Exception {
		PendingOrder order = pendingOrder(10, 3);
		jdbc.update("UPDATE products SET stock = 2 WHERE id = ?", order.productId());

		mvc.perform(signed(event("checkout.session.completed", order.sessionId(), "paid")))
				.andExpect(status().isOk());

		long paymentId = jdbc.queryForObject("SELECT id FROM payments WHERE order_id = ?", Long.class, order.id());
		verify(gateway).refundCheckoutSession(order.sessionId(), "refund-payment-" + paymentId);
		assertThat(orderStatus(order.id())).isEqualTo("FAILED");
		assertThat(paymentStatus(order.id())).isEqualTo("REFUNDED");
		assertThat(stock(order.productId())).isEqualTo(2);
	}

	@Test
	void webhook_whenRefundFails_returns502AndEventCanBeRetried() throws Exception {
		PendingOrder order = pendingOrder(10, 3);
		jdbc.update("UPDATE products SET stock = 2 WHERE id = ?", order.productId());
		String payload = event("checkout.session.completed", order.sessionId(), "paid");
		doThrow(new PaymentProviderException()).when(gateway).refundCheckoutSession(anyString(), anyString());

		mvc.perform(signed(payload)).andExpect(status().isBadGateway());

		assertThat(orderStatus(order.id())).isEqualTo("PENDING_PAYMENT");
		assertThat(paymentStatus(order.id())).isEqualTo("OPEN");
		assertThat(processedEvents(eventId(payload))).isZero();

		doNothing().when(gateway).refundCheckoutSession(anyString(), anyString());
		mvc.perform(signed(payload)).andExpect(status().isOk());

		assertThat(orderStatus(order.id())).isEqualTo("FAILED");
		assertThat(paymentStatus(order.id())).isEqualTo("REFUNDED");
	}

	@Test
	void webhook_forStaleSession_isAcknowledgedWithoutChanges() throws Exception {
		PendingOrder order = pendingOrder(10, 1);
		jdbc.update("UPDATE orders SET status = 'FAILED' WHERE id = ?", order.id());
		mvc.perform(post("/api/orders/" + order.id() + "/payments").header("Authorization", "Bearer " + order.token()))
				.andExpect(status().isCreated());

		mvc.perform(signed(event("checkout.session.expired", order.sessionId(), "unpaid")))
				.andExpect(status().isOk());

		assertThat(orderStatus(order.id())).isEqualTo("PENDING_PAYMENT");
		assertThat(jdbc.queryForList("SELECT status FROM payments WHERE order_id = ? ORDER BY id", String.class,
				order.id())).containsExactly("EXPIRED", "OPEN");
	}

	@Test
	void webhook_forUnknownSession_returns200() throws Exception {
		String payload = event("checkout.session.completed", "cs_test_unknown_" + UUID.randomUUID(), "paid");

		mvc.perform(signed(payload)).andExpect(status().isOk());

		assertThat(processedEvents(eventId(payload))).isEqualTo(1);
	}

	@Test
	void webhook_forUnrelatedEventType_returns200() throws Exception {
		String payload = """
				{"id":"evt_%s","object":"event","api_version":"%s","type":"customer.created",
				"data":{"object":{"id":"cus_test","object":"customer"}}}
				""".formatted(UUID.randomUUID(), Stripe.API_VERSION);

		mvc.perform(signed(payload)).andExpect(status().isOk());
	}

	private record PendingOrder(long id, long productId, String sessionId, String token) {
	}

	private PendingOrder pendingOrder(int stock, int quantity) throws Exception {
		Product product = products.save(new Product("Lamp " + UUID.randomUUID(), "", 1999, stock));
		String token = customerToken();
		MvcResult created = mvc.perform(post("/api/orders").header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"items\":[{\"productId\":%d,\"quantity\":%d}]}".formatted(product.getId(), quantity)))
				.andExpect(status().isCreated()).andReturn();
		long orderId = JsonPath.<Integer>read(created.getResponse().getContentAsString(), "$.id").longValue();
		mvc.perform(post("/api/orders/" + orderId + "/payments").header("Authorization", "Bearer " + token))
				.andExpect(status().isCreated());
		String sessionId = jdbc.queryForObject("SELECT provider_session_id FROM payments WHERE order_id = ?",
				String.class, orderId);
		return new PendingOrder(orderId, product.getId(), sessionId, token);
	}

	private static String event(String type, String sessionId, String paymentStatus) {
		return """
				{"id":"evt_%s","object":"event","api_version":"%s","type":"%s",
				"data":{"object":{"id":"%s","object":"checkout.session","payment_status":"%s"}}}
				""".formatted(UUID.randomUUID(), Stripe.API_VERSION, type, sessionId, paymentStatus);
	}

	private static MockHttpServletRequestBuilder signed(String payload) throws Exception {
		return post(WEBHOOK_URL).contentType(MediaType.APPLICATION_JSON).content(payload)
				.header("Stripe-Signature", signature(payload, WEBHOOK_SECRET));
	}

	private static String signature(String payload, String secret) throws Exception {
		long timestamp = Instant.now().getEpochSecond();
		Mac mac = Mac.getInstance("HmacSHA256");
		mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
		byte[] digest = mac.doFinal((timestamp + "." + payload).getBytes(StandardCharsets.UTF_8));
		return "t=" + timestamp + ",v1=" + HexFormat.of().formatHex(digest);
	}

	private static String eventId(String payload) {
		return JsonPath.read(payload, "$.id");
	}

	private String orderStatus(long orderId) {
		return jdbc.queryForObject("SELECT status FROM orders WHERE id = ?", String.class, orderId);
	}

	private String paymentStatus(long orderId) {
		return jdbc.queryForObject("SELECT status FROM payments WHERE order_id = ? ORDER BY id DESC LIMIT 1",
				String.class, orderId);
	}

	private int stock(long productId) {
		return jdbc.queryForObject("SELECT stock FROM products WHERE id = ?", Integer.class, productId);
	}

	private int processedEvents(String eventId) {
		return jdbc.queryForObject("SELECT count(*) FROM processed_webhook_events WHERE event_id = ?",
				Integer.class, eventId);
	}

	private String customerToken() throws Exception {
		String email = "user-" + UUID.randomUUID() + "@example.com";
		String credentials = "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, PASSWORD);
		mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON).content(credentials))
				.andExpect(status().isCreated());
		MvcResult result = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content(credentials))
				.andExpect(status().isOk()).andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
	}

}
