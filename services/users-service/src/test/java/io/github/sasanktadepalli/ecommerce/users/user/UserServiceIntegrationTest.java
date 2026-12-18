package io.github.sasanktadepalli.ecommerce.users.user;

import io.github.sasanktadepalli.ecommerce.users.PostgresIntegrationTest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UserServiceIntegrationTest extends PostgresIntegrationTest {

    @Autowired
    private UserService userService;

    @Autowired
    private UserRepository userRepository;

    @AfterEach
    void clearDatabase() {
        userRepository.deleteAll();
    }

    @Test
    void create_thenGetById_returnsNormalizedEmail() {
        // Arrange
        CreateUserRequest createUserRequest = new CreateUserRequest("   Ada@example.com   ", "Ada Test");
        String email = "ada@example.com";

        // Act
        User createdUser = userService.create(createUserRequest);
        User user = userService.getById(createdUser.getId());

        // Assert
        assertThat(user.getEmail()).isEqualTo(email);
        assertThat(user.getId().version()).isEqualTo(7);
    }

    @Test
    void create_duplicateEmail_throwsEmailAlreadyUsedException() {
        // Arrange
        userService.create(new CreateUserRequest("   Ada@example.com   ", "Ada Test"));
        CreateUserRequest duplicate = new CreateUserRequest("ADA@EXAMPLE.com", "Ada Test");

        // Act + Assert
        assertThatThrownBy(() -> userService.create(duplicate))
                .isInstanceOf(EmailAlreadyUsedException.class);
    }

    @Test
    void create_blankFullName_throwsDataIntegrityViolationException() {
        // Arrange
        CreateUserRequest createUserRequest = new CreateUserRequest("   Ada@example.com   ", "    ");

        // Act + Assert
        assertThatThrownBy(() -> userService.create(createUserRequest))
                .isInstanceOf(DataIntegrityViolationException.class)
                .isNotInstanceOf(EmailAlreadyUsedException.class);
    }
}
