# Testing

## The tools (from the Spring Boot test starters)
| Tool | Role | Jest equivalent |
|---|---|---|
| **JUnit 5 (Jupiter)** | Test runner: `@Test` marks a test method | `test()` |
| **AssertJ** | Fluent assertions: `assertThat(actual).isEqualTo(expected)` | `expect(actual).toEqual(expected)` |
| **Mockito** | Mocks (later) | `jest.fn()` |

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
- ⚠️ The generated `contextLoads` test starts the **whole app** (`@SpringBootTest`), so it needs Postgres running and `USERS_DB_PASSWORD` set. Fixed properly with Testcontainers in Week 3.

## See it fail first
Change the expected value on purpose, run it, and read the failure (AssertJ shows expected vs actual), then change it back. **A test you've never seen fail proves nothing.**

## Kinds of tests (coming later)
| Kind | Starts | Speed | Week |
|---|---|---|---|
| Plain unit test | Nothing, just `new` | ms | Now |
| Slice test (`@WebMvcTest`) | Only the web layer, to check URLs, status codes and JSON | ~1 s | 2 |
| Integration test (`@SpringBootTest` + Testcontainers) | The whole app + a real Postgres in Docker | seconds | 3 |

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
