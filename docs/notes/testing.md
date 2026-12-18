# Testing

## The tools (from the Spring Boot test starters)
| Tool | Role | Jest equivalent |
|---|---|---|
| **JUnit 5 (Jupiter)** | Test runner: `@Test` marks a test method | `test()` |
| **AssertJ** | Fluent assertions: `assertThat(actual).isEqualTo(expected)` | `expect(actual).toEqual(expected)` |
| **Mockito** | Mocks: fake dependencies programmed per test | `jest.fn()` / `jest.mock()` |

## How a test runs
A test is **code that runs your code and checks the result**: the curl-and-look you'd do by hand, with the "look" written as code.
1. `./gradlew test` compiles `src/main`, then `src/test`. Test code is never part of the deployed app.
2. JUnit scans the test classes for `@Test` methods.
3. For **each** method it creates a **new instance** of the class (so tests can't affect each other), calls the method and records the result:
   - the method returns normally → ✅ pass
   - it throws anything → ❌ (a failed assertion is reported as a *failure*, any other exception as an *error*)

**An assertion is just "throw if this isn't true"**, with a helpful message. A test with no assertions (`contextLoads`) passes if nothing throws.

**Reading a failure:** look at the expected vs actual lines, the `at …Test.java:<line>` that points at the failing assertion, and, for an unexpected exception, the first stack frames in **your** code. Skip the framework frames.

**Test doubles** replace a dependency with one the test controls, so the expected result is known:
- **Stub/fake:** fixed answers (`Clock.fixed`).
- **Mock:** programmed in the test, and can be asked afterwards how it was called (Mockito).

## A plain unit test: no Spring needed
Because `InfoService` uses constructor injection, a test builds it with `new`: no Spring context, no database, no Tomcat. It runs in milliseconds.
```java
package io.github.sasanktadepalli.ecommerce.users.info;   // same package as the class under test

import static org.assertj.core.api.Assertions.assertThat;

class InfoServiceTest {

    @Test
    void currentInfoReturnsServiceNameAndClockTime() {
        // Arrange: a clock frozen at a known instant
        Instant fixedInstant = Instant.parse("2026-12-02T10:00:00Z");
        Clock fixedClock = Clock.fixed(fixedInstant, ZoneOffset.UTC);
        InfoService service = new InfoService(fixedClock, "users-service");

        // Act
        InfoResponse response = service.currentInfo();

        // Assert
        assertThat(response).isEqualTo(new InfoResponse("users-service", fixedInstant));
    }
}
```
- Tests live in `src/test/java`, in the **same package** as the class they test.
- JUnit 5 test classes and methods **don't need `public`**, so the convention is to leave it off.
- **Arrange / Act / Assert** keeps each test readable.
- Name tests after the **behavior** (`currentInfoReturnsServiceNameAndClockTime`), so a failure explains itself.
- Comparing the whole record works because **records generate value-based `equals()`**.

## Controlling time
`Instant.now()` changes every millisecond, so its result can't be asserted exactly. Inject a `Clock` and call `Instant.now(clock)`:
- Production: a `Clock.systemUTC()` bean.
- Tests: `Clock.fixed(instant, ZoneOffset.UTC)` always returns the same instant.

Node equivalent: `jest.useFakeTimers().setSystemTime(...)`, but Java passes the fake in instead of patching a global.

## Running tests
```bash
./gradlew :services:users-service:test --tests '*InfoServiceTest'   # one test class
./gradlew :services:users-service:test                               # everything
```
- Gradle prints almost nothing on success. Details: `services/users-service/build/reports/tests/test/index.html`.
- Tests that start the whole app (`contextLoads`, integration tests) need **Docker running**: they start their own Postgres with Testcontainers. They don't need `make up` or `.env`.

## See it fail first
Break the **code** on purpose (e.g. return `"oops"`), run the test, read the failure, then undo. Breaking the code is better than changing the expected value, because it proves the test notices a real bug. **A test you've never seen fail proves nothing.**

## Kinds of tests
| Kind | Starts | Speed | Use for | Week |
|---|---|---|---|---|
| Plain unit test | Nothing, just `new` | ms | Logic in one class | 1 |
| Slice test (`@WebMvcTest`) | Only the web layer; services are mocks | ~1 s | The HTTP contract: URLs, status codes, headers, JSON, validation, error responses | 2 |
| Integration test (`@SpringBootTest` + Testcontainers) | The whole app + a real Postgres in Docker | seconds | Wiring, config, SQL, transactions | 3 |

**Test pyramid:** many unit tests, a focused set of slice tests, a few integration tests for critical paths.

## Service unit tests with a mocked repository
No Spring, no database: Mockito creates the repository, and the test builds the service with `new`.
```java
@ExtendWith(MockitoExtension.class)            // turns on @Mock
class UserServiceTest {
    @Mock private UserRepository userRepository;
    private UserService userService;

    @BeforeEach                                // runs before every test
    void setUp() {
        userService = new UserService(userRepository,
                Clock.fixed(Instant.parse("2026-12-02T10:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void create_uppercaseEmailWithSpaces_savesNormalizedEmail() {
        given(userRepository.saveAndFlush(any())).willAnswer(returnsFirstArg());   // echo back what was saved
        User user = userService.create(new CreateUserRequest("  Ada@Example.com ", "Ada Lovelace"));
        assertThat(user.getEmail()).isEqualTo("ada@example.com");
    }

    @Test
    void create_duplicateEmail_throwsEmailAlreadyUsedException() {
        var cause = new ConstraintViolationException("dup", new SQLException(), "users_email_key");
        given(userRepository.saveAndFlush(any())).willThrow(new DataIntegrityViolationException("dup", cause));
        assertThatThrownBy(() -> userService.create(new CreateUserRequest("ada@example.com", "Ada")))
                .isInstanceOf(EmailAlreadyUsedException.class);
    }
}
```
- `returnsFirstArg()` (`org.mockito.AdditionalAnswers`) returns the argument, so you can inspect what the service tried to save.
- `willThrow(...)` makes the mock fail exactly as the real dependency would.
- `assertThatThrownBy(() -> …)` checks an exception; `.isSameAs(original)` proves it was rethrown unchanged.
- **Write expected values literally** (`"ada@example.com"`). Computing them with the same code as production means a bug is on both sides and the test still passes.
- **Test the "other" branch too:** a different constraint must *not* become the domain error.
- **Is a check really tested?** Remove or break it, run the tests, and see whether one fails. (Tools automate this as *mutation testing*.)
- **Copy setup, not assertions:** `shouldHaveNoInteractions()` fits a 400 that stops before the service, not a 409 that the service itself reports.

## Controller slice tests (`@WebMvcTest`)
```java
@WebMvcTest(UserController.class)        // only this controller + MVC, advice, Jackson, validation
class UserControllerTest {

    @Autowired MockMvcTester mvc;        // fake HTTP client: in memory, no port (like supertest(app))
    @MockitoBean UserService userService; // the controller's dependency, replaced by a mock

    @Test
    void getById_unknownUser_returns404ProblemDetail() {
        UUID id = UUID.randomUUID();
        given(userService.getById(id)).willThrow(new UserNotFoundException(id));      // arrange

        assertThat(mvc.get().uri("/api/v1/users/{id}", id))                             // act
                .hasStatus(HttpStatus.NOT_FOUND)                                         // assert
                .hasContentType(MediaType.APPLICATION_PROBLEM_JSON)
                .bodyJson().extractingPath("$.detail").asString().contains(id.toString());
    }
}
```
Boot 4 imports: `org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest`, `org.springframework.test.context.bean.override.mockito.MockitoBean` (replaces the removed `@MockBean`), `org.springframework.test.web.servlet.assertj.MockMvcTester`, and `given`/`then` from `org.mockito.BDDMockito`.

- **Field injection is fine in tests.** JUnit creates test classes and nothing depends on them, so constructor injection's benefits don't apply. `@MockitoBean` only works on fields. Constructor injection stays the rule for beans.
- **Runs without `.env` or Postgres:** the slice has no `DataSource`.
- **An unprogrammed mock returns `null`** (or 0/false), which usually surfaces as a `NullPointerException` and a 500.
- **`any()` matches anything, including `null`.** Use it only when the argument doesn't matter. When passing the argument *is* the behaviour, match the exact value (records compare by value): `given(userService.create(new CreateUserRequest("ada@example.com", "Ada Lovelace")))`.
- **POST bodies as text blocks:** `"""` … `"""`, no escaped quotes. Send with `.contentType(MediaType.APPLICATION_JSON).content(json)`.
- **Headers:** `.hasHeader(HttpHeaders.LOCATION, "http://localhost/api/v1/users/" + id)`. `MockMvcTester` pretends every request goes to `http://localhost`.
- **JsonPath:** `$` is the root of the JSON, so `$.errors[0].field` selects a nested value. Assert the content type **before** `.bodyJson()`.
- **Test side effects, not just the response:** `then(userService).shouldHaveNoInteractions()` proves an invalid request never reached the service, even if the 400 looks right.
- **Bean Validation treats `null` as valid** for every constraint except the `@Not…` ones, so a missing email produces exactly one error (`@NotBlank`). Don't rely on the order of `errors` when several fields fail.
- **Naming:** `method_situation_expectedResult`.
- **What a mocked controller test can't catch:** anything behind the mock: service logic, SQL, constraints, transactions, configuration, or a mock that behaves differently from the real service.

**Reading a `MockMvcTester` failure:** on failure it prints the full request and response (`MockHttpServletRequest` / `MockHttpServletResponse`), like `curl -i`. The `Mockito is currently self-attaching…` warning is harmless for now; it goes away when Mockito is loaded as a Java agent (a small build change, later).

## Integration tests with Testcontainers
Testcontainers starts a real Postgres in Docker from the test, on a random free port, and removes it afterwards. A helper container, **Ryuk**, cleans up even if the run crashes.

**Why a real database:** mocks only repeat assumptions (a renamed constraint would still "pass"), and H2 isn't Postgres (functions, `timestamptz`, error details differ). Every run also applies the Flyway migrations to an empty database. **Cost:** Docker is required (locally and in CI), and tests take seconds instead of milliseconds.

**Shared base class:**
```java
@SpringBootTest
public abstract class PostgresIntegrationTest {            // abstract: only extended, never run

    static final PostgreSQLContainer postgres =            // org.testcontainers.postgresql (Testcontainers 2)
            new PostgreSQLContainer("postgres:17-alpine");  // same image as docker-compose

    static {
        postgres.start();                                   // once per test run, shared by all subclasses
    }

    @DynamicPropertySource                                   // set properties once the port is known
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("users.db.password", postgres::getPassword);
    }
}
```
- Dependencies: `spring-boot-testcontainers` and `testcontainers-postgresql`, no versions (the Boot BOM manages them). `testcontainers-junit-jupiter` is only needed for the `@Testcontainers`/`@Container` annotations.
- **One container for all classes:** the `static` block runs once, and Spring caches the app context, so later test classes start almost instantly. `@Container` on a field would restart it per class.
- **`users.db.password`, not `spring.datasource.password`:** the custom `DataSourceConfig` takes the password from the validated record. For the same reason, Boot's `@ServiceConnection` shortcut isn't used here.

**Clean up shared data:**
```java
@AfterEach
void clearDatabase() {
    userRepository.deleteAll();
}
```
Without it, rows from one test break the next (the duplicate test failed when this was disabled). Avoid `@Transactional` test rollback here: the test would never commit, and some errors only appear at commit.

**Prove independence:** `make down`, then `./gradlew :services:users-service:test` with no `.env` loaded. Still green → the tests bring their own database.

## Postman collections (manual and smoke tests)
Collections live in [`docs/api/`](../api/), one per service. **Rule:** every endpoint change updates its collection (pass + fail cases), and it must run green. Java tests remain the real automated tests; Postman is for exploring, smoke-testing a running stack and demos.

**One saved request per test case,** named after the case and expected result (`Missing email → 400`), grouped in folders per endpoint. Each request checks its result in **Scripts → Post-response**:
```js
pm.test("status is 201", () => pm.response.to.have.status(201));
pm.environment.set("userId", pm.response.json().id);   // pass data to a later request
```
**Collection Runner** (⋯ → Run collection) runs every request top to bottom and reports each `pm.test`, so order matters (create before get).

### Variable scopes
| Scope | For | Example |
|---|---|---|
| **Environment** | Values that change per place the system runs | `usersHost` = `http://localhost:8080`; later a `Gateway` environment |
| **Collection** | Values belonging to one service | `usersApi` = `{{usersHost}}/api/v1` |
| Local (`pm.variables`) | One request run | `longName` in a pre-request script |

Precedence: local > data > environment > collection > global, so don't define the same name in two scopes by accident. Data created by tests (`userId`) goes in the **environment**, because it only exists in that environment's database.

⚠️ **Initial value vs current value:** the initial value is synced to Postman's cloud and exported; the current value stays on your machine. Tokens and passwords: current value only (type *secret*), never in an exported file.

**Data-driven runs** (one request + a CSV of inputs and expected statuses) cut duplication but are harder to read; separate requests are clearer at this size.

Gotchas from building the users collection:
- An empty body needs an explicit `Content-Type: application/json`, or Spring answers **415** instead of 400.
- Generate unique test data (`user-{{$guid}}@example.com`) so reruns don't collide with uniqueness rules later.
- Boundary tests come in pairs: 100 characters → 201, 101 → 400.
