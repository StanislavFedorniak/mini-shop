package com.minishop.product;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.minishop.TestcontainersConfiguration;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class ProductIntegrationTests {

	@Autowired
	MockMvc mvc;

	@Autowired
	ProductRepository products;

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

	private static String uniqueTag() {
		return "t" + UUID.randomUUID().toString().replace("-", "").substring(0, 12);
	}

}
