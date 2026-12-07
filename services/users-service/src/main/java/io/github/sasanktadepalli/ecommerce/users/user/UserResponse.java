package io.github.sasanktadepalli.ecommerce.users.user;

import java.time.Instant;
import java.util.UUID;

public record UserResponse(UUID id, String email, String fullName, Instant createdAt) {
    static UserResponse from(User user) {
        return new UserResponse(user.id(), user.email(), user.fullName(), user.createdAt());
    }
}
