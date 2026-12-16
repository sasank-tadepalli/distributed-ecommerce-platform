package io.github.sasanktadepalli.ecommerce.users.user;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.AdditionalAnswers.returnsFirstArg;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    private UserService userService;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-02T10:00:00Z"), ZoneOffset.UTC);
        userService = new UserService(userRepository, fixedClock);
    }

    @Test
    void create_uppercaseEmailWithSpaces_savesNormalizedEmail() {
        given(userRepository.saveAndFlush(any())).willAnswer(returnsFirstArg());

        User user = userService.create(new CreateUserRequest("  Ada@Example.com ", "Ada Lovelace"));

        assertThat(user.getEmail()).isEqualTo("ada@example.com");
    }

    @Test
    void create_duplicateEmail_throwsEmailAlreadyUsedException() {
        given(userRepository.saveAndFlush(any())).willThrow(violationOf("users_email_key"));

        assertThatThrownBy(() -> userService.create(new CreateUserRequest("ada@example.com", "Ada Lovelace")))
                .isInstanceOf(EmailAlreadyUsedException.class);
    }

    @Test
    void create_otherConstraintViolation_rethrowsOriginalException() {
        DataIntegrityViolationException original = violationOf("users_full_name_not_blank_chk");
        given(userRepository.saveAndFlush(any())).willThrow(original);

        assertThatThrownBy(() -> userService.create(new CreateUserRequest("ada@example.com", "Ada Lovelace")))
                .isSameAs(original);
    }

    private static DataIntegrityViolationException violationOf(String constraintName) {
        var cause = new ConstraintViolationException("violation", new SQLException(), constraintName);
        return new DataIntegrityViolationException("violation", cause);
    }
}
