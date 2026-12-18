package com.minishop.product;

import java.net.URI;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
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

import com.minishop.common.PageResponse;
import com.minishop.common.error.PreconditionFailedException;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/products")
public class ProductController {

	private final ProductService service;

	public ProductController(ProductService service) {
		this.service = service;
	}

	@GetMapping
	public PageResponse<ProductResponse> list(@RequestParam(required = false) String search,
			@PageableDefault(sort = "id", direction = Sort.Direction.ASC) Pageable pageable) {
		return service.list(search, pageable);
	}

	@GetMapping("/{id}")
	public ResponseEntity<ProductResponse> get(@PathVariable Long id) {
		VersionedProduct result = service.get(id);
		return ResponseEntity.ok().eTag(etag(result)).body(result.product());
	}

	@PostMapping
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<ProductResponse> create(@Valid @RequestBody ProductRequest request) {
		VersionedProduct result = service.create(request);
		URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
				.buildAndExpand(result.product().id()).toUri();
		return ResponseEntity.created(location).eTag(etag(result)).body(result.product());
	}

	@PutMapping("/{id}")
	@PreAuthorize("hasRole('ADMIN')")
	public ResponseEntity<ProductResponse> update(@PathVariable Long id,
			@RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
			@Valid @RequestBody ProductRequest request) {
		VersionedProduct result = service.update(id, expectedVersion(ifMatch), request);
		return ResponseEntity.ok().eTag(etag(result)).body(result.product());
	}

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
