package io.github.sasanktadepalli.ecommerce.users.user;

import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

@Service
public class UserService {
    private final UserRepository userRepository;
    private final Clock clock;

    public UserService(UserRepository userRepository, Clock clock) {
        this.userRepository = userRepository;
        this.clock = clock;
    }

    public User create(CreateUserRequest createUserRequest) {
        User user = new User(
                UUID.randomUUID(),
                createUserRequest.email(),
                createUserRequest.fullName(),
                Instant.now(clock)
        );

        return userRepository.save(user);
    }

    public User getById(UUID id) {
        return userRepository.findById(id).orElseThrow(() -> new UserNotFoundException(id));
    }
}
