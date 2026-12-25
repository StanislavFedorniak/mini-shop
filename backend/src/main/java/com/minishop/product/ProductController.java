package com.minishop.product;

import java.net.URI;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.SortDefault;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.minishop.common.PageParameters;
import com.minishop.common.PageResponse;
import com.minishop.common.error.PreconditionFailedException;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

@Tag(name = "Products")
@RestController
@RequestMapping("/api/products")
public class ProductController {

	private final ProductService service;

	public ProductController(ProductService service) {
		this.service = service;
	}

	@Operation(summary = "List products")
	@SecurityRequirements
	@PageParameters
	@Parameter(name = "sort", in = ParameterIn.QUERY, description = "id, name or price, optionally with asc or desc",
			example = "price,desc", schema = @Schema(type = "string", defaultValue = "id,asc"))
	@ApiResponse(responseCode = "200", description = "Page of products")
	@ApiResponse(responseCode = "400", description = "Unsupported sort property")
	@GetMapping
	public PageResponse<ProductResponse> list(
			@Parameter(description = "Part of the product name, case-insensitive")
			@RequestParam(required = false) String search,
			@Parameter(hidden = true) @SortDefault(sort = "id", direction = Sort.Direction.ASC) Pageable pageable) {
		return service.list(search, pageable);
	}

	@Operation(summary = "Get a product", description = "The ETag response header is needed to update the product.")
	@SecurityRequirements
	@ApiResponse(responseCode = "200", description = "Product")
	@ApiResponse(responseCode = "404", description = "Product not found")
	@GetMapping("/{id}")
	public ResponseEntity<ProductResponse> get(@PathVariable Long id) {
		VersionedProduct result = service.get(id);
		return ResponseEntity.ok().eTag(etag(result)).body(result.product());
	}

	@Operation(summary = "Create a product (admin)")
	@ApiResponse(responseCode = "201", description = "Product created")
	@ApiResponse(responseCode = "400", description = "Validation failed")
	@ApiResponse(responseCode = "403", description = "Not an admin")
	@PostMapping
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<ProductResponse> create(@Valid @RequestBody ProductRequest request) {
		VersionedProduct result = service.create(request);
		URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
				.buildAndExpand(result.product().id()).toUri();
		return ResponseEntity.created(location).eTag(etag(result)).body(result.product());
	}

	@Operation(summary = "Replace a product (admin)")
	@ApiResponse(responseCode = "200", description = "Product updated")
	@ApiResponse(responseCode = "400", description = "Validation failed")
	@ApiResponse(responseCode = "403", description = "Not an admin")
	@ApiResponse(responseCode = "404", description = "Product not found")
	@ApiResponse(responseCode = "412", description = "Product has changed since it was read")
	@ApiResponse(responseCode = "428", description = "If-Match header is missing")
	@PutMapping("/{id}")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<ProductResponse> update(@PathVariable Long id,
			@Parameter(description = "Current ETag of the product, with quotes", required = true,
					example = "\"\\\"0\\\"\"")
			@RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
			@Valid @RequestBody ProductRequest request) {
		VersionedProduct result = service.update(id, expectedVersion(ifMatch), request);
		return ResponseEntity.ok().eTag(etag(result)).body(result.product());
	}

	@Operation(summary = "Archive a product (admin)",
			description = "The product disappears from the catalog, existing orders keep it.")
	@ApiResponse(responseCode = "204", description = "Product archived")
	@ApiResponse(responseCode = "403", description = "Not an admin")
	@ApiResponse(responseCode = "404", description = "Product not found")
	@DeleteMapping("/{id}")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<Void> delete(@PathVariable Long id) {
		service.archive(id);
		return ResponseEntity.noContent().build();
	}

	private static String etag(VersionedProduct product) {
		return "\"" + product.version() + "\"";
	}

	private static long expectedVersion(String ifMatch) {
		if (ifMatch == null || ifMatch.isBlank()) {
			throw new ErrorResponseException(HttpStatus.PRECONDITION_REQUIRED,
					ProblemDetail.forStatusAndDetail(HttpStatus.PRECONDITION_REQUIRED,
							"If-Match header with the product ETag is required"),
					null);
		}
		String tag = ifMatch.strip();
		if (tag.startsWith("W/")) {
			tag = tag.substring(2);
		}
		if (tag.length() < 2 || !tag.startsWith("\"") || !tag.endsWith("\"")) {
			throw new PreconditionFailedException("If-Match does not match the current product version");
		}
		try {
			return Long.parseLong(tag.substring(1, tag.length() - 1));
		}
		catch (NumberFormatException ex) {
			throw new PreconditionFailedException("If-Match does not match the current product version");
		}
	}

}
