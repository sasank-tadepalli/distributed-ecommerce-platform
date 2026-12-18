# Notes

Concepts I've learned while building this project, organized by **topic** (not by day) so they work as a reference. Each note explains *why* something exists, not just how to use it, and includes the gotchas I hit.

The [journal](../distributed-ecommerce-journal.md) records *when* I learned things and what happened. These notes record *what* I learned, in full.

| Note | Covers | First learned |
|---|---|---|
| [dev-environment.md](dev-environment.md) | JDK/JRE/JVM, LTS releases, SDKMAN, shell startup files, `source`, pointing VS Code at a JDK | Week 1, Day 1 |
| [git.md](git.md) | `.gitignore` rules, commit messages, staging | Week 1, Day 1 |
| [architecture-docs.md](architecture-docs.md) | C4 model, Mermaid, ADRs | Week 1, Day 1 |
| [java.md](java.md) | Records, interfaces, generics, `Optional`, streams, equality, nested classes, immutability, money, access modifiers, imports, checked vs unchecked exceptions | Week 1, Day 2 |
| [docker.md](docker.md) | Images, containers, volumes, Compose, `.env`, healthchecks, init scripts | Week 1, Day 2 |
| [postgres.md](postgres.md) | Roles, ownership, least privilege, `PUBLIC` default privileges, reading ACLs, `psql` variables, schema design, `CHECK` constraints, `timestamptz`, UUID primary keys (v4 vs v7) | Week 1, Days 2–3 |
| [spring-boot.md](spring-boot.md) | Starters, auto-configuration, the BOM, reading startup failures, `application.yaml`, placeholders, where config lives, profiles, property precedence, validated configuration (`@ConfigurationProperties`), HikariCP, Actuator health, liveness vs readiness | Week 1, Day 5 |
| [spring-core.md](spring-core.md) | IoC/DI, component scanning, stereotypes, `@Bean`, constructor injection, stateless singletons, request lifecycle, layers, thread-safe shared state, when to use interfaces, not swallowing exceptions | Week 1, Day 6 |
| [rest-api.md](rest-api.md) | DTOs vs domain model, mass assignment, DTO naming and nesting, package layout, status codes, `ResponseEntity`, `Location`, Bean Validation, where validation belongs, error responses (`ProblemDetail`, `@RestControllerAdvice`, domain exceptions, what to log), modeling names | Week 2, Day 1 |
| [data-access.md](data-access.md) | DAO vs repository, JPA vs `JdbcTemplate`/`JdbcClient`, the hybrid choice, JPA vs Hibernate vs Spring Data JPA, writing an entity, constraint violations and duplicates, `save` vs `saveAndFlush` | Week 2, Day 1 |
| [flyway.md](flyway.md) | How Flyway works, migration rules, two people creating the same version, shared dev databases, expand and contract, what is safe to commit | Week 3, Day 2 |
| [testing.md](testing.md) | How a test runs, JUnit 5, AssertJ, test doubles, unit tests without Spring, controlling time with `Clock`, running tests, kinds of tests and the pyramid, service unit tests with a mocked repository, integration tests with Testcontainers, `@WebMvcTest` slices with Mockito and `MockMvcTester`, Postman collections and variable scopes | Week 1, Day 6 |
| [gradle.md](gradle.md) | Multi-project builds, phases, wrapper, toolchains + foojay, version catalog, `apply false`, `gradle.properties` | Week 1, Day 4 |
| [make.md](make.md) | Rules, `.PHONY`, `$$` escaping across layers, dry runs, confirmation guards | Week 1, Day 3 |

## How to add a note
- Add to the existing topic file if one fits. Start a new file only for a genuinely new area (e.g. `spring.md`, `jpa.md`, `kafka.md`).
- Structure each concept as: **what it is → why it exists → how it's used here → gotchas**.
- Put interview-worthy points in a **🎯 Interview** callout.
- Add new files to the table above.
