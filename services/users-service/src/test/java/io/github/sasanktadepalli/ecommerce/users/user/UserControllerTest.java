package io.github.sasanktadepalli.ecommerce.users.user;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.assertj.MockMvcTester;

import java.time.Instant;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.assertj.core.api.Assertions.assertThat;

@WebMvcTest(UserController.class)
class UserControllerTest {

    @Autowired
    private MockMvcTester mvc;

    @MockitoBean
    private UserService userService;

    @Test
    void getById_existingUser_returns200WithUser() {
        // Arrange
        UUID id = UUID.randomUUID();
        User user = new User("ada@example.com", "Ada Lovelace",
                Instant.parse("2026-01-01T00:00:00Z"));
        ReflectionTestUtils.setField(user, "id", id);
        given(userService.getById(id)).willReturn(user);

        // Act + Assert
        assertThat(mvc.get().uri("/api/v1/users/{id}", id))
                .hasStatusOk()
                .bodyJson().extractingPath("$.email").isEqualTo("ada@example.com");
    }

    @Test
    void getById_nonExistingUser_returns404ProblemDetail() {
        // Arrange
        UUID id = UUID.randomUUID();
        given(userService.getById(id)).willThrow(new UserNotFoundException(id));

        // Act + Assert
        assertThat(mvc.get().uri("/api/v1/users/{id}", id))
                .hasStatus(HttpStatus.NOT_FOUND)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson().extractingPath("$.detail").asString().contains(id.toString());
    }

    @Test
    void create_validRequest_returns201WithLocation() {
        // Arrange
        UUID id = UUID.randomUUID();
        User user = new User("ada@example.com", "Ada Lovelace",
                Instant.parse("2026-01-01T00:00:00Z"));
        ReflectionTestUtils.setField(user, "id", id);
        CreateUserRequest request = new CreateUserRequest("ada@example.com", "Ada Lovelace");
        given(userService.create(request)).willReturn(user);
        String json = """
                {
                  "email": "ada@example.com",
                  "fullName": "Ada Lovelace"
                }
                """;

        // Act + Assert
        assertThat(mvc.post().uri("/api/v1/users")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json))
                .hasStatus(HttpStatus.CREATED)
                .hasHeader(HttpHeaders.LOCATION, "http://localhost/api/v1/users/" + id)
                .bodyJson().extractingPath("$.id").isEqualTo(id.toString());
    }

    @Test
    void create_missingEmail_returns400WithFieldError() {
        // Arrange
        String json = """
                {
                  "fullName": "Ada Lovelace"
                }
                """;

        // Act + Assert
        assertThat(
                mvc.post().uri("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .hasStatus(HttpStatus.BAD_REQUEST)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson().extractingPath("$.errors[0].field").isEqualTo("email");

        then(userService).shouldHaveNoInteractions();
    }

    @Test
    void create_duplicateEmail_returns409ProblemDetail() {
        // Arrange
        String json = """
                {
                  "fullName": "Ada Lovelace",
                  "email": "Ada@example.com"
                }
                """;
        given(userService.create(any()))
                .willThrow(new EmailAlreadyUsedException(new RuntimeException("duplicate")));

        // Act + Assert
        assertThat(
                mvc.post().uri("/api/v1/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .hasStatus(HttpStatus.CONFLICT)
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson().extractingPath("$.detail").isEqualTo("Email is already in use");
    }
}
