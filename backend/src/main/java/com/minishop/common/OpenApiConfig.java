package com.minishop.common;

import java.net.URI;
import java.util.List;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;

import com.minishop.common.error.FieldViolation;

import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

@Configuration
public class OpenApiConfig {

	private static final String BEARER_AUTH = "bearerAuth";

	private static final String PROBLEM_SCHEMA = "ProblemDetail";

	@Bean
	OpenAPI openApi() {
		return new OpenAPI()
				.info(new Info()
						.title("Mini Shop API")
						.version("1.0")
						.description("Product catalog, orders and Stripe Checkout payments in test mode. "
								+ "Money is in minor currency units: 1999 is 19.99 USD."))
				.components(new Components().addSecuritySchemes(BEARER_AUTH, new SecurityScheme()
						.type(SecurityScheme.Type.HTTP)
						.scheme("bearer")
						.bearerFormat("JWT")
						.description("accessToken returned by POST /api/auth/login")))
				.addSecurityItem(new SecurityRequirement().addList(BEARER_AUTH));
	}

	@Bean
	OpenApiCustomizer problemDetailResponses() {
		return openApi -> {
			ModelConverters.getInstance(true).readAll(Problem.class).forEach(openApi.getComponents()::addSchemas);
			openApi.getPaths().values().stream()
					.flatMap(path -> path.readOperations().stream())
					.forEach(OpenApiConfig::describeErrors);
		};
	}

	private static void describeErrors(Operation operation) {
		ApiResponses responses = operation.getResponses();
		boolean requiresToken = operation.getSecurity() == null;
		if (requiresToken && !responses.containsKey("401")) {
			responses.addApiResponse("401", new ApiResponse().description("Missing or invalid access token"));
		}
		responses.addApiResponse("default", new ApiResponse().description("Any other error"));
		responses.forEach((code, response) -> {
			if (code.startsWith("4") || code.startsWith("5") || code.equals("default")) {
				response.setContent(problemContent());
			}
		});
	}

	private static Content problemContent() {
		return new Content().addMediaType(MediaType.APPLICATION_PROBLEM_JSON_VALUE,
				new io.swagger.v3.oas.models.media.MediaType()
						.schema(new Schema<>().$ref("#/components/schemas/" + PROBLEM_SCHEMA)));
	}

	@io.swagger.v3.oas.annotations.media.Schema(name = PROBLEM_SCHEMA, description = "RFC 9457 problem details")
	private record Problem(
			@io.swagger.v3.oas.annotations.media.Schema(example = "urn:problem-type:bad-request") URI type,
			@io.swagger.v3.oas.annotations.media.Schema(example = "Bad Request") String title,
			@io.swagger.v3.oas.annotations.media.Schema(example = "400") int status,
			@io.swagger.v3.oas.annotations.media.Schema(example = "Request validation failed") String detail,
			@io.swagger.v3.oas.annotations.media.Schema(example = "/api/orders") URI instance,
			@io.swagger.v3.oas.annotations.media.Schema(
					description = "Invalid fields, only for validation errors") List<FieldViolation> errors) {
	}

}
