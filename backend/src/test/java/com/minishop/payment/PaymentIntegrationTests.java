package com.minishop.payment;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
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
import com.minishop.payment.gateway.CheckoutRequest;
import com.minishop.payment.gateway.CheckoutSession;
import com.minishop.payment.gateway.CheckoutSessionCompletedException;
import com.minishop.payment.gateway.PaymentGateway;
import com.minishop.payment.gateway.PaymentProvider;
import com.minishop.payment.gateway.PaymentProviderException;
import com.minishop.product.Product;
import com.minishop.product.ProductRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class PaymentIntegrationTests {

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
	void start_forNewOrder_returns201WithUrlAndOrderPendingPayment() throws Exception {
		Product lamp = products.save(new Product("Lamp " + uniqueTag(), "", 1999, 10));
		Product desk = products.save(new Product("Desk " + uniqueTag(), "", 12999, 5));
		String token = customerToken();
		long orderId = orderId(mvc.perform(post("/api/orders").header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON).content("""
						{"items":[{"productId":%d,"quantity":3},{"productId":%d,"quantity":1}]}
						""".formatted(lamp.getId(), desk.getId())))
				.andExpect(status().isCreated()).andReturn());

		mvc.perform(startPayment(token, orderId))
				.andExpect(status().isCreated())
				.andExpect(header().string("Location", endsWith("/api/orders/" + orderId)))
				.andExpect(jsonPath("$.paymentId").isNumber())
				.andExpect(jsonPath("$.paymentUrl").value(startsWith("https://checkout.stripe.test/")))
				.andExpect(jsonPath("$.expiresAt").isNotEmpty());

		ArgumentCaptor<CheckoutRequest> captor = ArgumentCaptor.forClass(CheckoutRequest.class);
		verify(gateway).createCheckoutSession(captor.capture());
		CheckoutRequest request = captor.getValue();
		assertThat(request.orderId()).isEqualTo(orderId);
		assertThat(request.currency()).isEqualTo("USD");
		assertThat(request.idempotencyKey()).isEqualTo("checkout-order-" + orderId + "-attempt-1");
		assertThat(request.items()).extracting("name", "unitAmount", "quantity").containsExactly(
				tuple(lamp.getName(), 1999L, 3),
				tuple(desk.getName(), 12999L, 1));

		assertThat(orderStatus(orderId)).isEqualTo("PENDING_PAYMENT");
		var payment = jdbc.queryForMap("SELECT status, amount, currency FROM payments WHERE order_id = ?", orderId);
		assertThat(payment).containsEntry("status", "OPEN").containsEntry("amount", 5997L + 12999L)
				.containsEntry("currency", "USD");
	}

	@Test
	void start_twice_reusesOpenSession_returns200AndCallsGatewayOnce() throws Exception {
		String token = customerToken();
		long orderId = placeOrder(token, 2);

		MvcResult first = mvc.perform(startPayment(token, orderId)).andExpect(status().isCreated()).andReturn();
		MvcResult second = mvc.perform(startPayment(token, orderId)).andExpect(status().isOk()).andReturn();

		assertThat(JsonPath.<String>read(second.getResponse().getContentAsString(), "$.paymentUrl"))
				.isEqualTo(JsonPath.read(first.getResponse().getContentAsString(), "$.paymentUrl"));
		verify(gateway, times(1)).createCheckoutSession(any());
		assertThat(jdbc.queryForObject("SELECT count(*) FROM payments WHERE order_id = ?", Long.class, orderId))
				.isEqualTo(1L);
	}

	@Test
	void start_forFailedOrder_expiresOldSessionAndCreatesNewOne() throws Exception {
		String token = customerToken();
		long orderId = placeOrder(token, 1);
		mvc.perform(startPayment(token, orderId)).andExpect(status().isCreated());
		String oldSession = jdbc.queryForObject("SELECT provider_session_id FROM payments WHERE order_id = ?",
				String.class, orderId);
		jdbc.update("UPDATE orders SET status = 'FAILED' WHERE id = ?", orderId);

		mvc.perform(startPayment(token, orderId)).andExpect(status().isCreated());

		verify(gateway).expireCheckoutSession(oldSession);
		ArgumentCaptor<CheckoutRequest> captor = ArgumentCaptor.forClass(CheckoutRequest.class);
		verify(gateway, times(2)).createCheckoutSession(captor.capture());
		assertThat(captor.getAllValues().get(1).idempotencyKey())
				.isEqualTo("checkout-order-" + orderId + "-attempt-2");
		assertThat(orderStatus(orderId)).isEqualTo("PENDING_PAYMENT");
		assertThat(jdbc.queryForList("SELECT status FROM payments WHERE order_id = ? ORDER BY id", String.class,
				orderId)).containsExactly("EXPIRED", "OPEN");
	}

	@Test
	void start_forPaidOrCancelledOrder_returns409AndDoesNotCallGateway() throws Exception {
		String token = customerToken();
		long paid = placeOrder(token, 1);
		jdbc.update("UPDATE orders SET status = 'PAID' WHERE id = ?", paid);
		long cancelled = placeOrder(token, 1);
		mvc.perform(post("/api/orders/" + cancelled + "/cancel").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk());

		mvc.perform(startPayment(token, paid))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.status").value(409));
		mvc.perform(startPayment(token, cancelled))
				.andExpect(status().isConflict());

		verify(gateway, never()).createCheckoutSession(any());
		assertThat(orderStatus(paid)).isEqualTo("PAID");
		assertThat(orderStatus(cancelled)).isEqualTo("CANCELLED");
	}

	@Test
	void start_forOtherUsersOrder_returns404() throws Exception {
		long orderId = placeOrder(customerToken(), 1);

		mvc.perform(startPayment(customerToken(), orderId))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status").value(404));

		verify(gateway, never()).createCheckoutSession(any());
		assertThat(orderStatus(orderId)).isEqualTo("NEW");
	}

	@Test
	void start_whenStockDropped_returns409AndOrderStaysNew() throws Exception {
		Product lamp = products.save(new Product("Lamp " + uniqueTag(), "", 1999, 5));
		String token = customerToken();
		long orderId = orderId(mvc.perform(post("/api/orders").header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"items\":[{\"productId\":%d,\"quantity\":3}]}".formatted(lamp.getId())))
				.andExpect(status().isCreated()).andReturn());
		jdbc.update("UPDATE products SET stock = 2 WHERE id = ?", lamp.getId());

		mvc.perform(startPayment(token, orderId))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.detail").isNotEmpty());

		verify(gateway, never()).createCheckoutSession(any());
		assertThat(orderStatus(orderId)).isEqualTo("NEW");
	}

	@Test
	void start_whenProviderFails_returns502AndOrderStaysNew() throws Exception {
		String token = customerToken();
		long orderId = placeOrder(token, 1);
		when(gateway.createCheckoutSession(any())).thenThrow(new PaymentProviderException());

		mvc.perform(startPayment(token, orderId))
				.andExpect(status().isBadGateway())
				.andExpect(jsonPath("$.status").value(502))
				.andExpect(jsonPath("$.detail").value("Payment provider request failed"));

		assertThat(orderStatus(orderId)).isEqualTo("NEW");
		assertThat(jdbc.queryForObject("SELECT count(*) FROM payments WHERE order_id = ?", Long.class, orderId))
				.isZero();
	}

	@Test
	void start_withoutToken_returns401() throws Exception {
		mvc.perform(post("/api/orders/1/payments"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.status").value(401));
	}

	@Test
	void cancel_pendingOrder_expiresSessionAndCancels() throws Exception {
		String token = customerToken();
		long orderId = placeOrder(token, 1);
		mvc.perform(startPayment(token, orderId)).andExpect(status().isCreated());
		String session = jdbc.queryForObject("SELECT provider_session_id FROM payments WHERE order_id = ?",
				String.class, orderId);

		mvc.perform(post("/api/orders/" + orderId + "/cancel").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"));

		verify(gateway).expireCheckoutSession(session);
		assertThat(jdbc.queryForObject("SELECT status FROM payments WHERE order_id = ?", String.class, orderId))
				.isEqualTo("EXPIRED");
	}

	@Test
	void cancel_pendingOrder_whenSessionCompleted_returns409AndStaysPending() throws Exception {
		String token = customerToken();
		long orderId = placeOrder(token, 1);
		mvc.perform(startPayment(token, orderId)).andExpect(status().isCreated());
		doThrow(new CheckoutSessionCompletedException()).when(gateway).expireCheckoutSession(anyString());

		mvc.perform(post("/api/orders/" + orderId + "/cancel").header("Authorization", "Bearer " + token))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.status").value(409));

		assertThat(orderStatus(orderId)).isEqualTo("PENDING_PAYMENT");
		assertThat(jdbc.queryForObject("SELECT status FROM payments WHERE order_id = ?", String.class, orderId))
				.isEqualTo("OPEN");
	}

	private static MockHttpServletRequestBuilder startPayment(String token, long orderId) {
		return post("/api/orders/" + orderId + "/payments").header("Authorization", "Bearer " + token);
	}

	private long placeOrder(String token, int quantity) throws Exception {
		Product product = products.save(new Product("Lamp " + uniqueTag(), "", 1999, 10));
		return orderId(mvc.perform(post("/api/orders").header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"items\":[{\"productId\":%d,\"quantity\":%d}]}".formatted(product.getId(), quantity)))
				.andExpect(status().isCreated()).andReturn());
	}

	private String orderStatus(long orderId) {
		return jdbc.queryForObject("SELECT status FROM orders WHERE id = ?", String.class, orderId);
	}

	private static long orderId(MvcResult result) throws Exception {
		return JsonPath.<Integer>read(result.getResponse().getContentAsString(), "$.id").longValue();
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

	private static String uniqueTag() {
		return "t" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
	}

}
