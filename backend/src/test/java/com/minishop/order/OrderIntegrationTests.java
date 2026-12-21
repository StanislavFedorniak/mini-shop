package com.minishop.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.minishop.TestcontainersConfiguration;
import com.minishop.auth.AdminProperties;
import com.minishop.product.Product;
import com.minishop.product.ProductRepository;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class OrderIntegrationTests {

	private static final String PASSWORD = "customer-password";

	@Autowired
	MockMvc mvc;

	@Autowired
	ProductRepository products;

	@Autowired
	JdbcTemplate jdbc;

	@Autowired
	AdminProperties adminProperties;

	@Test
	void create_withValidItems_returns201WithServerPricesAndTotal() throws Exception {
		Product lamp = products.save(new Product("Lamp " + uniqueTag(), "", 1999, 10));
		Product desk = products.save(new Product("Desk " + uniqueTag(), "", 12999, 2));

		MvcResult result = mvc.perform(create(customerToken(), """
				{"items":[{"productId":%d,"quantity":3},{"productId":%d,"quantity":1}]}
				""".formatted(lamp.getId(), desk.getId())))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.status").value("NEW"))
				.andExpect(jsonPath("$.currency").value("USD"))
				.andExpect(jsonPath("$.items.length()").value(2))
				.andExpect(jsonPath("$.items[0].productId").value(lamp.getId()))
				.andExpect(jsonPath("$.items[0].productName").value(lamp.getName()))
				.andExpect(jsonPath("$.items[0].unitPrice").value(1999))
				.andExpect(jsonPath("$.items[0].quantity").value(3))
				.andExpect(jsonPath("$.items[0].lineTotal").value(5997))
				.andExpect(jsonPath("$.items[1].lineTotal").value(12999))
				.andExpect(jsonPath("$.total").value(5997 + 12999))
				.andReturn();

		Integer id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
		assertThat(result.getResponse().getHeader(HttpHeaders.LOCATION)).endsWith("/api/orders/" + id);
	}

	@Test
	void create_ignoresClientSuppliedPrice() throws Exception {
		Product lamp = products.save(new Product("Lamp " + uniqueTag(), "", 1999, 10));

		mvc.perform(create(customerToken(), """
				{"items":[{"productId":%d,"quantity":1,"unitPrice":1}],"total":1}
				""".formatted(lamp.getId())))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.items[0].unitPrice").value(1999))
				.andExpect(jsonPath("$.total").value(1999));
	}

	@Test
	void create_whenProductPriceChangesLater_orderKeepsSnapshot() throws Exception {
		Product lamp = products.save(new Product("Lamp " + uniqueTag(), "", 1999, 10));
		String originalName = lamp.getName();

		MvcResult result = mvc.perform(create(customerToken(), body(lamp.getId(), 2)))
				.andExpect(status().isCreated())
				.andReturn();
		Integer orderId = JsonPath.read(result.getResponse().getContentAsString(), "$.id");

		lamp.update("Renamed", "", 5000, 10);
		products.saveAndFlush(lamp);

		var row = jdbc.queryForMap("""
				SELECT i.product_name, i.unit_price, i.line_total, o.total
				FROM order_items i JOIN orders o ON o.id = i.order_id
				WHERE o.id = ?
				""", orderId.longValue());
		assertThat(row).containsEntry("product_name", originalName)
				.containsEntry("unit_price", 1999L)
				.containsEntry("line_total", 3998L)
				.containsEntry("total", 3998L);
	}

	@Test
	void create_whenInvalid_returns400WithFieldErrors() throws Exception {
		String token = customerToken();

		mvc.perform(create(token, "{\"items\":[]}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[?(@.field=='items')]").exists());

		mvc.perform(create(token, "{}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[?(@.field=='items')]").exists());

		mvc.perform(create(token, """
				{"items":[{"productId":1,"quantity":0},{"productId":2,"quantity":101},{"quantity":1}]}
				"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[?(@.field=='items[0].quantity')]").exists())
				.andExpect(jsonPath("$.errors[?(@.field=='items[1].quantity')]").exists())
				.andExpect(jsonPath("$.errors[?(@.field=='items[2].productId')]").exists());
	}

	@Test
	void create_withDuplicateProductIds_returns400() throws Exception {
		Product lamp = products.save(new Product("Lamp " + uniqueTag(), "", 1999, 10));

		mvc.perform(create(customerToken(), """
				{"items":[{"productId":%1$d,"quantity":1},{"productId":%1$d,"quantity":2}]}
				""".formatted(lamp.getId())))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[?(@.field=='items')]").exists());
	}

	@Test
	void create_withUnknownOrArchivedProduct_returns400WithItemField() throws Exception {
		Product active = products.save(new Product("Lamp " + uniqueTag(), "", 1999, 10));
		Product archived = new Product("Old " + uniqueTag(), "", 999, 10);
		archived.archive();
		products.save(archived);

		mvc.perform(create(customerToken(), """
				{"items":[{"productId":%d,"quantity":1},{"productId":%d,"quantity":1},{"productId":%d,"quantity":1}]}
				""".formatted(active.getId(), archived.getId(), Long.MAX_VALUE)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.length()").value(2))
				.andExpect(jsonPath("$.errors[?(@.field=='items[1].productId')]").exists())
				.andExpect(jsonPath("$.errors[?(@.field=='items[2].productId')]").exists());
	}

	@Test
	void create_whenQuantityExceedsStock_returns409AndKeepsStock() throws Exception {
		Product lamp = products.save(new Product("Lamp " + uniqueTag(), "", 1999, 2));

		mvc.perform(create(customerToken(), body(lamp.getId(), 3)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.status").value(409))
				.andExpect(jsonPath("$.detail").isNotEmpty());

		assertThat(products.findById(lamp.getId())).get().extracting(Product::getStock).isEqualTo(2);
	}

	@Test
	void create_withQuantityEqualToStock_returns201AndKeepsStock() throws Exception {
		Product lamp = products.save(new Product("Lamp " + uniqueTag(), "", 1999, 2));

		mvc.perform(create(customerToken(), body(lamp.getId(), 2)))
				.andExpect(status().isCreated());

		assertThat(products.findById(lamp.getId())).get().extracting(Product::getStock).isEqualTo(2);
	}

	@Test
	void create_withoutToken_returns401() throws Exception {
		mvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON).content(body(1L, 1)))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.status").value(401));
	}

	@Test
	void get_ownOrder_returns200WithItems() throws Exception {
		Product lamp = products.save(new Product("Lamp " + uniqueTag(), "", 1999, 10));
		String token = customerToken();
		long orderId = placeOrder(token, lamp.getId(), 2);

		mvc.perform(get("/api/orders/" + orderId).header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(orderId))
				.andExpect(jsonPath("$.status").value("NEW"))
				.andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.items[0].productId").value(lamp.getId()))
				.andExpect(jsonPath("$.items[0].quantity").value(2))
				.andExpect(jsonPath("$.total").value(3998))
				.andExpect(jsonPath("$.userId").doesNotExist());
	}

	@Test
	void get_otherUsersOrder_returns404SameAsNonExistent() throws Exception {
		Product lamp = products.save(new Product("Lamp " + uniqueTag(), "", 1999, 10));
		long orderId = placeOrder(customerToken(), lamp.getId(), 1);
		String intruder = customerToken();

		MvcResult foreign = mvc.perform(get("/api/orders/" + orderId).header("Authorization", "Bearer " + intruder))
				.andExpect(status().isNotFound())
				.andReturn();
		MvcResult missing = mvc.perform(get("/api/orders/" + Long.MAX_VALUE)
				.header("Authorization", "Bearer " + intruder))
				.andExpect(status().isNotFound())
				.andReturn();

		assertThat(JsonPath.<String>read(foreign.getResponse().getContentAsString(), "$.detail"))
				.isEqualTo(JsonPath.read(missing.getResponse().getContentAsString(), "$.detail"));
		assertThat(foreign.getResponse().getContentAsString()).doesNotContain(lamp.getName());
	}

	@Test
	void list_returnsOnlyOwnOrdersNewestFirst() throws Exception {
		Product lamp = products.save(new Product("Lamp " + uniqueTag(), "", 1999, 10));
		Product desk = products.save(new Product("Desk " + uniqueTag(), "", 12999, 10));
		String token = customerToken();
		long first = placeOrder(token, lamp.getId(), 1);
		long second = mvcOrderId(mvc.perform(create(token, """
				{"items":[{"productId":%d,"quantity":1},{"productId":%d,"quantity":1}]}
				""".formatted(lamp.getId(), desk.getId()))).andExpect(status().isCreated()).andReturn());
		placeOrder(customerToken(), lamp.getId(), 1);

		mvc.perform(get("/api/orders").param("sort", "id,asc").header("Authorization", "Bearer " + token))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(2))
				.andExpect(jsonPath("$.content.length()").value(2))
				.andExpect(jsonPath("$.content[0].id").value(second))
				.andExpect(jsonPath("$.content[0].itemCount").value(2))
				.andExpect(jsonPath("$.content[0].total").value(1999 + 12999))
				.andExpect(jsonPath("$.content[0].items").doesNotExist())
				.andExpect(jsonPath("$.content[1].id").value(first))
				.andExpect(jsonPath("$.content[1].itemCount").value(1));
	}

	@Test
	void adminList_includesOrdersOfAllUsers() throws Exception {
		Product lamp = products.save(new Product("Lamp " + uniqueTag(), "", 1999, 10));
		long a = placeOrder(customerToken(), lamp.getId(), 1);
		long b = placeOrder(customerToken(), lamp.getId(), 2);

		mvc.perform(get("/api/admin/orders").param("size", "50").header("Authorization", "Bearer " + adminToken()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].id").value(b))
				.andExpect(jsonPath("$.content[1].id").value(a))
				.andExpect(jsonPath("$.content[0].userId").isNumber())
				.andExpect(jsonPath("$.content[1].userId").isNumber());
	}

	@Test
	void adminGet_anyOrder_returns200WithOwner() throws Exception {
		Product lamp = products.save(new Product("Lamp " + uniqueTag(), "", 1999, 10));
		long orderId = placeOrder(customerToken(), lamp.getId(), 3);

		mvc.perform(get("/api/admin/orders/" + orderId).header("Authorization", "Bearer " + adminToken()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(orderId))
				.andExpect(jsonPath("$.userId").isNumber())
				.andExpect(jsonPath("$.items[0].quantity").value(3))
				.andExpect(jsonPath("$.total").value(5997));
	}

	@Test
	void adminEndpoints_asCustomer_return403() throws Exception {
		String token = customerToken();

		mvc.perform(get("/api/admin/orders").header("Authorization", "Bearer " + token))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.status").value(403));
		mvc.perform(get("/api/admin/orders/1").header("Authorization", "Bearer " + token))
				.andExpect(status().isForbidden());
	}

	@Test
	void list_withoutToken_returns401() throws Exception {
		mvc.perform(get("/api/orders"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.status").value(401));
	}

	@Test
	void cancel_ownNewOrder_returns200AndKeepsRecordCancelled() throws Exception {
		Product lamp = products.save(new Product("Lamp " + uniqueTag(), "", 1999, 10));
		String token = customerToken();
		long orderId = placeOrder(token, lamp.getId(), 2);

		mvc.perform(cancel(token, orderId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(orderId))
				.andExpect(jsonPath("$.status").value("CANCELLED"))
				.andExpect(jsonPath("$.items.length()").value(1))
				.andExpect(jsonPath("$.total").value(3998));

		var row = jdbc.queryForMap("SELECT status, updated_at > created_at AS touched FROM orders WHERE id = ?",
				orderId);
		assertThat(row).containsEntry("status", "CANCELLED").containsEntry("touched", true);
		assertThat(products.findById(lamp.getId())).get().extracting(Product::getStock).isEqualTo(10);
	}

	@Test
	void cancel_twice_returns409() throws Exception {
		Product lamp = products.save(new Product("Lamp " + uniqueTag(), "", 1999, 10));
		String token = customerToken();
		long orderId = placeOrder(token, lamp.getId(), 1);

		mvc.perform(cancel(token, orderId)).andExpect(status().isOk());
		mvc.perform(cancel(token, orderId))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.status").value(409))
				.andExpect(jsonPath("$.detail").isNotEmpty());
	}

	@Test
	void cancel_paidOrder_returns409AndKeepsPaid() throws Exception {
		Product lamp = products.save(new Product("Lamp " + uniqueTag(), "", 1999, 10));
		String token = customerToken();
		long orderId = placeOrder(token, lamp.getId(), 1);
		jdbc.update("UPDATE orders SET status = 'PAID' WHERE id = ?", orderId);

		mvc.perform(cancel(token, orderId))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.status").value(409));

		assertThat(jdbc.queryForObject("SELECT status FROM orders WHERE id = ?", String.class, orderId))
				.isEqualTo("PAID");
	}

	@Test
	void cancel_otherUsersOrder_returns404AndKeepsStatus() throws Exception {
		Product lamp = products.save(new Product("Lamp " + uniqueTag(), "", 1999, 10));
		long orderId = placeOrder(customerToken(), lamp.getId(), 1);

		mvc.perform(cancel(customerToken(), orderId))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status").value(404));

		assertThat(jdbc.queryForObject("SELECT status FROM orders WHERE id = ?", String.class, orderId))
				.isEqualTo("NEW");
	}

	@Test
	void cancel_withoutToken_returns401() throws Exception {
		mvc.perform(post("/api/orders/1/cancel"))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.status").value(401));
	}

	private static MockHttpServletRequestBuilder cancel(String token, long orderId) {
		return post("/api/orders/" + orderId + "/cancel").header("Authorization", "Bearer " + token);
	}

	private long placeOrder(String token, Long productId, int quantity) throws Exception {
		return mvcOrderId(mvc.perform(create(token, body(productId, quantity)))
				.andExpect(status().isCreated()).andReturn());
	}

	private static long mvcOrderId(MvcResult result) throws Exception {
		return JsonPath.<Integer>read(result.getResponse().getContentAsString(), "$.id").longValue();
	}

	private String adminToken() throws Exception {
		String credentials = "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(adminProperties.email(),
				adminProperties.password());
		MvcResult result = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content(credentials))
				.andExpect(status().isOk()).andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
	}

	private static MockHttpServletRequestBuilder create(String token, String body) {
		return post("/api/orders").header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON).content(body);
	}

	private static String body(Long productId, int quantity) {
		return "{\"items\":[{\"productId\":%d,\"quantity\":%d}]}".formatted(productId, quantity);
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
