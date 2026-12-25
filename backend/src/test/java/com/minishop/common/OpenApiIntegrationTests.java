package com.minishop.common;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.empty;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.autoconfigure.web.DataWebProperties;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.minishop.TestcontainersConfiguration;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestcontainersConfiguration.class)
class OpenApiIntegrationTests {

	private static final String PROBLEM_REF =
			".content['application/problem+json'].schema['$ref']";

	@Autowired
	MockMvc mvc;

	@Autowired
	DataWebProperties webProperties;

	@Test
	void swaggerUi_withoutToken_isAvailable() throws Exception {
		mvc.perform(get("/swagger-ui.html"))
				.andExpect(status().isFound())
				.andExpect(redirectedUrl("/swagger-ui/index.html"));
		mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
	}

	@Test
	void apiDocs_withoutToken_requireBearerAuthByDefault() throws Exception {
		apiDocs()
				.andExpect(jsonPath("$.components.securitySchemes.bearerAuth.type").value("http"))
				.andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"))
				.andExpect(jsonPath("$.security[0].bearerAuth").exists());
	}

	@ParameterizedTest
	@CsvSource({
			"/api/auth/register, post",
			"/api/auth/login, post",
			"/api/products, get",
			"/api/products/{id}, get",
			"/api/payments/stripe/webhook, post" })
	void apiDocs_publicOperation_requiresNoToken(String path, String method) throws Exception {
		apiDocs().andExpect(jsonPath(operation(path, method) + ".security").value(empty()));
	}

	@ParameterizedTest
	@CsvSource({
			"/api/users/me, get",
			"/api/products, post",
			"/api/products/{id}, put",
			"/api/products/{id}, delete",
			"/api/orders, get",
			"/api/orders, post",
			"/api/orders/{id}, get",
			"/api/orders/{id}/cancel, post",
			"/api/orders/{orderId}/payments, post",
			"/api/admin/orders, get",
			"/api/admin/orders/{id}, get" })
	void apiDocs_protectedOperation_inheritsBearerAuthAndDocuments401(String path, String method) throws Exception {
		apiDocs()
				.andExpect(jsonPath(operation(path, method) + ".security").doesNotExist())
				.andExpect(jsonPath(operation(path, method) + ".responses['401']" + PROBLEM_REF)
						.value("#/components/schemas/ProblemDetail"));
	}

	@Test
	void apiDocs_errorResponses_useProblemDetail() throws Exception {
		String create = operation("/api/orders", "post");
		apiDocs()
				.andExpect(jsonPath(create + ".responses.keys()")
						.value(containsInAnyOrder("201", "400", "401", "409", "default")))
				.andExpect(jsonPath(create + ".responses['409'].content.keys()")
						.value(contains("application/problem+json")))
				.andExpect(jsonPath(create + ".responses['201'].content['application/json'].schema['$ref']")
						.value("#/components/schemas/OrderResponse"))
				.andExpect(jsonPath("$.components.schemas.ProblemDetail.properties.keys()")
						.value(containsInAnyOrder("type", "title", "status", "detail", "instance", "errors")));
	}

	@Test
	void apiDocs_pagedOperations_listOnlySupportedParameters() throws Exception {
		apiDocs()
				.andExpect(jsonPath(operation("/api/products", "get") + ".parameters[*].name")
						.value(containsInAnyOrder("search", "page", "size", "sort")))
				.andExpect(jsonPath(operation("/api/orders", "get") + ".parameters[*].name")
						.value(containsInAnyOrder("page", "size")))
				.andExpect(jsonPath(operation("/api/admin/orders", "get") + ".parameters[*].name")
						.value(containsInAnyOrder("page", "size")));
	}

	@ParameterizedTest
	@CsvSource({ "/api/products", "/api/orders", "/api/admin/orders" })
	void apiDocs_pageSize_matchesConfiguredLimits(String path) throws Exception {
		DataWebProperties.Pageable pageable = webProperties.getPageable();
		String size = operation(path, "get") + ".parameters[?(@.name=='size')].schema";
		apiDocs()
				.andExpect(jsonPath(size + ".default").value(pageable.getDefaultPageSize()))
				.andExpect(jsonPath(size + ".maximum").value(pageable.getMaxPageSize()));
	}

	@Test
	void apiDocs_updateProduct_showsQuotedETagInIfMatch() throws Exception {
		apiDocs().andExpect(jsonPath(operation("/api/products/{id}", "put")
				+ ".parameters[?(@.name=='If-Match')].example").value("\"0\""));
	}

	private ResultActions apiDocs() throws Exception {
		return mvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
	}

	private static String operation(String path, String method) {
		return "$.paths['" + path + "']." + method;
	}

}
