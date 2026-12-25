package com.minishop.product;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.jayway.jsonpath.JsonPath;
import com.minishop.TestcontainersConfiguration;
import com.minishop.auth.AdminProperties;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class ProductIntegrationTests {

	@Autowired
	MockMvc mvc;

	private static final String CUSTOMER_PASSWORD = "customer-password";

	@Autowired
	ProductRepository products;

	@Autowired
	AdminProperties adminProperties;

	@Test
	void list_searchIsCaseInsensitiveAndFiltersByName() throws Exception {
		String tag = uniqueTag();
		products.save(new Product("Red " + tag + " Lamp", "", 1500, 3));
		products.save(new Product("Blue " + tag + " Lamp", "", 2500, 3));
		products.save(new Product("Unrelated " + uniqueTag(), "", 999, 1));

		mvc.perform(get("/api/products").param("search", tag.toUpperCase()).param("sort", "price,desc"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(2))
				.andExpect(jsonPath("$.content[0].name").value("Blue " + tag + " Lamp"))
				.andExpect(jsonPath("$.content[0].price").value(2500))
				.andExpect(jsonPath("$.content[0].currency").value("USD"))
				.andExpect(jsonPath("$.content[1].name").value("Red " + tag + " Lamp"));
	}

	@Test
	void list_returnsRequestedPageWithMetadata() throws Exception {
		String tag = uniqueTag();
		for (int i = 1; i <= 5; i++) {
			products.save(new Product(tag + " item " + i, "", 100L * i, 1));
		}

		mvc.perform(get("/api/products").param("search", tag).param("page", "2").param("size", "2")
				.param("sort", "price"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(1))
				.andExpect(jsonPath("$.content[0].name").value(tag + " item 5"))
				.andExpect(jsonPath("$.page").value(2))
				.andExpect(jsonPath("$.size").value(2))
				.andExpect(jsonPath("$.totalElements").value(5))
				.andExpect(jsonPath("$.totalPages").value(3));
	}

	@Test
	void list_withoutPagingParameters_usesConfiguredSizeAndSortsById() throws Exception {
		String tag = uniqueTag();
		products.save(new Product(tag + " B", "", 200, 1));
		products.save(new Product(tag + " A", "", 100, 1));

		mvc.perform(get("/api/products").param("search", tag))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.size").value(20))
				.andExpect(jsonPath("$.content[0].name").value(tag + " B"))
				.andExpect(jsonPath("$.content[1].name").value(tag + " A"));
	}

	@Test
	void list_whenSizeExceedsMax_clampsToMax() throws Exception {
		mvc.perform(get("/api/products").param("size", "1000"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.size").value(50));
	}

	@Test
	void list_whenSortPropertyUnsupported_returns400() throws Exception {
		mvc.perform(get("/api/products").param("sort", "archived"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.detail").isNotEmpty());
	}

	@Test
	void archivedProduct_isHiddenFromListAndDetails() throws Exception {
		String tag = uniqueTag();
		Product archived = new Product(tag + " archived", "", 100, 1);
		archived.archive();
		products.save(archived);
		products.save(new Product(tag + " active", "", 100, 1));

		mvc.perform(get("/api/products").param("search", tag))
				.andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.content[0].name").value(tag + " active"));
		mvc.perform(get("/api/products/{id}", archived.getId()))
				.andExpect(status().isNotFound());
	}

	@Test
	void details_withoutToken_returnsProductWithMinorUnitPriceAndCurrency() throws Exception {
		Product product = products.save(new Product("Desk " + uniqueTag(), "Oak desk", 12999, 7));

		mvc.perform(get("/api/products/{id}", product.getId()))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.id").value(product.getId()))
				.andExpect(jsonPath("$.name").value(product.getName()))
				.andExpect(jsonPath("$.description").value("Oak desk"))
				.andExpect(jsonPath("$.price").value(12999))
				.andExpect(jsonPath("$.currency").value("USD"))
				.andExpect(jsonPath("$.stock").value(7))
				.andExpect(jsonPath("$.archived").doesNotExist())
				.andExpect(jsonPath("$.version").doesNotExist());
	}

	@Test
	void details_whenMissing_returns404ProblemDetail() throws Exception {
		mvc.perform(get("/api/products/{id}", Long.MAX_VALUE))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status").value(404))
				.andExpect(jsonPath("$.type").isNotEmpty())
				.andExpect(jsonPath("$.instance").isNotEmpty());
	}

	@Test
	void details_returnsVersionETag() throws Exception {
		Product product = products.save(new Product("Chair " + uniqueTag(), "", 500, 1));

		mvc.perform(get("/api/products/{id}", product.getId()))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.ETAG, "\"0\""));
	}

	@Test
	void create_withoutToken_returns401() throws Exception {
		mvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON).content(validBody("x")))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.status").value(401));
	}

	@Test
	void create_asCustomer_returns403() throws Exception {
		mvc.perform(create(customerToken(), validBody("x")))
				.andExpect(status().isForbidden())
				.andExpect(jsonPath("$.status").value(403));
	}

	@Test
	void create_asAdmin_returns201WithLocationAndETag() throws Exception {
		String name = "Lamp " + uniqueTag();

		MvcResult result = mvc.perform(create(adminToken(), validBody(name)))
				.andExpect(status().isCreated())
				.andExpect(header().string(HttpHeaders.ETAG, "\"0\""))
				.andExpect(jsonPath("$.name").value(name))
				.andExpect(jsonPath("$.description").value("Desk lamp"))
				.andExpect(jsonPath("$.price").value(1999))
				.andExpect(jsonPath("$.currency").value("USD"))
				.andExpect(jsonPath("$.stock").value(5))
				.andReturn();

		String location = result.getResponse().getHeader(HttpHeaders.LOCATION);
		Integer id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
		assertThat(location).endsWith("/api/products/" + id);
		mvc.perform(get(location))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.name").value(name));
	}

	@Test
	void create_whenInvalid_returns400WithFieldErrors() throws Exception {
		mvc.perform(create(adminToken(), "{\"name\":\" \",\"price\":0,\"stock\":-1}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[?(@.field=='name')]").exists())
				.andExpect(jsonPath("$.errors[?(@.field=='price')]").exists())
				.andExpect(jsonPath("$.errors[?(@.field=='stock')]").exists());

		mvc.perform(create(adminToken(), "{\"name\":\"No price\",\"stock\":1}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors[?(@.field=='price')]").exists());
	}

	@Test
	void update_withCurrentETag_returns200AndChangesETag() throws Exception {
		Product product = products.save(new Product("Old " + uniqueTag(), "", 100, 1));
		String name = "New " + uniqueTag();

		mvc.perform(update(adminToken(), product.getId(), "\"0\"", validBody(name)))
				.andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.ETAG, "\"1\""))
				.andExpect(jsonPath("$.name").value(name))
				.andExpect(jsonPath("$.price").value(1999))
				.andExpect(jsonPath("$.stock").value(5));

		mvc.perform(get("/api/products/{id}", product.getId()))
				.andExpect(header().string(HttpHeaders.ETAG, "\"1\""))
				.andExpect(jsonPath("$.name").value(name));
	}

	@Test
	void update_withStaleETag_returns412() throws Exception {
		Product product = products.save(new Product("Item " + uniqueTag(), "", 100, 1));
		String token = adminToken();
		mvc.perform(update(token, product.getId(), "\"0\"", validBody("First")))
				.andExpect(status().isOk());

		mvc.perform(update(token, product.getId(), "\"0\"", validBody("Second")))
				.andExpect(status().isPreconditionFailed())
				.andExpect(jsonPath("$.status").value(412));
	}

	@Test
	void update_withoutIfMatch_returns428() throws Exception {
		Product product = products.save(new Product("Item " + uniqueTag(), "", 100, 1));

		mvc.perform(update(adminToken(), product.getId(), null, validBody("x")))
				.andExpect(status().isPreconditionRequired())
				.andExpect(jsonPath("$.status").value(428))
				.andExpect(jsonPath("$.type").isNotEmpty())
				.andExpect(jsonPath("$.instance").isNotEmpty());
	}

	@Test
	void update_asCustomer_returns403() throws Exception {
		Product product = products.save(new Product("Item " + uniqueTag(), "", 100, 1));

		mvc.perform(update(customerToken(), product.getId(), "\"0\"", validBody("x")))
				.andExpect(status().isForbidden());
	}

	@Test
	void update_whenArchived_returns404() throws Exception {
		Product product = new Product("Item " + uniqueTag(), "", 100, 1);
		product.archive();
		products.save(product);

		mvc.perform(update(adminToken(), product.getId(), "\"0\"", validBody("x")))
				.andExpect(status().isNotFound());
	}

	@Test
	void delete_asAdmin_returns204AndKeepsRowArchived() throws Exception {
		Product product = products.save(new Product("Item " + uniqueTag(), "", 100, 1));
		String token = adminToken();

		mvc.perform(delete("/api/products/{id}", product.getId()).header("Authorization", "Bearer " + token))
				.andExpect(status().isNoContent());

		mvc.perform(get("/api/products/{id}", product.getId())).andExpect(status().isNotFound());
		assertThat(products.findById(product.getId())).get().extracting(Product::isArchived).isEqualTo(true);
		mvc.perform(delete("/api/products/{id}", product.getId()).header("Authorization", "Bearer " + token))
				.andExpect(status().isNotFound());
	}

	@Test
	void delete_asCustomer_returns403() throws Exception {
		Product product = products.save(new Product("Item " + uniqueTag(), "", 100, 1));

		mvc.perform(delete("/api/products/{id}", product.getId())
				.header("Authorization", "Bearer " + customerToken()))
				.andExpect(status().isForbidden());
	}

	private static MockHttpServletRequestBuilder create(String token, String body) {
		return post("/api/products").header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON).content(body);
	}

	private static MockHttpServletRequestBuilder update(String token, Long id, String ifMatch, String body) {
		MockHttpServletRequestBuilder request = put("/api/products/{id}", id)
				.header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_JSON).content(body);
		return ifMatch == null ? request : request.header(HttpHeaders.IF_MATCH, ifMatch);
	}

	private static String validBody(String name) {
		return "{\"name\":\"%s\",\"description\":\"Desk lamp\",\"price\":1999,\"stock\":5}".formatted(name);
	}

	private String adminToken() throws Exception {
		return login(adminProperties.email(), adminProperties.password());
	}

	private String customerToken() throws Exception {
		String email = "user-" + UUID.randomUUID() + "@example.com";
		mvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content(credentials(email, CUSTOMER_PASSWORD)))
				.andExpect(status().isCreated());
		return login(email, CUSTOMER_PASSWORD);
	}

	private String login(String email, String password) throws Exception {
		MvcResult result = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content(credentials(email, password)))
				.andExpect(status().isOk()).andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.accessToken");
	}

	private static String credentials(String email, String password) {
		return "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password);
	}

	private static String uniqueTag() {
		return "t" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
	}

}
