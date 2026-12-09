package io.github.sasanktadepalli.ecommerce.users.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import jakarta.validation.constraints.NotBlank;

@Validated
@ConfigurationProperties(prefix = "users.db")
public record UsersDbProperties(@NotBlank String password) {}
