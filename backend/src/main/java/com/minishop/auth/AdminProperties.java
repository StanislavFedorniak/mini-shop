package com.minishop.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;

@Validated
@ConfigurationProperties("app.admin")
public record AdminProperties(@NotBlank String email, @NotBlank String password) {
}
