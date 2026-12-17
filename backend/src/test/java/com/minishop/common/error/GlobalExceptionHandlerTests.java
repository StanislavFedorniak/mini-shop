package com.minishop.common.error;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@WebMvcTest(ErrorTestController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(GlobalExceptionHandler.class)
class GlobalExceptionHandlerTests {

	@Autowired
	MockMvc mvc;

	@Test
	void validation_whenFieldsInvalid_returns400WithFieldErrors() throws Exception {
		ResultActions result = mvc.perform(post("/test/validate")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"\",\"quantity\":0}"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.length()").value(2))
				.andExpect(jsonPath("$.errors[?(@.field=='name')]").exists())
				.andExpect(jsonPath("$.errors[?(@.field=='quantity')]").exists());
		assertProblem(result, 400, "/test/validate");
	}

	@Test
	void malformedJson_returns400() throws Exception {
		assertProblem(mvc.perform(post("/test/validate")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{not json"))
				.andExpect(status().isBadRequest()), 400, "/test/validate");
	}

	@Test
	void typeMismatch_returns400() throws Exception {
		assertProblem(mvc.perform(get("/test/param").param("page", "abc"))
				.andExpect(status().isBadRequest()), 400, "/test/param");
	}

	@Test
	void missingParameter_returns400() throws Exception {
		assertProblem(mvc.perform(get("/test/param"))
				.andExpect(status().isBadRequest()), 400, "/test/param");
	}

	@Test
	void notFoundException_returns404() throws Exception {
		assertProblem(mvc.perform(get("/test/not-found"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.detail").value("Product 42 not found")), 404, "/test/not-found");
	}

	@Test
	void conflictException_returns409() throws Exception {
		assertProblem(mvc.perform(get("/test/conflict"))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.detail").value("Insufficient stock")), 409, "/test/conflict");
	}

	@Test
	void unexpectedException_returns500WithoutInternalDetails() throws Exception {
		assertProblem(mvc.perform(get("/test/boom"))
				.andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.detail").value("Internal server error")), 500, "/test/boom");
	}

	@Test
	void unknownPath_returnsProblemDetail() throws Exception {
		assertProblem(mvc.perform(get("/test/missing"))
				.andExpect(status().isNotFound()), 404, "/test/missing");
	}

	private void assertProblem(ResultActions result, int status, String instance) throws Exception {
		result.andExpect(jsonPath("$.type").isNotEmpty())
				.andExpect(jsonPath("$.title").isNotEmpty())
				.andExpect(jsonPath("$.status").value(status))
				.andExpect(jsonPath("$.detail").isNotEmpty())
				.andExpect(jsonPath("$.instance").value(instance));
	}

}
