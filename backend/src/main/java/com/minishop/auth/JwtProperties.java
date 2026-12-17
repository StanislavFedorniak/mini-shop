package com.minishop.auth;

import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Validated
@ConfigurationProperties("app.jwt")
public record JwtProperties(
		@NotBlank @Size(min = 32, message = "JWT secret must be at least 32 characters") String secret,
		@NotNull Duration accessTokenTtl) {
}
