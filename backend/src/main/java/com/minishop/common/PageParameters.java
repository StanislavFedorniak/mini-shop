package com.minishop.common;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Schema;

@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Parameter(name = "page", in = ParameterIn.QUERY, description = "Zero-based page index (0..N)",
		schema = @Schema(type = "integer", minimum = "0", defaultValue = "0"))
@Parameter(name = "size", in = ParameterIn.QUERY, description = "The size of the page to be returned",
		schema = @Schema(type = "integer", minimum = "1", maximum = "50", defaultValue = "20"))
public @interface PageParameters {
}
