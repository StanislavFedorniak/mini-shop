package com.minishop.common.error;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ErrorTestController {

	record Payload(@NotBlank String name, @Min(1) int quantity) {
	}

	@PostMapping("/test/validate")
	void validate(@Valid @RequestBody Payload payload) {
	}

	@GetMapping("/test/not-found")
	void notFound() {
		throw new NotFoundException("Product 42 not found");
	}

	@GetMapping("/test/conflict")
	void conflict() {
		throw new ConflictException("Insufficient stock");
	}

	@GetMapping("/test/boom")
	void boom() {
		throw new IllegalStateException("secret internal detail");
	}

	@GetMapping("/test/param")
	void param(@RequestParam int page) {
	}

}
