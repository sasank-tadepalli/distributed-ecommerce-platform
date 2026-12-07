package io.github.sasanktadepalli.ecommerce.users.user;

import java.time.Instant;
import java.util.UUID;

public record User(UUID id, String email, String fullName, Instant createdAt) { }
