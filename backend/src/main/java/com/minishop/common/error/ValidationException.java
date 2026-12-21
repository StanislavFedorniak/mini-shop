package com.minishop.common.error;

import java.util.List;

public class ValidationException extends RuntimeException {

	private final List<FieldViolation> violations;

	public ValidationException(List<FieldViolation> violations) {
		super("Request validation failed");
		this.violations = List.copyOf(violations);
	}

	public ValidationException(String field, String message) {
		this(List.of(new FieldViolation(field, message)));
	}

	public List<FieldViolation> getViolations() {
		return violations;
	}

}
