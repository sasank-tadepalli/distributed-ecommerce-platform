# Project Journal: Distributed E-Commerce Platform

> **Purpose:** My learning log, interview prep notebook, and source for the weekly LinkedIn posts.
> **Plan:** [Roadmap](roadmap/learning-and-build-plan.md) · **Architecture:** [docs/architecture](architecture/)

## How to use this journal

Entries are written in a **teacher-review session**. When I say _"Let's journal"_, my mentor (Claude) asks me questions about the session. I answer in my own words, without looking anything up, and get corrected where I'm wrong. Then the **reviewed, corrected version** is written here. The learning happens in the Q&A; this journal keeps the correct reference.

| Section | Updated |
|---|---|
| **Session log** + **Interview question** | After every session |
| **Problems & solutions** | Whenever something broke (the best LinkedIn material) |
| **Decisions** | Whenever I chose between options (plus an ADR if it's significant) |
| **Glossary** | New concepts (full explanations live in [docs/notes](notes/)) |
| **Week summary**, **LinkedIn draft**, **milestone tracker** | Sundays |

---

## Project overview

| Field | Detail |
|---|---|
| Start date | 2026-11-15 |
| Target MVP date | ~2027-03-07 (16 weeks; expect it to slip a little, and that's fine) |
| Repo | [github.com/sasank-tadepalli/distributed-ecommerce-platform](https://github.com/sasank-tadepalli/distributed-ecommerce-platform) |
| Stack | Java 21, Spring Boot, Gradle (Kotlin DSL), PostgreSQL, Flyway, Redis, Kafka, Docker Compose, Testcontainers, Prometheus, Grafana, OpenTelemetry |
| Weekly time | ~6 h (weekdays 30–60 min, weekends 60–90 min) |

---

## Milestone tracker

| Phase | Weeks | Milestone | Status | Done on |
|---|---|---|---|---|
| 0 | 1 | Foundations: Java 21, repo skeleton, Gradle, Postgres in compose | ✅ Done | 2026-12-04 |
| 1 | 2–5 | Users & Auth service: REST, JPA, Flyway, JWT, RBAC, auditing, tests | ⬜ | |
| 2 | 6–8 | Products & Inventory: catalog, Redis cache, oversell protection | ⬜ | |
| 3 | 9–11 | Orders: cart, state machine, resilience, idempotency, outbox | ⬜ | |
| 4 | 12–13 | API Gateway + Kafka events + notification service | ⬜ | |
| 5 | 14–16 | CI, observability, load test → 🎯 **MVP** | ⬜ | |
| E1–E8 | after MVP | Payments, search, cloud, Kubernetes, more features | ⬜ | |

Status key: ⬜ Not started · 🟡 In progress · ✅ Done · 🔴 Blocked

---

## Session log

### Week 1: Foundations

| Day | Date | What I did | What I learned | Time |
|---|---|---|---|---|
| 1 | 2026-11-15 | Installed SDKMAN + Java 21 (fixed a missing `~/.zshrc` setup). Wrote `.gitignore`. Set up the monorepo skeleton (services, infra, docs). Wrote architecture docs as Mermaid diagrams (C4 model). Started this journal. First commit. | Companies use LTS Java versions only, which is why 21 and not 19. A command like `sdk` can be a shell function that only exists once a startup script has run. In `.gitignore`, the last matching rule wins, so `!.env.example` must come after `.env.*`. Git doesn't track empty folders. Good architecture docs answer one question per diagram. | 2.5 h |
| 2 | 2026-11-16 → 18 | Ran Postgres 17 in Docker Compose with a named volume, a healthcheck, and the port bound to `127.0.0.1`. Moved all credentials into a gitignored `.env`, with a committed `.env.example` template. Wrote an init script that creates one database per service, each owned by its own non-superuser role, reading passwords via `\getenv` so none are committed. Debugged a stale-volume crash and an env-var name mismatch. Dropped the dedicated Java refresher (Java is now taught when needed) and started `docs/notes/`. | A compose file is **declarative**: it describes desired state, and `up` only changes the difference. `.env` values reach the container in two steps: Compose substitutes `${VAR}` into the YAML, then `environment:` decides what exists inside the container. Init scripts and passwords are **bootstrap config**: they only apply on an empty volume. Volumes outlive compose files: same folder + same volume name = same data. Silent failures (`\getenv` on a missing variable) move the error away from its cause. | 2 h |
| 3 | 2026-11-21 → 24 | Wrote a Makefile as the project's task runner: self-documenting `help`, `up`/`down`/`ps`/`logs`, admin and per-service `psql` targets, a `reset` that only wipes data after an explicit `y`, and **`verify-isolation`**, a CI-ready check that every service role reaches only its own database. Tested the isolation claim, found it was false (`users_svc` could connect to `products_db`), and fixed it with `REVOKE ALL ON DATABASE … FROM PUBLIC`. Proved the check works by breaking isolation on purpose and watching it fail. Corrected the Week 5 audit plan to use separate migration and app roles. | Postgres grants `CONNECT` + `TEMPORARY` on every new database to `PUBLIC` (all roles) by default, and an empty ACL **hides** those defaults. Privileges live on the **object** (the database's ACL), not the role. Authentication (`pg_hba.conf`) and authorization (GRANT/REVOKE) are separate layers. In Make, a single `$` is expanded by Make before the shell runs, and `make -n` shows what the shell will really get. A test must check both directions, and you must see it fail before trusting it. | 1.5 h |
| 4 | 2026-11-24 (journaled 12-01 after the Thanksgiving break) | Made the repo root a Gradle multi-project build: `settings.gradle.kts` (project list + foojay toolchain resolver), a root `build.gradle.kts` that only declares plugins with `apply false`, a version catalog (`libs.versions.toml`) with Spring Boot 4.2.0, `gradle.properties` enabling build cache, parallel builds and configuration cache, a committed wrapper pinning Gradle 9.9.2, and a daemon JVM pin to Java 21. | Gradle builds run in three phases (initialization → configuration → execution), and nothing runs without a settings file. Pin every layer for reproducible builds: the wrapper pins Gradle, the daemon JVM file pins the JVM running Gradle, the toolchain pins the JDK compiling the code. `.properties` files have no inline comments. **The absence of an error isn't evidence of success**: look for positive proof, like "Reusing configuration cache". | 1.5 h |
| 5 | 2026-12-01 | Generated users-service (Spring Boot 4.2.0, Java 21) from start.spring.io and joined it to the root build as the first subproject, with every dependency in the version catalog (versions from the Spring Boot BOM). Configured the datasource from env vars: local defaults for the URL and username, **no default for the password**. Added `make run-users` (loads `.env`, runs `bootRun`). The service starts, connects to `users_db` over TCP with a password, and `/actuator/health` shows `db: UP`. Break-tested a missing password and a database outage. | **Auto-configuration** creates beans based on what's on the classpath and which properties are set. Read startup failures from the **innermost** bean in the chain. Spring Boot **silently ignores unknown properties** and leaves **unresolved placeholders as literal text**. A connection pool reuses expensive connections, and its size multiplies with every instance. **Misconfiguration should fail fast; an outage should degrade and self-heal.** Liveness ≠ readiness. | 1.5 h |
| 6 | 2026-12-02 (journaled 12-03) | Built the first REST endpoint in users-service: `GET /api/v1/info` returns the service name and server time as JSON. Controller → service → record DTO, with a `java.time.Clock` registered as a `@Bean` and injected through constructors. Ran two DI experiments (removed `@Service`; printed from a constructor). Wrote the first unit test, `InfoServiceTest`, with a fixed clock and no Spring. Fixed `make run-users`, which never exported the `.env` variables. Fixed the editor setup (wrong auto-import, VS Code without a JDK) and moved to IntelliJ. | **Dependency injection:** a class declares what it needs in its constructor, and the Spring container creates and wires the beans once at startup. A missing bean **fails startup**. Beans are **singletons shared by every request thread**, so they must be stateless. Inject hidden inputs like time (`Clock`) so tests are deterministic. Constructor injection lets a unit test build the class with `new`. A class's identity is its **fully qualified name**: check auto-imports. When the IDE and the build disagree, **trust the build**. | 1.5 h |
| 7 | 2026-12-04 | Wrote ADR-0001 (split by business capability, database per service, build order) and ADR-0002 (Java 21 Temurin + Gradle Kotlin DSL, every version pinned). Wrote the Week 1 summary and LinkedIn post #1. | A good ADR records the **forces**, honest alternatives (including when they'd be right) and **real downsides**. Only architecturally significant decisions get one. Be honest about context: microservices here are a learning choice; for a real early product I'd start with a **modular monolith**. A shared database between services is a **distributed monolith**. Splitting into services **creates** problems (partial failures, no cross-service transactions, duplicates), and most of this plan exists to solve them. | 1.5 h |

**Week summary:** The foundation is in place and verified. Postgres runs in Docker Compose with one isolated database and role per service, and isolation is proven by an automated test that checks both directions. A pinned Gradle multi-project build hosts users-service, which connects to its database, reports health, and serves its first endpoint (`GET /api/v1/info`) with a unit test. A Makefile runs everything, and two ADRs record the core decisions. The hardest part was learning Docker, Gradle and Make at once, and debugging their failures, most of which were **silent** (an ignored property, an unexported variable, a literal placeholder). Next: Week 2, Spring core + REST (controller → service → repository layers, DTOs, Bean Validation, global error handling with `ProblemDetail`, profiles, validated configuration).

### Week 2: Spring core + REST

| Day | Date | What I did | What I learned | Time |
|---|---|---|---|---|
| 1 | 2026-12-05 → 07 | Built the first real resource: `POST /api/v1/users` (201 + `Location` + body) and `GET /api/v1/users/{id}` (200 or 404), layered as controller → service → repository, with request/response DTO records and an in-memory, thread-safe repository behind a `UserRepository` interface. Review fixes: removed catch-all `try/catch` blocks, fixed a relative `Location` URL, tightened visibility. Re-planned: hybrid data access (JPA in users, `JdbcClient` in products/orders) and the `verify-isolation` rewrite moved to Week 5. | **Layers** keep business rules in one place and let storage change without touching the web layer. **DTOs** protect input (mass assignment) and output (leaks). **Interfaces only where a second implementation is real.** "Stateless beans" means no _per-request_ state; _shared_ state must be thread-safe. **Only catch exceptions you can handle**: checked exceptions tempt you into swallowing everything. | 1.5 h |
| 2 | 2026-12-08 | Recorded the hybrid data-access decision as [ADR-0003](adr/0003-hybrid-data-access.md) (Q&A). Added Bean Validation to `POST /api/v1/users`: `email` (not blank, email format, max 254) and `fullName` (not blank, max 100), enabled with `@Valid`. Tested with curl: 4 bad requests → 400, 1 good → 201. | **Annotations do nothing without `@Valid`**; with it, bad input is rejected before the controller method runs. `@NotNull` < `@NotEmpty` < `@NotBlank`. `@Size` is for length, `@Min`/`@Max` for numeric values. The default 400 body hides which field failed (a safe default); **the server knows, the client doesn't** until global error handling (Day 4). Validation accepts or rejects; normalization changes data and belongs in the service. | 1 h |
| 3 | 2026-12-08 → 09 | Added a `local` profile: health details are hidden by default and shown only locally (`make run-users` activates it). Made a missing `USERS_DB_PASSWORD` fail at startup with an error naming `users.db.password`: a validated `@ConfigurationProperties` record, and a `DataSource` bean built from it. Hit two gaps on the way (below). Added a Postman collection with pass/fail cases for every users-service endpoint, plus a standing rule to keep it current. Answered LinkedIn comments, which added three items to the plan (schema-level grants, per-service connection caps, a scheduled drift check). | **Profiles** layer environment-specific config over a base file; the base holds **safe defaults** (secure by default). **`@ConfigurationProperties` + `@Validated`** = typed, validated config. A validation gate only works if (1) a missing value actually fails the rule and (2) the gate runs **before** anything uses the value. Defining my own bean replaces the auto-configured one (`@ConditionalOnMissingBean`). | 2 h |
| 4 | 2026-12-12 → 13 | Added global error handling: a `GlobalExceptionHandler` (`@RestControllerAdvice` extending `ResponseEntityExceptionHandler`), so every error is an RFC 9457 problem detail (`application/problem+json`). A 400 now lists each failing field in an `errors` array, an unknown user id is a 404 via a new `UserNotFoundException`, and anything unexpected is a generic 500 with the stack trace logged only. Review fixes: an extra handler parameter that caused a 500, a record named `Error`, a 404 logged as an error. Verified every error type with curl and Newman (17 requests, 43 assertions). | **One place turns exceptions into responses**, so controllers only handle the happy path. Extending `ResponseEntityExceptionHandler` gives Spring's own errors (400, 405, 415) the same format for free. The **service throws domain exceptions** and knows nothing about HTTP. **4xx is the client's mistake, so don't log it as an error; 5xx is mine, so log it fully and tell the client nothing.** | 1.5 |
| 5 | 2026-12-13 | Learned testing from zero (what a test is, how JUnit runs it, Arrange/Act/Assert, test doubles), using `InfoServiceTest` and breaking it on purpose. Wrote `UserControllerTest`, my first Spring tests: a `@WebMvcTest` slice with a mocked `UserService` covering GET 200, GET unknown id → 404 problem detail, POST 201 with `Location`, and POST missing email → 400 naming the field with the service never called. Broke each test once to see it fail. Re-planned: Day 6 (week review + schema design) moves to Week 3; the diff review joins Day 7. | **A test passes if it doesn't throw**; an assertion is just "throw if this isn't true". Replace anything that changes between runs (time, a dependency) with something the test controls. A **slice test** loads only the web layer, so it's fast and needs no database. An unprogrammed mock returns `null`. **`any()` can hide bugs**: match the exact argument when passing it is the behaviour under test. Test what the code *did* (no side effects), not just what it answered. | 1.5 h |

**Week summary:** users-service has its first real API: create and get users through controller → service → repository layers, with request/response DTOs and data in memory, behind a repository interface that JPA replaces in Week 3. Input is validated at the edge (Bean Validation), and every error, mine or Spring's, comes back as one RFC 9457 problem detail: 400s name the failing field, an unknown user is a 404, and a 500 says nothing about internals while the log keeps the stack trace. Configuration is safe by default, with a `local` profile for dev conveniences, and a missing database password now stops startup with an error naming the property. I recorded the hybrid data-access decision (ADR-0003), wrote my first tests ever (four controller slice tests that run without a database), and built a Postman collection that Claude now keeps current. The best interview story is fail-fast config: "missing password" looked like "wrong password", and fixing it exposed two gaps, an unresolved placeholder passing as text and validation running after the connection pool had already connected. Some days had less focus than usual, so I shortened sessions and moved Day 6 (week review and schema design) to Week 3. What I'd change: write each feature's tests in the same session (a test would have caught the Day 4 handler bug immediately), and choose a smaller scope at the start of a low-energy day instead of stretching. Next: Week 3, a real database: schema design, Flyway, JPA and Testcontainers.

### Week 3: Database design + JPA + Flyway

| Day | Date | What I did | What I learned | Time |
|---|---|---|---|---|
| 1 | 2026-12-14 | Designed the `users` table on paper before writing any SQL: [users-db.md](db/users-db.md). Four columns for now (`id`, `email`, `full_name`, `created_at`); everything else arrives in a later migration with the feature that fills it. Application-generated UUIDv7 ids. Named constraints: unique email, `CHECK` that the email is lowercase, `CHECK` that the name isn't blank, `varchar` limits matching the API. Documented which layer enforces which rule for each way data can arrive. | **The database enforces invariants for every writer**, including scripts and bugs; the API validates input formats. Normalize in the service, then make the database **reject** un-normalized data so a bug fails loudly. A `CHECK` sees only its own row and passes on `NULL`, so it needs `NOT NULL` beside it. Design for today: Flyway makes adding columns cheap. UUIDv7 = time prefix + random bits: no coordination needed, effectively no clashes, index-friendly. | 40 min |
| 2 | 2026-12-15 | Turned the design into a real table: `V1__create_users.sql`, applied by Flyway when users-service starts. Review confirmed the table matches [users-db.md](db/users-db.md), and four bad rows (duplicate email, uppercase email, blank name, `NULL` email) were each rejected by the expected rule. The API still uses the in-memory repository. Worked through how migrations behave in a team: public schemas, two people both creating V6, and a shared dev database. | Flyway records each applied version with a **checksum** in `flyway_schema_history` and runs only new files. **Never edit an applied migration:** databases that already ran it won't rerun it, so environments drift apart; the checksum is the alarm. **The schema isn't a secret; credentials and data are.** Unmerged migrations run only on a local database. Production changes go in small steps that work with both the old and new app version (**expand and contract**). | 1 h |
| 3 | 2026-12-15 | Replaced the in-memory repository with JPA, so users survive a restart. `User` changed from a record to an `@Entity`, `UserRepository` now extends `JpaRepository`, and Hibernate generates the UUIDv7 ids. The API didn't change: the Postman collection passed without edits (17 requests, 43 assertions), and the controller and response needed only accessor renames. Known gap for Day 4: a duplicate or uppercase email is rejected by the database but returns a 500. | **JPA** is the standard, **Hibernate** does the work, **Spring Data JPA** writes the repository. An entity can't be a record, because Hibernate creates an empty object and then fills in its fields. A `protected` empty constructor is for Hibernate; the `public` one is for my code. Layers paid off: the storage changed and the API didn't. | 30–35 min |
| 4 | 2026-12-16 → 18 | Fixed the two 500s left by Day 3. `UserService` trims and lowercases emails (`Locale.ROOT`) and saves with `saveAndFlush`; a violation of `users_email_key` becomes `EmailAlreadyUsedException`, returned as a **409** problem detail, while any other broken rule is rethrown. Wrote my first service unit tests (a mocked repository, no Spring) and a controller test for the 409. Claude added uppercase and duplicate cases to Postman (19 requests, 48 assertions). | **Let the database decide:** check-then-save is a race; the `UNIQUE` constraint is the only safe check. Check the **constraint name**, since other rules break too. Hibernate sends SQL at **flush**, so `saveAndFlush` keeps the error inside my `try` even within a transaction. A test whose expected value is computed with the same code proves nothing. Removing a check and rerunning the tests shows whether they'd notice. | 1.5 h |
| 5 | 2026-12-18 | Added Testcontainers: tests start their own Postgres 17 container, Flyway migrates it, and `@DynamicPropertySource` points the app at it. A shared base class (`PostgresIntegrationTest`) starts one container for all integration tests. `contextLoads` uses it, and `UserServiceIntegrationTest` proves normalization, the real `users_email_key` duplicate and the other-violation branch against the real database. With my own database stopped and no `.env`, all 13 tests pass. | **Mocks repeat my assumptions; a real database checks them.** H2 isn't Postgres, so it can't prove Postgres behaviour. Every test run also migrates an empty database, catching broken migrations early. Shared state needs cleanup: without `@AfterEach`, the duplicate test failed because of a leftover row. Cost: Docker everywhere and slower tests, so keep most tests as fast unit tests. | 1 h |

**Week summary:** _(end of the week)_

<!-- Copy this block for each new week:

### Week N: <Phase / topic>

| Day | Date | What I did | What I learned | Time |
|---|---|---|---|---|
| 1 | | | | |

**Week summary:**
-->

---

## Interview questions

One question per session, answered out loud first, corrected, then recorded here in its reviewed form.

### Day 1: Why does each microservice get its own database, and what do you give up by doing that?

_Why:_ If services shared one database, they would be coupled through the schema. Renaming a column in `users` could break orders-service without anyone noticing until production. With a database per service, each team can change its schema, pick its own storage, and scale or deploy independently. Other services can only get the data through the owning service's API or events. That API becomes a contract, and the internals stay private.

_What I give up:_

1. **No cross-service joins.** "Orders with the customer's name" needs an API call, or a copy of the name kept in orders (which is why order lines store a snapshot of the product name and price).
2. **No single ACID transaction across services.** Placing an order touches orders and inventory, so I need patterns like the outbox and sagas instead of one `BEGIN … COMMIT`.
3. **Eventual consistency.** Copies of data in other services can be briefly out of date.
4. **More to operate:** more databases to back up, migrate and monitor.

_In this project:_ one Postgres server with three databases, and each service gets its own DB user, so one service _can't_ read another's tables even by accident.

_Follow-up an interviewer might ask:_ "Isn't one Postgres server with 3 databases still a shared database?" → It's a shared **server**, not a shared **schema**. That's fine for local dev and small scale. The isolation is logical (separate databases and users). In production, each database could move to its own server without code changes.

### Day 2: What's the difference between a Docker image, a container and a volume? What happens to your database data after `docker compose down` vs `docker compose down -v`?

_Answer:_

- An **image** is a read-only, versioned template (OS + binaries + config), like a published npm package pinned to a version. **One image can start many containers.**
- A **container** is a running (or stopped) instance of an image. It gets its own thin **writable layer**, and anything written there is **lost when the container is removed**. Containers are meant to be disposable.
- A **volume** is storage managed by Docker that lives **outside** any container's lifecycle. Pointing Postgres's data directory (`/var/lib/postgresql/data`) at a volume is what lets the database survive container restarts and re-creation.

`docker compose down` removes containers and networks but **keeps volumes**. On the next `up`, the same volume is mounted and all the data is still there. `docker compose down -v` also **deletes the volumes**. The next `up` starts from an empty volume, so init scripts run again, and the old data is gone for good.

_In this project:_ the named volume `postgres_data` (created as `distributed-ecommerce-platform_postgres_data`) holds all three service databases. I use `down -v` deliberately, only when I want init to run again. It also explains a bug I hit: a volume left over from an old setup was silently reused (see Problems).

_Follow-up an interviewer might ask:_ "If containers are disposable, how do you run a database in production?" → Data must live in persistent storage outside the container: a volume backed by a cloud disk (e.g. an AWS EBS volume in Kubernetes via a StatefulSet and a PersistentVolumeClaim), or more commonly a **managed database** (RDS, Cloud SQL) so the provider handles storage, backups and failover.

### Day 3: You've given each microservice its own database user. Is that enough to isolate them? What else could still leak, and how would you prove the isolation actually works?

_Answer:_ **No. Separate users are necessary but not sufficient**, because isolation depends just as much on what the **defaults** already grant:

1. **Default privileges.** Postgres grants `CONNECT` and `TEMPORARY` on every new database to `PUBLIC` (every role). With only separate users and databases, `users_svc` could still connect to `products_db`. The fix is `REVOKE ALL ON DATABASE … FROM PUBLIC`, leaving only the owner.
2. **What still leaks on a shared server**, even after the revoke:
   - catalog metadata visible to any connected role (table and column names)
   - shared resources: connection slots (`max_connections`), CPU, memory and disk. One misbehaving service can starve the others (the "noisy neighbor" problem). Stronger isolation means per-role connection limits, or separate servers/instances in production.
3. **Credentials.** Services must never use the superuser, which bypasses every check. Each service gets only its own credentials.
4. **Least privilege inside the database too.** The owner of a table always holds every privilege on it, so an "INSERT-only" rule (e.g. for an append-only audit log) needs a separate non-owner **app role**, with the **migration role** owning the tables.

_How to prove it:_ with an **automated negative test**, not a one-off manual check. My `make verify-isolation` connects as every service role to every database. Each role must reach its own database and be **refused** by the others. Checking both directions matters: a refusal-only check would also pass if Postgres were down. It runs without a terminal, so it can run in CI on every change. I also broke isolation on purpose (`GRANT CONNECT … TO users_svc`) to confirm the check fails.

_Follow-up an interviewer might ask:_ "Why not just use one database with a schema per service?" → It's possible (schema `USAGE`/`CREATE` grants work the same way), and cheaper. But separate databases make accidental cross-service queries and joins impossible, and they let each service be moved to its own server later without changing code. The trade-off is more connection pools and more things to back up.

### Day 4: Why do teams commit the Gradle wrapper instead of asking everyone to install the build tool? What risk does that introduce, and how do you mitigate it?

_Why:_ the wrapper (`gradlew` + `gradle/wrapper/`) pins the **exact Gradle version** in the repo. Anyone, including CI, runs `./gradlew build`, and the wrapper downloads and uses that version. Nothing needs installing except Java. That gives **reproducible builds** (no "works on my machine" from version drift), **zero setup** for new developers and CI runners, and **upgrades as a reviewed one-line commit** that everyone gets at once. The same idea exists in other ecosystems: `mvnw` for Maven, `packageManager` + corepack for Node.

_The risk:_ the wrapper includes a **committed binary**, `gradle-wrapper.jar`, that every developer and every CI job executes automatically, and it downloads Gradle from the URL in `gradle-wrapper.properties`. A tampered jar or a modified URL is a **supply-chain attack** that runs everywhere with nobody noticing.

_Mitigations:_

1. `distributionSha256Sum` in `gradle-wrapper.properties`: the wrapper verifies the downloaded Gradle against the official checksum and refuses to run a mismatch.
2. **Wrapper validation in CI** (`gradle/actions/wrapper-validation`): checks the committed jar against Gradle's published checksums. The checksum in (1) doesn't cover the jar itself.
3. Careful code review of any change under `gradle/wrapper/`.

_In this project:_ the wrapper pins Gradle 9.9.2, and the daemon JVM file plus toolchains pin Java 21. Wrapper validation is planned for CI in Week 14.

_Follow-up an interviewer might ask:_ "What's the difference between pinning Gradle and pinning dependencies?" → The wrapper pins the **build tool**. The version catalog pins **libraries and plugins**. Both are needed for a reproducible build. Many teams also add **dependency locking** or verification metadata, so even transitive dependencies can't change silently.

### Day 5: What is Spring Boot auto-configuration? When your app started, how did Spring know to create a database connection pool, without you writing any code for it?

_Answer:_ auto-configuration is Spring Boot's mechanism for creating and wiring beans automatically, based on **what's on the classpath**, **which properties are set**, and **which beans already exist**. Spring Boot ships many auto-configuration classes, and each one is **conditional**:

- `@ConditionalOnClass`: only applies if a certain class is on the classpath (e.g. a JDBC driver, HikariCP)
- `@ConditionalOnProperty`: only applies if a property is set (or has a certain value)
- `@ConditionalOnMissingBean`: only applies if **I haven't defined that bean myself**, so my own configuration always wins

_The concrete trace in users-service:_ the PostgreSQL driver and HikariCP were on the classpath (from the starters), and `spring.datasource.url` was set in `application.yaml`. So the DataSource auto-configuration created a **`HikariDataSource`** (a connection pool), and the driver was chosen from the URL prefix `jdbc:postgresql:`. Because a DataSource then existed, more conditions matched: **Flyway** auto-configured and ran migrations, **JPA/Hibernate** created an `EntityManagerFactory` (after Flyway), and **Actuator** added a `db` health check.

_How I'd debug it:_ run with `--debug` to print the **condition evaluation report**, which lists every auto-configuration and why it did or didn't apply. When a startup fails, the bean chain in the error (`entityManagerFactory → flyway → dataSource`) shows the same dependency order, and the innermost failure is the real cause.

_Follow-up an interviewer might ask:_ "How would you replace the auto-configured DataSource?" → Define my own `@Bean DataSource` (e.g. with custom pool settings or a routing DataSource). `@ConditionalOnMissingBean` makes Spring Boot **back off** and use mine. For small changes, set `spring.datasource.hikari.*` properties instead of replacing the bean.

### Day 6: Your Spring service is a singleton handling thousands of concurrent requests. A teammate adds a field `private Order currentOrder;` that each request sets and then reads. What goes wrong, how would you catch it, and how do you fix it?

_What goes wrong:_ a Spring bean is a **singleton** by default: **one instance** serves every request. Tomcat handles each request on its **own thread**, so many threads use that instance **at the same time**, and an instance field is **shared state**. Request A sets `currentOrder`, request B overwrites it, and A then reads **B's order**. That's a **race condition**, and here it's also a **security bug**: one user can see or act on another user's data.

_How to catch it:_ it's hard. A unit test runs on one thread, so it **passes**. The bug only appears under concurrent load, intermittently, and often only in production. So:

1. **Code review:** a mutable, non-`final` field in a `@Service`/`@RestController` is a red flag. Singleton fields should only hold **dependencies and config**, set once in the constructor.
2. **Concurrent tests or load tests** that send many overlapping requests with different data and check each response.
3. **Static analysis** rules that flag mutable fields in singleton beans.

_Fix:_ keep per-request data in **method parameters and local variables**. Each thread has its own stack, so they're never shared. Pass the order from method to method instead of storing it. If request-scoped state is truly needed, Spring has request-scoped beans, but plain parameters are almost always the right answer.

_In this project:_ `InfoService` holds only `final` fields (`Clock`, `serviceName`) set in the constructor. A `println` in its constructor printed **once, at startup**, no matter how many requests arrived, which shows the one shared instance directly.

_Follow-up an interviewer might ask:_ "Couldn't you just make the method `synchronized`?" → It would remove the race, but every request would wait in line for one lock, so the service would handle one request at a time. It hides a design mistake behind a throughput collapse. Stateless beans need no locking at all.

### Week 2, Day 1: Why shouldn't you use your JPA entity (or internal domain object) directly as the request and response body of a REST API?

_Answer:_ because the API is a **contract with clients**, and the entity is an **internal model of the database**. Using one for both causes four problems:

1. **Input: mass assignment.** If the request body binds to the entity, a client can set fields it should never control (`id`, `status`, `role`), and they get saved. A request DTO only _has_ the fields a client may set.
2. **Output: leaking internals.** Every field on the entity is serialized, including ones like `passwordHash` or internal flags. A response DTO reveals only what you choose.
3. **Coupling.** The API shape becomes the database schema, so renaming a column or splitting a table breaks clients. With DTOs, internals change freely behind a stable contract.
4. **JPA-specific surprises.** When Jackson walks an entity's relationships, it can trigger **lazy-loading exceptions**, extra queries (**N+1**), or **infinite recursion** on two-way relationships.

_In this project:_ `CreateUserRequest(email, fullName)` in, `UserResponse(id, email, fullName, createdAt)` out, and an internal `User`. I tested mass assignment: POSTing `"id": "000…"` was ignored, because the request has no `id` field and Spring Boot's Jackson ignores unknown fields, so the server generated its own ID. The mapping lives in `UserResponse.from(user)`.

_Follow-up an interviewer might ask:_ "Isn't mapping between DTOs and entities a lot of boilerplate?" → Some, but it's simple and explicit, and it's where API decisions are made deliberately. Records keep DTOs to one line each. Mapping libraries (MapStruct) exist for large models, but hand-written `from()` methods are clearer at this size.

### Week 2, Day 2: In a layered service, where should validation happen: the controller, the service, or the database? Why might you need it in more than one place?

_Answer:_ in all three, and each layer checks something **different**:

1. **Controller: shape.** Bean Validation checks the client's input (required fields, formats, lengths), so bad requests fail fast with a 400 before any work is done.
2. **Service: meaning.** Business rules that need state or context (e.g. "an order can't be cancelled after it ships"). The service doesn't assume its caller already validated input, because it may be called by a Kafka consumer or a scheduled job instead of the controller.
3. **Database: invariants.** `NOT NULL`, `UNIQUE`, `CHECK` and foreign keys. It's the only layer that's **safe under concurrency**.

Why the database is the real guarantee: a service-level "SELECT, then INSERT" uniqueness check is a **check-then-act race**. Two requests with the same email can both see "no user" and both insert. The service check still gives a friendly error in the common case; the `UNIQUE` constraint catches the race, and its violation is mapped to a **409 Conflict**.

_In this project:_ `@NotBlank @Email @Size(max = 254)` on `CreateUserRequest.email` with `@Valid` on the controller; a duplicate-email check in the service and a `UNIQUE` constraint (Week 3).

_Follow-up an interviewer might ask:_ "Isn't checking in three places duplication?" → Only if the _same_ rule is repeated. Cheap, stateless rules go at the edge; rules needing state go in the service; the database guards what must never be violated, even by a bug or a race. The same idea prevents overselling inventory in Week 7.

### Week 2, Day 3: Your service is deployed with a required config value missing. How do you make sure it fails immediately with a clear error, instead of starting up and failing later in a confusing way?

_Answer:_ validate configuration at startup, so a bad deploy never becomes a running service:

1. **Bind config into a typed, validated object:** a `@ConfigurationProperties` record with `@Validated` and constraints like `@NotBlank`. A violation stops startup with a report naming the property, its value, the file and line it came from, and the reason.
2. **No defaults for required values or secrets.** A default silently turns "missing" into "something". Watch for subtler versions too: Spring leaves an unresolved `${VAR}` as literal text, which passes `@NotBlank`, so the placeholder needs an _empty_ default (`${VAR:}`) for the rule to see "missing".
3. **The check must run before anything uses the value.** Make the consumer depend on the validated object (here, the `DataSource` bean takes it as a parameter); otherwise it can use the raw value first.
4. **Only misconfiguration fails fast.** A dependency that's temporarily down (the database) shouldn't stop startup or kill the app: stay up, report not-ready, and recover.

Why it matters: in a rolling deploy, a new version that fails at startup never receives traffic, and the old version keeps running. A version that starts and fails later takes traffic down with it.

_In this project:_ `UsersDbProperties(@NotBlank String password)` bound from `users.db.password: ${USERS_DB_PASSWORD:}`, and `DataSourceConfig` builds the pool from it. A missing password now fails with `Property: users.db.password, Value: "", Reason: must not be blank` instead of "password authentication failed".

_Follow-up an interviewer might ask:_ "What about values you can only check at runtime, like whether the database is reachable?" → Those aren't config errors. They go in readiness health checks: the instance stays up but gets no traffic until the dependency is back.

### Week 2, Day 4: How would you design error responses for a REST API? What should a 500 response contain, and what should it never contain?

_Answer:_ one consistent, machine-readable format for every error, produced in one place:

1. **A standard format.** RFC 9457 Problem Details (`application/problem+json`): `status`, `title`, `detail`, optionally `type` (a URI that identifies the kind of error) and `instance`, plus extension fields. Clients write one error parser instead of one per endpoint.
2. **The right status code.** 4xx means the client must change the request (400 invalid input, 404 not found, 409 conflict); 5xx means the server failed, and retrying might work.
3. **Actionable 4xx bodies.** A validation error names each failing field and why (`errors: [{field, message}]`), so the client can fix it without guessing.
4. **Centralized.** A `@RestControllerAdvice` maps exceptions to responses. Services throw domain exceptions (`UserNotFoundException`) and stay free of HTTP.

**A 500 contains** only a generic message, the status and, ideally, a correlation/trace id the client can quote to support. **It never contains** stack traces, exception messages, SQL, class names, file paths, or internal hostnames. They help attackers map the system and mean nothing to users. The full details go to the **server log** (`log.error` with the exception), where engineers can find them by the trace id.

_In this project:_ `GlobalExceptionHandler` returns `ProblemDetail` for validation errors (with `errors`), `UserNotFoundException` (404) and any other `Exception` (generic 500, logged). Spring's own errors (malformed JSON, wrong method, wrong content type) use the same format because the handler extends `ResponseEntityExceptionHandler`.

_Follow-up an interviewer might ask:_ "Should a 404 be logged?" → Not at error level. It's normal client behaviour, and alerting on it creates noise that hides real failures. Track 4xx rates as a metric instead; a sudden spike can signal a broken client or a probing attacker.

### Week 2, Day 5: What's the difference between a unit test, a slice test like `@WebMvcTest`, and a full `@SpringBootTest`? When would you use each, and what can a controller test with a mocked service not catch?

*Answer:* they differ in how much of the application is real:
1. **Unit test:** one class created with `new`, its dependencies replaced by test doubles, no Spring. Milliseconds. For logic: calculations, rules, state changes (`InfoServiceTest`).
2. **Slice test (`@WebMvcTest`):** Spring starts only the web layer (controllers, `@RestControllerAdvice`, JSON conversion, validation); services are mocks (`@MockitoBean`). About a second, no database. For the HTTP contract: URL mapping, status codes, headers, JSON shape, validation and error responses.
3. **Full test (`@SpringBootTest`):** the whole application with real beans and, with Testcontainers, a real database. Seconds. For wiring and integration: configuration, transactions, SQL, the full request path.

Use many unit tests, a focused set of slice tests per controller, and a few full tests for the critical paths (the test pyramid): fast tests give quick feedback, slow tests prove the parts work together.

**What a mocked controller test cannot catch:** anything behind the mock. The mock returns what I told it to, so the test can't find bugs in the real service logic, SQL or constraints (a duplicate email), transactions, configuration, or a wrong assumption about how the service behaves (if the real service returns `Optional` while my mock throws, both tests pass and production breaks). Those need unit tests of the service and integration tests.

*In this project:* `InfoServiceTest` (unit), `UserControllerTest` (four slice tests, no database), `UsersServiceApplicationTests.contextLoads` (full context; needs Postgres running today, Testcontainers from Week 3).

*Follow-up an interviewer might ask:* "Why not test everything with `@SpringBootTest`?" → It's slower, so the suite gets run less often, and failures are harder to locate because everything is real at once. A slice failure points straight at the web layer.

### Week 3, Day 1: Your users table needs a primary key: auto-increment `BIGINT` or `UUID`? What are the trade-offs, and why does the UUID version matter for the index?

*Answer:* it depends on the system; for a distributed system I'd choose UUIDv7.

**`BIGINT` (sequence):** 8 bytes, so smaller and faster indexes; readable when debugging; naturally ordered. But only the database can hand out the next number, so every ID needs a round trip to it, and IDs from different databases clash when data is merged. Sequential IDs are also **enumerable**: seeing `/users/1042` lets anyone try 1041 and 1043, and reveals roughly how many users exist.

**`UUID`:** 16 bytes, so bigger indexes. But **any instance can generate one without coordination**, before the row is written, which matters in a distributed system (an order's ID must exist before the insert so it can go into the outbox event in the same transaction). Collisions are not a practical concern: a v4 UUID has 122 random bits, a v7 has 74 random bits per millisecond. IDs are unguessable, but that's only an extra layer: authorization checks on every request are the real protection.

**Why the version matters:** a primary key is stored in a sorted B-tree. Random **v4** IDs insert at random positions, splitting pages and touching the whole index, so inserts slow down and caching suffers as the table grows. **v7** starts with a millisecond timestamp, so new IDs land at the end of the index like a sequence does. Trade-off: a v7 ID reveals roughly when the row was created.

*In this project:* `users.id` is a `uuid` primary key, generated by the application as UUIDv7 (Hibernate `@UuidGenerator(style = VERSION_7)`), because Postgres 17 can only generate v4 (`uuidv7()` arrives in Postgres 18).

*Follow-up an interviewer might ask:* "What if two instances generate the same UUID?" → The odds are effectively zero; the realistic cause is a badly seeded random generator (e.g. cloned VMs). Either way the `PRIMARY KEY` rejects the second insert instead of overwriting the first row.

### Week 3, Day 2: How do you manage database schema changes across environments, and why should you never edit a migration that has already been applied?

*Answer:* with versioned migrations (Flyway) kept in git next to the code. Each change is a numbered SQL file, and the **same files run in the same order everywhere**: laptop, CI, staging, production. Flyway records every applied version and its checksum in `flyway_schema_history`, runs only the new ones, and refuses to start if an applied file has changed.

**Why never edit an applied migration:** a database that already ran it won't run it again. New databases would get the edited version while existing ones keep the old one, so environments silently drift apart. The checksum exists to catch exactly that. To change something, add a new migration.

**Two branches both create V6:** git sees no conflict, because the filenames differ, but Flyway refuses to start with two files for one version. Whoever merges second renumbers to V7 and rebuilds their **local** database. Unmerged migrations should never run on a shared database. CI catches the clash by running all migrations on an empty database, using the merged code.

**In production,** old and new app versions run side by side during a deployment, so each change must work with both. A rename becomes: add the new column, write to both, copy old data, switch reads, drop the old column later (**expand and contract**).

*In this project:* `V1__create_users.sql` creates `users` when users-service starts; `ddl-auto: validate` means Hibernate only checks the schema and never changes it.

*Follow-up an interviewer might ask:* "Isn't it risky to commit your schema to a public repo?" → No. The structure isn't a secret. Security comes from credentials, network access and authorization, so a system should stay safe even if an attacker has read all its code. Passwords and real user data must never be in a migration.

### Week 3, Day 3: What's the difference between JPA, Hibernate and Spring Data JPA? What does an ORM give you, and what does it cost?

*Answer:* they are three layers:
1. **JPA** is the standard: annotations and interfaces (`@Entity`, `@Id`) that describe how a class maps to a table. It does nothing by itself.
2. **Hibernate** is the library that implements it: it generates the SQL, runs it, and turns the returned rows into objects.
3. **Spring Data JPA** sits on top and writes the repository implementation. I declare an interface extending `JpaRepository` and get `save`, `findById` and more.

**What an ORM gives:** I work with objects instead of writing SQL and row-mapping code for every simple operation.

**What it costs:** the SQL is hidden. It's harder to debug, especially with little JPA experience, and slow queries are easy to create without noticing. The classic case is **N+1**: loading 100 orders, then each order's items one by one, runs 101 queries. So log the SQL and check what actually runs.

**When I'd use it:** for mostly simple create/read/update work. For SQL-heavy parts such as locking and conditional updates, explicit SQL is clearer.

*In this project:* users-service uses Spring Data JPA; products and orders will use `JdbcClient` ([ADR-0003](adr/0003-hybrid-data-access.md)). Flyway owns the schema, and Hibernate only validates it.

*Follow-up an interviewer might ask:* "Why can't a JPA entity be a Java record?" → Hibernate creates an empty object and then fills in its fields. A record has no empty constructor, and its fields are final. Records still suit DTOs.

### Week 3, Day 4: Two requests sign up with the same email at the same moment. How do you make sure only one succeeds, and what does the other client see?

*Answer:* the database decides. A `UNIQUE` constraint on the email column guarantees only one insert succeeds, however the requests interleave.

**Why not check first:** "does this email exist?" followed by an insert is a **check-then-act race**. Both requests can see "no" and both insert. A pre-check can only give a friendlier error in the common case; the constraint is what's actually safe.

**What happens to the loser:** its insert fails. In Spring that surfaces as a `DataIntegrityViolationException` whose cause, Hibernate's `ConstraintViolationException`, names the broken constraint. The service checks that the name is `users_email_key` (other rules, like a blank name, aren't duplicates) and throws a domain exception, `EmailAlreadyUsedException`, which the error handler returns as **409 Conflict** with a problem detail. Any other violation is rethrown and stays a 500.

**Two details that matter:**
1. **Normalize first.** Emails are trimmed and lowercased before saving, so `Ada@X.com` and `ada@x.com` collide.
2. **Make the error happen where you catch it.** Hibernate sends SQL at flush or commit. With `save` inside a `@Transactional` method, the insert runs at commit, after the method returns, so the `catch` never fires. `saveAndFlush` sends it immediately.

*In this project:* `UserService.create`, tested with a mocked repository that throws exactly what the database would.

*Follow-up an interviewer might ask:* "Doesn't a 409 reveal that the email has an account?" → Yes, it allows **user enumeration**. Sign-up forms often accept that trade-off for usability, but login and password reset must give the same response whether or not the account exists.

### Week 3, Day 5: Why test against a real database with Testcontainers instead of mocks or an in-memory database like H2? What does it cost?

*Answer:* because the database is part of the behaviour I'm testing.

**Mocks only repeat my assumptions.** My unit test told the mocked repository to throw a violation of `users_email_key`. If a later migration renamed that constraint, the unit test would still pass and production would return 500s. Only a real database can prove the constraint, the SQL and the mapping actually match.

**H2 is a different database pretending to be Postgres.** Functions, types (`timestamptz`), constraint behaviour and error details differ, so a test can pass on H2 and fail in production. Testcontainers runs the same image as production, `postgres:17-alpine`.

**A bonus:** every run applies the Flyway migrations to an empty database, so a broken migration fails the tests instead of a deployment.

**The cost:**
- Docker is required, locally and in CI.
- Tests are slower: seconds to start a container, versus milliseconds for a mock.
- Tests share one database, so each must clean up after itself, or tests start depending on each other's leftovers.

So I keep many fast unit tests for logic and a few integration tests for what only the real database can prove (the test pyramid).

*In this project:* `PostgresIntegrationTest` starts one container for all integration tests; `UserServiceIntegrationTest` covers normalization, duplicates and other violations; `@AfterEach` deletes the rows. The whole suite needs no `.env` and no running database.

*Follow-up an interviewer might ask:* "Why not roll back each test with `@Transactional`?" → The test would never commit, and some errors only appear at commit. Deleting the rows after each test tests the real behaviour.

<!-- Template:
### Day N: <question>
*Answer:* (core claim → trade-offs → how it applies in this project)
*Follow-up an interviewer might ask:*
-->

---

## Problems & solutions

Every bug, confusing error and "why doesn't this work" moment goes here.

| Date | Problem | Root cause | Fix | Lesson |
|---|---|---|---|---|
| 2026-11-15 | `zsh: command not found: sdk` after installing SDKMAN | The installer didn't add its init lines to `~/.zshrc`, so new shells never loaded the `sdk` function | Added `SDKMAN_DIR` and `source …/sdkman-init.sh` to the end of `~/.zshrc` | `sdk` is a shell **function**, not a program on disk. It only exists if a startup script defines it. `source` runs a script inside the current shell; `./script` runs it in a separate one. |
| 2026-11-18 | Postgres 17 container crashed: _"database files are incompatible with server … initialized by PostgreSQL version 15"_, after logging _"Skipping initialization"_ | Compose names volumes `<folder>_<volume>`. An old compose file (deleted, never committed) used `postgres:15` with the same volume name `postgres_data` in the same folder, so the new file **reused** `distributed-ecommerce-platform_postgres_data`. Postgres saw existing data, skipped init, and refused to start because major versions change the on-disk format. | `docker compose down -v` (the old volume held no real data), then `up -d` | Deleting a compose file never deletes its volumes. Check `docker volume ls` when a fresh setup behaves like an old one. Major-version upgrades need `pg_upgrade` or dump/restore. |
| 2026-11-18 | Init script failed: `syntax error at or near ":"` at `CREATE ROLE users_svc LOGIN PASSWORD :'users_db_pwd'` | `environment:` had `USER_DB_PASSWORD` (missing `S`) on the left side, so the container never got `USERS_DB_PASSWORD`. `\getenv` **silently** did nothing, and `psql` left the unset `:'users_db_pwd'` as literal text, so the error surfaced in the SQL file, not the compose file. | Fixed the name, then `down -v` (a failed init leaves a half-initialized volume that skips init on every restart) and `up -d` | An env var's name must match in three places: `.env`, the left side of `environment:`, and `\getenv`. Silent failures move the error away from its cause, so trace back to where the input came from. Check what a container actually got: `docker compose run --rm postgres env \| cut -d= -f1` |
| 2026-11-21 | `make reset`: typing `n` (or anything except Enter) would have **deleted all data** | Two bugs. (1) I wrote the shell expression `${answer#[Nn]}` with a single `$`, so **Make** treated it as a Make variable named `answer#[Nn]` and replaced it with an empty string before the shell ran. The check became "is the answer non-empty?". (2) Even if escaped correctly, `${answer#[Nn]}` tests for a leading **n**, so the logic was inverted. | Rewrote it to default to "no": `[ "$$answer" = "y" ] \|\| { echo "Reset cancelled."; exit 1; }`, so only an explicit `y` proceeds | Every layer that uses `$` (Make, host shell, container shell) needs its own escaping. **Always dry-run with `make -n <target>`** before running anything destructive. Destructive confirmations should default to "no". |
| 2026-11-21 | `users_svc` could connect to `products_db` and `orders_db`, although each service had its own role and database | Every new Postgres database grants `CONNECT` + `TEMPORARY` to `PUBLIC` (all roles) by default. Privileges live on the **database's ACL**, and an **empty** ACL means "defaults apply", which `\l` doesn't display, so it looked fine. On Day 2 I'd only tested that each role could reach its **own** database. | `REVOKE ALL ON DATABASE <db> FROM PUBLIC;` for each database in the init script, then `make reset`. Added `make verify-isolation` to check all 9 role/database combinations. | Least privilege is about what the **defaults** already grant, not just what you grant. Test the **negative** case, and check both directions so the test can't pass when everything is down. |
| 2026-11-24 | `gradle wrapper` failed: _"Directory … does not contain a Gradle build"_ | Since Gradle 9, a directory must have a **settings file** before any task can run, including `wrapper`. Initialization (phase 1) reads `settings.gradle.kts`, and without it there's no build. | Wrote `settings.gradle.kts` first, then generated the wrapper. Did **not** run the suggested `gradle init` (it generates a sample project). | Read the `* What went wrong:` line. The `* Try:` suggestions are generic. |
| 2026-11-24 | `./gradlew javaToolchains` listed an invalid JDK failing with _"error 86: Bad CPU type in executable"_ | The obsolete **Java 8 browser plugin** (`/Library/Internet Plug-Ins/JavaAppletPlugin.plugin`) is an **x86_64 (Intel)** binary. This Mac is **Apple Silicon (aarch64)**, so macOS can't run it, but still reports it as a Java installation. | Harmless (Gradle skips it). Removing the plugin silences the warning and removes unmaintained software. | Exit code 86 = wrong CPU architecture. `javaToolchains` shows exactly which JDKs Gradle sees and where they came from. |
| 2026-11-24 | A suggested `gradle.properties` used comments at the end of lines (`org.gradle.caching=true  # note`) | In `.properties` files, `#` only starts a comment **at the beginning of a line**. The value would have been the whole string `true  # note`, not `true`, so each feature would have **silently stayed off**. | Moved every comment to its own line. Verified with two `./gradlew help` runs: the second printed **"Reusing configuration cache."** | Silent config: confirm the **effect**, not just the absence of errors. |
| 2026-12-01 | users-service failed to start: _"Failed to configure a DataSource … Failed to determine a suitable driver class"_ | The datasource URL said `jdbc:postgres://…`. Spring picks the JDBC driver **from the URL prefix**, and only `jdbc:postgresql:` maps to the Postgres driver. The log's bean chain (`entityManagerFactory → flyway → dataSource`) showed the DataSource as the **innermost** failure; JPA and Flyway only failed because of it. | Changed the URL to `jdbc:postgresql://localhost:5432/users_db` | Read the innermost failure in the bean chain. JDBC URLs use `postgresql`, unlike Node's `postgres://`. The "Action" suggestions in the failure box are generic. |
| 2026-12-01 | `show-details` for the health endpoint had no effect, and there was **no error** | Wrote `management.endpoints.health.show-details`. `endpoints` (plural) is the group for **all** endpoints; per-endpoint settings live under **`management.endpoint.health`** (singular). Spring Boot **silently ignores unknown properties**. | Moved it to `management.endpoint.health.show-details: always` (and dropped the nonexistent `enabled`). Verified by the `db` component appearing in `/actuator/health`. | Unknown Spring properties fail silently, so verify the effect. IntelliJ (Ultimate) highlights unknown properties. |
| 2026-12-01 | Break test: running without `USERS_DB_PASSWORD` failed with _"password authentication failed for user users_svc"_, which suggests a **wrong** password, not a **missing** one | Spring Boot leaves an **unresolved placeholder as literal text**, so it sent the string `${USERS_DB_PASSWORD}` as the password (the same pattern as `psql` leaving `:'var'` as literal text on Day 2) | Expected for the test. Planned **validated configuration** (`@ConfigurationProperties` + `@Validated` + `@NotBlank`) for Week 2, so the error names the missing variable. | It still **failed fast at startup** (good), but a misleading message costs debugging time. After a config change, "auth failed" may mean the variable never reached the process. |
| 2026-12-02 | `Clock.systemUTC()`: _"The method systemUTC() is undefined for the type Clock"_ | The IDE's auto-import picked `io.micrometer.core.instrument.Clock` (Micrometer's metrics clock), not `java.time.Clock`. Micrometer is on the classpath as a **transitive dependency** of the Actuator starter. Same simple name, completely different class. | `import java.time.Clock;` | A class's identity is its **fully qualified name**. Check auto-imports, especially for common names. Registered as a bean, the wrong `Clock` could even have replaced Micrometer's own (`@ConditionalOnMissingBean`). |
| 2026-12-02 | VS Code: _"The import java.time cannot be resolved"_, then the Java extension crashed on restart (_"AssertionFailedException: null argument"_). `./gradlew compileJava` succeeded. | (1) **GUI apps don't read `~/.zshrc`**, so VS Code never saw SDKMAN's JDK 21 and the project had no JDK at all. (2) The extension scanned every Java install and tried to run the old Intel-only Java 8 browser plugin, which failed with error 86 and crashed the language server. Found in the extension's log (`…/redhat.java/jdt_ws/.metadata/.log`). | Set `java.configuration.runtimes` to SDKMAN's `current` JDK in `.vscode/settings.json`, deleted the applet plugin with `sudo rm -rf`, cleaned the language server workspace. Moved to IntelliJ, which imports the Gradle toolchain directly. | **When the IDE and the build disagree, trust the build.** The Day 4 "harmless" plugin wasn't harmless to every tool. Read the tool's own log for the real cause. |
| 2026-12-02 | `make run-users`: _"password authentication failed for user users_svc"_ again, with a correct `.env` | A trailing `\` after the echo joined the two recipe lines into `echo "Running users service..." set -a; . ./.env; …`, so **`echo` printed `set -a`** instead of running it. The variables were sourced but **not exported**, so the Gradle and Java processes never got `USERS_DB_PASSWORD`, and Spring sent the literal placeholder. Clue: the first output line, `Running users service... set -a`. | Put the echo on its own recipe line (it needs nothing from the next line). Verified with `make -n run-users`. | `\` joins lines; `;` separates commands. **Read the first line of output, not just the error at the bottom.** Same symptom as Day 5's missing-password test, same cause: the variable never reached the process. |
| 2026-12-04 | A LinkedIn commenter asked whether every **new** service database starts locked down. Answering it exposed a gap: `make verify-isolation` would **not** catch a new database missing its `REVOKE` | The test loops over **hardcoded** role and database lists. A database added to the init script but not to the test is never checked, and the test still passes. Adding a service means updating two places, and nothing catches forgetting one. | **Planned for Week 5** (rescheduled from Week 2 on 2026-12-05: no new databases arrive before then, and the two-role change in Week 5 requires rewriting the test anyway): discover databases from `pg_database` instead of a hardcoded list, and add a SQL check that fails if `PUBLIC` still has privileges on any service database (an empty ACL counts). | **A test only protects what it knows about.** Derive a test's inputs from the real system, not from a list that has to be kept in sync by hand. Explaining your work publicly is a review: the question found a gap I'd missed. |
| 2026-12-07 | Code review: both controller methods wrapped everything in `try/catch (Exception e)` → `400 Bad Request` | `new URI(String)` throws a **checked** `URISyntaxException`, so the compiler forced handling it, and the catch-all spread to both methods. The result: every failure (my bugs, a future DB outage) would tell the client _they_ made a mistake, and the error would vanish with no log. | Removed both blocks. Built the URI without a checked exception. Errors now propagate, to be handled centrally by `@RestControllerAdvice` (Week 2, Day 4). | **Only catch what you can handle.** A client error is 4xx; a server failure is 5xx and must be logged. Spring already returns 400 for invalid path variables before the method runs. |
| 2026-12-07 | `Location` header pointed at the wrong URL: `/api/v1/api/v1/users/<id>` | `new URI("api/v1/users/" + id)` had **no leading slash**, so it's a _relative_ reference, and clients resolve it against the request URL `/api/v1/users` | `ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri()` → an absolute `http://localhost:8080/api/v1/users/<id>` | Check headers with `curl -i`, not just the body. Build URLs from the request instead of concatenating strings. |
| 2026-12-08 | `fullName` length limit didn't work as expected with `@Max(100)` | `@Max` checks a **numeric value**, not a length. On a `String`, Hibernate Validator tries to parse it as a number, so a normal name doesn't parse and is rejected. The compiler doesn't check which constraint fits which type, so there was no error until runtime. | `@Size(max = 100)` | `@Size` = length (strings, collections); `@Min`/`@Max` = numeric values. Constraint mistakes compile fine, so test each rule with a request that should pass **and** one that should fail. |
| 2026-12-08 | Break test: with `@NotBlank` on the password, a missing `USERS_DB_PASSWORD` still failed with _"password authentication failed"_ | `users.db.password: ${USERS_DB_PASSWORD}` had no default, so Spring left the placeholder as **literal text**: a 20-character string, which is not blank. The validation ran and passed. | Empty default: `${USERS_DB_PASSWORD:}`. Missing now becomes `""`, which `@NotBlank` rejects. | The same root cause as Week 1, Day 5. A rule only catches "missing" if missing actually looks like a violation. |
| 2026-12-08 | With the empty default, startup still reached Postgres first: _"no password was provided"_, and no validation error | Validation runs only when Spring **creates** the record. JPA's `entityManagerFactory` is created early (a `LoadTimeWeaverAware` bean) and pulls in Flyway, which pulls in the `DataSource`, which connects. Nothing depended on the record, so it was created later. | `DataSourceConfig`: my own `HikariDataSource` bean that takes `UsersDbProperties` as a parameter, so Spring must validate it first. My bean replaces the auto-configured one (`@ConditionalOnMissingBean`), and `@ConfigurationProperties("spring.datasource.hikari")` keeps the Hikari settings. Startup now fails with a box naming `users.db.password`. | **A validation gate only protects what passes through it.** Make the consumer depend on the validated object. Read the stack trace bottom-up to see the real creation order. |
| 2026-12-12 | Testing the catch-all handler: a request returned Spring Boot's **default** JSON 500 (`timestamp`, `path`), not my problem detail | The `@ExceptionHandler` method declared an `HttpHeaders` parameter. Spring can only pass handler methods certain argument types (the exception, the request, `WebRequest`, …), and `HttpHeaders` isn't one, so **calling the handler itself failed**. Spring then fell back to Boot's default error page. | Removed the parameter: the handler takes only the exception. | An error handler can fail too, and its fallback looks like "my handler was ignored". Check which arguments a framework method supports instead of copying an overridden method's signature. |
| 2026-12-12 | Code review: the field-error record was named `Error`, and the 404 handler called `log.error` | `java.lang.Error` is imported automatically in every file, so my record **shadowed** it inside its package: confusing to read, and a trap if code there ever needs the real `Error`. Logging every 404 as an error would fill the logs and alerts with normal client behaviour. | Renamed it `FieldViolation`. Removed the log call from the 404 handler; only the 500 handler logs. | Avoid names from `java.lang` (`Error`, `Exception`, `Record`, …). Log level = who must act: `error` for "an engineer must look", not for a client mistake. |
| 2026-12-13 | After deleting the `given(...)` line, the GET test failed with a **500**, and the log showed `NullPointerException: Cannot invoke "User.id()" because "user" is null` | A mock that hasn't been programmed returns a default for every method: `null` for objects. The controller passed `null` to `UserResponse.from`, which threw; my `GlobalExceptionHandler` turned it into the generic 500. | Put the `given(...)` line back (the deletion was an experiment). | Program every mock call the code path needs. In a long failure log, read three places: the `ERROR` line and the first stack frames in **my** code, the request/response dump, and the expected-vs-actual at the bottom. Bonus: it showed the 500 handler hides internals. |
| 2026-12-13 | Code review: the POST 201 test passed although the JSON sent `user@example.com` and the mock returned `ada@example.com` | The mock was programmed with `create(any())`, which matches anything, including `null`. The test couldn't tell whether the request body ever reached the service: `userService.create(null)` would also pass. | Programmed the mock with the exact `CreateUserRequest` (records compare by value) and made the JSON match. A wrong request now gets no match, `null`, and a failing 500. | A test can pass for the wrong reason. Use `any()` only when the argument doesn't matter to the behaviour under test. |
| 2026-12-13 | Running the whole suite: `contextLoads()` failed with *"Connection to localhost:5432 refused"* | `@SpringBootTest` starts the full app, which needs Postgres, and the containers weren't running. The four slice tests passed, because they don't touch the database. | `make up` before running the full suite. Testcontainers (Week 3) will start a database for the test automatically. | A test that depends on something outside the build fails for reasons unrelated to the code. Slices avoid that; integration tests should bring their own dependencies. |
| 2026-12-16 | The new 409 controller test failed with `NoInteractionsWanted`, pointing at `UserController.create` | I copied `then(userService).shouldHaveNoInteractions()` from the 400 test. There, validation stops the request before the service is called. Here the service **is** called: it's the part that reports the duplicate. | Deleted that line. | Copy a test's setup, but think about each assertion again: it encodes what *this* scenario should do. |
| 2026-12-18 | Review experiment: removing the `users_email_key` name check from `UserService` left every test passing | No test covered "some other rule broke". Without the check, a blank name would have been reported as "Email is already in use". | Added `create_otherConstraintViolation_rethrowsOriginalException`; with the check removed, it fails. | Tests prove only what they cover. Deleting or breaking a line on purpose shows whether the tests notice. |
| 2026-12-18 | Review experiment: disabling the `@AfterEach` cleanup in `UserServiceIntegrationTest` made the duplicate test fail | All integration tests share one database. The row from the first test (`ada@example.com`) was still there, so the duplicate test's first insert failed too. | Kept `userRepository.deleteAll()` in `@AfterEach`. | Tests that share state must clean it up, or they pass or fail depending on the order they run in. |
| | | | | |

---

## Decisions log

Significant decisions also get a full ADR in [docs/adr](adr/).

| Date | Decision | Why | Alternatives considered | ADR |
|---|---|---|---|---|
| 2026-11-15 | Build one service deeply first (users), then add the others | Learn Spring, JPA, security and testing before adding network complexity | All services in parallel; modular monolith first | [0001](adr/0001-split-into-services-with-database-per-service.md) |
| 2026-11-15 | Java 21 + Gradle (Kotlin DSL) | 21 is the most widely used LTS; Gradle is common at large tech companies | Java 25; Maven | [0002](adr/0002-java-21-and-gradle.md) |
| 2026-11-15 | Backend only, demoed through Swagger UI + Postman | Focus on backend skills; a frontend can be added later | React storefront from the start | |
| 2026-11-15 | Architecture diagrams in Mermaid, organized with the C4 model | Renders on GitHub, diffable, no extra tooling | Python `diagrams` library (PNG output) | |
| 2026-11-16 | Teach Java concepts just-in-time instead of dedicated refresher days | I already know basic Java; concepts stick better when the code needs them | Two days of standalone Java exercises | |
| 2026-11-17 | Keep concept notes by topic in `docs/notes/` | A reference organized by subject is easier to review than notes by day; the journal keeps the timeline | Notes only in the journal | |
| 2026-11-17 | `postgres:17-alpine`, pinned to the major version | Current stable major; patch updates are safe, major jumps need a planned upgrade; Alpine keeps the image small | `latest` (unpredictable), Postgres 15 | |
| 2026-11-17 | One database + one owning non-superuser role per service, passwords from `.env` via `\getenv` | Least privilege; no secrets in committed files | One shared admin user for all databases; passwords hardcoded in SQL | |
| 2026-11-21 | `REVOKE ALL` (not just `CONNECT`) on each database from `PUBLIC` | Removes CONNECT **and** TEMPORARY, so even an accidental later `GRANT CONNECT` wouldn't allow temp tables | `REVOKE CONNECT` only | |
| 2026-11-21 | Make as the task runner, with a self-documenting `help` as the default target | Installed everywhere, familiar to every engineer, `make` alone lists all commands | npm-style scripts (no Node in this repo), shell scripts in `scripts/` | |
| 2026-11-21 | `make verify-isolation`: an automated negative test, checking both directions, fail-fast | Turns the isolation claim into something anyone (and CI) can re-verify in one command | Manual `psql` checks; refusal-only checks (would pass if Postgres were down) | |
| 2026-11-23 | Two DB roles per service from Week 5: migration (owner, Flyway) + app (minimal grants) | An owner always holds every privilege on its tables, so `audit_log` can't be append-only for its owner | One owner role per service doing both | _to write in Week 5_ |
| 2026-11-24 | One Gradle multi-project build at the repo root; services join as subprojects | Shared versions (catalog), one command builds everything, one wrapper | A separate, independent build per service | |
| 2026-11-24 | Gradle 9.9.2 (latest stable), Spring Boot 4.2.0 | Newest stable, with no RC/milestone builds; versions checked against start.spring.io | Older Gradle 8.x | |
| 2026-11-24 | Pin every layer: wrapper (Gradle), daemon JVM file (JVM running Gradle), toolchain + foojay (JDK compiling code) | Reproducible builds on any machine, including CI | Relying on whatever is installed / `JAVA_HOME` | |
| 2026-11-24 | Declare plugins at the root with `apply false`; no `subprojects {}`. Convention plugins (`build-logic/`) from Week 6 | `subprojects {}` couples projects and breaks the configuration cache; convention plugins are the modern pattern | Shared config in the root via `allprojects {}` / `subprojects {}` | |
| 2026-11-24 | Enable build cache, parallel builds and configuration cache in `gradle.properties` | Faster builds once there are several services | Gradle defaults (all off) | |
| 2026-12-01 | Group/package `io.github.sasanktadepalli.ecommerce.users` | Reverse-domain convention; `io.github.<user>` is standard without an owned domain | `com.example`, `com.ecommerce` | |
| 2026-12-01 | Spring Boot dependencies in the version catalog **without versions** | The Spring Boot BOM supplies tested, compatible versions; upgrading Boot upgrades the set | Hard-coded strings in each build file; explicit versions | |
| 2026-12-01 | Config from env vars: defaults for non-secrets, **no default for secrets** | Same build runs anywhere (Twelve-Factor); a missing secret fails at startup instead of using a fallback | `.env` loaded by the app; secrets with defaults | |
| 2026-12-01 | `ddl-auto: validate`, `open-in-view: false` | Flyway owns the schema, and Hibernate only checks it; avoid the open-in-view performance trap | `ddl-auto: update` (silently alters tables) | |
| 2026-12-01 | Start with only the needed starters (web, JPA, Flyway, validation, actuator, Postgres); no Security/Lombok/Testcontainers yet | Add each dependency when its feature is built, so every one is understood | Adding everything up front | |
| 2026-12-02 | Constructor injection everywhere, with `final` fields | Dependencies are explicit and immutable, a missing one fails at startup, and unit tests can use `new` without Spring | Field injection (`@Autowired` on fields) | |
| 2026-12-02 | Package by feature (`users/info/`, `users/config/`) | A feature lives in one folder, grouped by what it does, so it's easy to find, change or delete; it also allows hiding internals with package-private classes later | Package by layer (`controller/`, `service/`, `dto/`) | |
| 2026-12-02 | Version the API in the path: `/api/v1/...` | A breaking change becomes `/v2` while existing clients keep working; easy to route at the gateway later | Header or media-type versioning; no versioning | |
| 2026-12-02 | Inject a `java.time.Clock` bean instead of calling `Instant.now()` | Time becomes controllable in tests (`Clock.fixed`), so assertions are exact | `Instant.now()` directly; mocking static methods | |
| 2026-12-02 | Response DTOs as `public` records | Immutable, value-based `equals`, serialized by Jackson; public because public methods return them (they're the API contract) | Mutable classes with getters/setters; package-private records | |
| 2026-12-02 | IntelliJ IDEA as the main editor | Imports Gradle builds (including toolchains) through Gradle itself, so editor setup problems are rare; the standard for Spring work | VS Code with the Java extension pack | |
| 2026-12-05 | Hybrid data access: Spring Data JPA in users-service; `JdbcClient` in products and orders | CRUD-heavy users-service benefits from JPA and teaches the most common Spring stack; the locking, conditional updates and outbox in products/orders are clearer with explicit SQL, and my company is moving to `JdbcTemplate` | JPA everywhere (the original plan); `JdbcClient` everywhere | [ADR-0003](adr/0003-hybrid-data-access.md) |
| 2026-12-05 | Move the `verify-isolation` rewrite from Week 2 to Week 5 | No new databases arrive before then, and the two-role model in Week 5 requires rewriting the test anyway, so do it once | Doing it now and again in Week 5 | |
| 2026-12-05 | Separate `*Request` / `*Response` DTO records; an internal `User` model | Mass-assignment protection on input, no leaks on output, an API contract independent of storage | Exposing the model directly; one `UserDto` for both directions | |
| 2026-12-05 | Interface for `UserRepository` only, not for `UserService` | The repository gets a real second implementation (Spring Data JPA in Week 3); the service has one implementation forever | `UserService` + `UserServiceImpl` for every class | |
| 2026-12-05 | Flat feature packages (no `dto/`/`model/` subpackages); DTOs named by role, not `…Dto` | Java has no subpackage visibility, so subpackages force everything `public`; suffixes keep a flat folder readable | Layered subpackages per feature | |
| 2026-12-05 | One `fullName` field, not first/last | Many real names don't fit first/last; split only if a provider requires it | `firstName` + `lastName` | |
| 2026-12-08 | Validate input shape at the edge with Bean Validation on request DTOs (`@Valid`); limits: email ≤ 254, `fullName` ≤ 100 | Bad requests fail fast with a 400 before reaching the service; 254 is the longest address the email standards allow | Manual `if` checks in the controller or service; no limits | |
| 2026-12-08 | Normalization (trimming, lowercasing email) goes in the service, not in annotations | Validation only accepts or rejects; normalization changes data and is a domain rule that must run before the uniqueness check | Annotations or a custom deserializer | |
| 2026-12-08 | Base config = safe defaults for every environment; a `local` profile adds dev conveniences (`show-details: always`) | Secure by default: forgetting a profile in production fails toward hiding details, not leaking them | Base file with dev settings, overridden in production | |
| 2026-12-09 | Validate the DB password in a `@ConfigurationProperties` record and build my own `DataSource` from it | A missing secret fails at startup naming the property; making the `DataSource` depend on the record guarantees validation runs before the pool connects | Rely on the database's auth error; `@Value` (no validation); force ordering with a `BeanFactoryPostProcessor` (too complex) | |
| 2026-12-09 | A Postman collection per service in `docs/api/`, updated whenever an endpoint changes; environment variables for hosts, collection variables per service | Repeatable manual and smoke tests and demos; switching environments (e.g. the Week 12 gateway) retargets every request without editing them | Ad hoc curl commands; one request with many manual edits | |
| 2026-12-12 | All errors as RFC 9457 `ProblemDetail`, produced by one `@RestControllerAdvice` extending `ResponseEntityExceptionHandler`; validation errors add an `errors` array of `{field, message}` | A standard format built into Spring; one parser for clients; Spring's own 400/405/415 errors get the same shape for free | A custom `ErrorResponse` record; per-controller `try/catch`; Boot's default error JSON | |
| 2026-12-12 | The service throws domain exceptions (`UserNotFoundException`); the advice maps them to status codes. `getById` throws, so there is no `Optional`-returning service method | Keeps HTTP out of the service, so it can be reused by Kafka consumers and jobs; callers can't forget the not-found case | Returning `ResponseEntity` or `Optional` from the service; `ResponseStatusException` in the service | |
| 2026-12-12 | Explicit SLF4J logger (`private static final Logger log = LoggerFactory.getLogger(…)`), no Lombok `@Slf4j` | One line isn't worth a compile-time code generator and its IDE/build setup; the code stays plain Java | Lombok `@Slf4j` | |
| 2026-12-12 | Claude maintains the Postman collections and verifies them with Newman after each code review | Keeps my sessions focused on the code; the collection still changes with every endpoint | Updating the collection myself each session | |
| 2026-12-13 | Controller tests as `@WebMvcTest` slices with a `@MockitoBean` service, asserted with `MockMvcTester` (AssertJ style) | Fast, no database, and they test exactly the web contract (status, headers, JSON, validation, error handler); `MockMvcTester` reads like the other AssertJ assertions | `@SpringBootTest` for everything; the classic `MockMvc` `andExpect` API; Postman as the only check | |
| 2026-12-13 | Field injection (`@Autowired`) in test classes; constructor injection stays the rule for beans | JUnit creates test classes and nothing depends on them, so constructor injection's benefits don't apply; `@MockitoBean` works only on fields anyway | Constructor injection in tests (still needs `@Autowired` on the constructor) | |
| 2026-12-13 | Program mocks with the exact expected argument, not `any()`, when the argument is part of the behaviour | Proves the input actually flows through; a wrong argument makes the test fail | `any()` everywhere | |
| 2026-12-13 | Test naming `method_situation_expectedResult`; every new test is seen failing once | The name says what broke; a test never seen failing may check nothing | `testGetById1`-style names | |
| 2026-12-13 | Move Week 2 Day 6 (week review + users schema design) to Week 3; the diff review joins Day 7 | The schema design is already Week 3's first step; keeps Week 2 to what I can do with limited focus right now | Doing Day 6 as planned | |
| 2026-12-14 | `users` starts with four columns (`id`, `email`, `full_name`, `created_at`); every other column arrives in its own migration with the feature that fills it | Columns nothing sets would be `NULL` or fake defaults; Flyway makes adding columns cheap | The roadmap's full column list up front | |
| 2026-12-14 | UUIDv7 primary keys generated by the application (Hibernate), no database default | Time-ordered for the index; Postgres 17 can't generate v7; one source of IDs; no coordination between instances | `BIGINT` sequence; random v4 via `gen_random_uuid()` | |
| 2026-12-14 | Email: service trims and lowercases; database enforces `CHECK (email = lower(email))` + `UNIQUE`. No email-format `CHECK` | A service bug fails loudly instead of creating a duplicate account; lookups stay a plain `WHERE email = ?`. Format is input validation and stays at the edge (`@Email`) | `citext` (extension, keeps original casing, clashes with `ddl-auto: validate`); unique index on `lower(email)` (every lookup must use `lower`) | |
| 2026-12-14 | Name every constraint; mirror the API's length and not-blank rules in the database (`varchar(254)`, `varchar(100)`, `CHECK (btrim(full_name) <> '')`) | Errors name the broken rule, and the service can map `users_email_key` to 409; rules hold for writers that skip the API | Postgres-generated names; `text` with no limits | |
| 2026-12-14 | `timestamptz` for every point in time | Stores an absolute moment, exactly what `Instant` is; `timestamp` is a wall-clock reading with no zone | `timestamp` | |
| 2026-12-15 | Sequential Flyway versions (`V1`, `V2`, …), applied when the service starts | Simple and readable, and I'm the only one adding migrations; startup migration suits a small service | Timestamp versions (better for teams working in parallel); a separate deployment step (better for large or slow migrations) | |
| 2026-12-15 | One `User` class as both the JPA entity and the domain model | Simple, with no mapping code; DTOs already keep it out of the API | A separate `UserEntity` mapped to a `User` record (better isolation, more boilerplate) | |
| 2026-12-15 | No setters on `User`; the id is set only by Hibernate | Nothing updates a user yet, so nothing can change one by accident | Generated getters and setters for every field | |
| 2026-12-16 | Duplicates are detected by the `UNIQUE` constraint alone, with no "does it exist?" query first | A pre-check is a race and adds a query; the constraint is the real guarantee | A pre-check plus the constraint | |
| 2026-12-16 | `saveAndFlush` in `create` | The error must happen inside the `try`, including once `create` becomes `@Transactional` (Week 5) | `save` (works today only because there's no surrounding transaction) | |
| 2026-12-16 | Lowercase with `Locale.ROOT`; keep the original exception as the cause of `EmailAlreadyUsedException` | Lowercasing depends on the machine's language (Turkish `I`); the cause keeps the real reason in logs | `toLowerCase()` with the default locale; a new exception without a cause | |
| 2026-12-18 | Integration tests use Testcontainers with `postgres:17-alpine`, one container shared by all test classes (started in a `static` block of an abstract base class) | Real Postgres behaviour; the same version as Compose; one container start per test run, and Spring reuses the app context | H2 in memory (not Postgres); mocks only; a new container per test class (slower) | |
| 2026-12-18 | Point the app at the container with `@DynamicPropertySource`, setting `spring.datasource.url`, `spring.datasource.username` and `users.db.password` | Works with the custom `DataSourceConfig`, which takes the password from the validated `users.db` record | `@ServiceConnection` (Boot's newer shortcut; it isn't wired into my custom `DataSourceConfig`) | |
| 2026-12-18 | Clean up with `@AfterEach` `deleteAll()`, not `@Transactional` test rollback | Tests commit like production, so commit-time errors stay visible | `@Transactional` on test classes | |
| 2026-12-18 | Move JPA relationships and N+1 from Week 3 to Week 4, and `@Transactional`/propagation to Week 5; Week 3 Day 6 becomes a catch-up session | `users` has nothing to relate to until roles (Week 4), and nothing needs a transaction until the audit log (Week 5); concepts stick better when the code needs them | Teaching them now with artificial examples | |
| | | | | |

---

## Concepts glossary

One-line definitions as a quick index. Full explanations are in [docs/notes](notes/).

| Concept | Definition | Where it shows up in this project | Week |
|---|---|---|---|
| JDK / JRE / JVM | JVM runs compiled bytecode (like V8 runs JS). JRE = JVM + standard library, enough to run Java. JDK = JRE + tools like the `javac` compiler, needed to build Java. | Building and running every service | 1 |
| LTS release | A Java version that gets security fixes for years (17, 21, 25). Non-LTS versions (like 19) stop getting fixes after 6 months, so companies avoid them. | Why Java 21 and not 19 | 1 |
| SDKMAN | A version manager for the JDK, like `nvm` for Node. `sdk` is a shell function loaded by `~/.zshrc`. | Installing and switching Java versions | 1 |
| `source` vs `./script` | `source` runs a script inside my current shell, so its variables and functions stay. `./script` runs it in a new process that disappears afterwards. | SDKMAN setup; `.env` files later | 1 |
| `.gitignore` rules | No `/` → matches at any depth. Trailing `/` → directories only. `*` → wildcard. `!` → un-ignore. Last matching rule wins. `!` can't rescue a file inside an ignored folder. | Keeping secrets and build output out of git | 1 |
| C4 model | Architecture docs at zoom levels: system context → containers → components. One diagram answers one question. | `docs/architecture/` | 1 |
| Database per service | Each service owns its data and nobody else touches it. Others go through its API or events. Costs: no cross-service joins or transactions. | Each service owns one Postgres database | 1 |
| Image / container / volume | Image = read-only template (one image → many containers). Container = running instance with a disposable writable layer. Volume = Docker-managed storage that outlives containers. | Postgres data lives in the `postgres_data` volume | 1 |
| Declarative config | Describe the desired state; the tool works out what to change. Re-applying an unchanged file does nothing. | `docker-compose.yml` (later Kubernetes, Terraform) | 1 |
| Named volume vs bind mount | Named volume = Docker-managed, for data. Bind mount = a folder from my machine, for files I edit (`:ro` = read-only). | `postgres_data` vs `./infra/postgres/init` | 1 |
| `${VAR}` vs `$${VAR}` in compose | `${VAR}` is filled in by Compose from `.env`. `$$` escapes the `$` so the container's shell resolves it. Essential for a literal `$` in YAML values. | Postgres healthcheck | 1 |
| Healthcheck | A command Docker runs repeatedly to tell "started" from "ready to serve". | `pg_isready` in compose | 1 |
| Bootstrap config | Settings that only apply when something is first created. Afterwards, the stored state wins over the config. | Postgres passwords and init scripts | 1 |
| Least privilege | Give each component only the access it needs, so a compromise or bug stays contained. | Per-service non-superuser DB roles | 1 |
| Port binding to `127.0.0.1` | Binds a published port to the loopback interface only. The default (`0.0.0.0`) is every interface, i.e. the whole network. | `ports: "127.0.0.1:5432:5432"` | 1 |
| Make (task runner) | Turns long commands into named targets (`make up`), like `package.json` scripts. Recipe lines need a TAB; `.PHONY` marks targets as commands, not files. | `Makefile` | 1 |
| `make -n` | Dry run: prints the exact commands after Make's substitution, without running them. | Catching the `reset` bug | 1 |
| `PUBLIC` | Pseudo-role meaning every role, current and future. Every new database grants it `CONNECT` + `TEMPORARY` by default. | `REVOKE ALL … FROM PUBLIC` in the init script | 1 |
| ACL | The privilege list stored **on an object**. `grantee=privileges/grantor`; an empty grantee = PUBLIC; an empty ACL = defaults apply. | `SELECT datname, datacl FROM pg_database` | 1 |
| GRANT / REVOKE | Give / take privileges on an object (database, schema, table, column, sequence, function). Access is layered: CONNECT → USAGE → SELECT. | Database isolation; future app-role grants | 1 |
| Authentication vs authorization | Authentication = who are you (`pg_hba.conf`). Authorization = what may you do (GRANT/REVOKE). Separate layers. | `trust` inside the container, yet CONNECT still denied | 1 |
| `pg_hba.conf` | Postgres's authentication rules, first match wins. The Docker image trusts connections from inside the container and requires passwords from outside. | Why `make psql-users` needs no password | 1 |
| Temporary table | A table visible only to the creating session and dropped when the session ends. | Why the `TEMPORARY` privilege matters | 1 |
| Negative test | A test that proves something is **denied**. Must also check the positive case, and must be seen failing once. | `make verify-isolation` | 1 |
| Gradle multi-project build | One build at the root; each service is a subproject listed in `settings.gradle.kts`. | Repo root + `services/*` | 1 |
| Gradle build phases | Initialization (settings: which projects) → configuration (build scripts: task graph) → execution (needed tasks only; unchanged = UP-TO-DATE). | Why a settings file must exist first | 1 |
| Gradle wrapper | `gradlew` + `gradle/wrapper/` pin the exact Gradle version and download it automatically. The jar must be committed. | Gradle 9.9.2 | 1 |
| Java toolchain | Tells Gradle which JDK compiles and tests the code, independent of `JAVA_HOME`. | `languageVersion = 21` (from Day 5) | 1 |
| foojay resolver | Settings plugin that lets Gradle download a missing JDK, using the Friends of OpenJDK catalog. | `settings.gradle.kts` | 1 |
| Daemon JVM criteria | Pins the JVM that runs Gradle itself (`gradle/gradle-daemon-jvm.properties`). Separate from the toolchain. | Java 21 | 1 |
| Version catalog | `gradle/libs.versions.toml`: one place for versions, used through type-safe aliases (`libs.plugins.spring.boot`). | Spring Boot and plugin versions | 1 |
| `apply false` | Declares a plugin at the root (loaded once) without applying it there. | Root `build.gradle.kts` | 1 |
| Configuration cache | Gradle skips the configuration phase when build scripts haven't changed. | `gradle.properties` | 1 |
| Reproducible build | Same inputs → same result on any machine, achieved by pinning tools and versions. | Wrapper + daemon JVM + toolchain + catalog | 1 |
| Spring Boot starter | A dependency bundle for one capability (`spring-boot-starter-webmvc` = MVC + Tomcat + Jackson). Boot 4 splits them into smaller modules. | users-service dependencies | 1 |
| Auto-configuration | Conditional configuration (`@ConditionalOnClass`, `@ConditionalOnProperty`, `@ConditionalOnMissingBean`) that creates beans from the classpath and properties. My own beans win. | DataSource, Flyway, JPA, Actuator in users-service | 1 |
| Bean | An object Spring creates and manages. | `dataSource`, `flyway`, `entityManagerFactory` | 1 |
| BOM (Bill of Materials) | A tested list of compatible library versions; the dependency-management plugin applies it. | No versions on Spring dependencies | 1 |
| JDBC URL | `jdbc:<driver>://host:port/database`. The driver is chosen from the prefix (`jdbc:postgresql:`). | `spring.datasource.url` | 1 |
| Connection pool (HikariCP) | Opens DB connections once and lends them to requests. Total connections = instances × pool size; must fit under `max_connections`. | users-service → `users_db` | 1 |
| Actuator health | `/actuator/health`: 200 when UP, 503 when DOWN. Components like `db`, `diskSpace`, `ping`. | Verifying the DB connection | 1 |
| Liveness vs readiness | Liveness = "restart me?" (the orchestrator acts). Readiness = "send me traffic?" (the load balancer acts). Dependencies belong in readiness only. | Spring Boot's health groups | 1 |
| Fail fast vs degrade gracefully | Permanent problems (misconfiguration) should stop startup; temporary ones (outages) should be survived and self-healed. | Missing password vs `make down` | 1 |
| IoC / dependency injection | A class declares its dependencies (constructor parameters); the Spring container creates and wires the objects. The framework controls creation, not my code. | `InfoController` ← `InfoService` ← `Clock` | 1 |
| Component scanning | At startup, Spring finds annotated classes in the main class's package and every package below it. | `@SpringBootApplication` in `io.github.sasanktadepalli.ecommerce.users` | 1 |
| Stereotype annotations | `@RestController`, `@Service`, `@Repository`, `@Component`, `@Configuration`: mark a class to become a bean and document its role. | `InfoController`, `InfoService`, `ClockConfig` | 1 |
| `@Bean` method | Registers an object of a class I don't own (and so can't annotate) as a bean, inside a `@Configuration` class. | `Clock.systemUTC()` in `ClockConfig` | 1 |
| Constructor injection | Dependencies passed in the constructor and stored in `final` fields. No `@Autowired` needed with one constructor. | Every bean in users-service | 1 |
| Singleton scope | The default: one instance per bean, created eagerly at startup and shared by all request threads, so beans must be stateless. | `println` in a constructor printed once | 1 |
| DispatcherServlet | Spring MVC's front controller: receives every request and routes it to the matching handler method (like Express's router). | `GET /api/v1/info` → `InfoController.info()` | 1 |
| DTO | Data Transfer Object: the shape of data sent over the API, separate from internal and database classes. Records fit well. | `InfoResponse` | 1 |
| Package-private | Java's default access (no modifier): visible only within the same package. | The `InfoResponse` visibility warning | 1 |
| Fully qualified name | Package + class name, a class's real identity. An import is only a shortcut for it. | `java.time.Clock` vs `io.micrometer.core.instrument.Clock` | 1 |
| Transitive dependency | A library pulled in by another dependency, not declared directly. | Micrometer, via the Actuator starter | 1 |
| Unit test | Tests one class in isolation, with no framework, DB or network; runs in milliseconds. JUnit 5 runs it, AssertJ asserts. | `InfoServiceTest` | 1 |
| `Clock.fixed` | A clock that always returns the same instant, for deterministic tests. | `InfoServiceTest` | 1 |
| Layered architecture | Controller (HTTP) → service (business rules) → repository (data). Dependencies point downward only. | users feature | 2 |
| Mass assignment | A client setting fields it shouldn't (`id`, `role`) because the request binds straight to an internal object. Prevented by request DTOs. | `CreateUserRequest` | 2 |
| `ResponseEntity` | Lets a controller set the status code and headers, not just the body. | 201 + `Location`, 404 | 2 |
| `Location` header | Points at a newly created resource; sent with 201 Created. | `POST /api/v1/users` | 2 |
| DAO vs repository | DAO = table-oriented data access; repository = a collection of domain objects. Spring uses repositories. | `UserRepository` | 2 |
| Checked vs unchecked exception | Checked (`extends Exception`) must be caught or declared; unchecked (`extends RuntimeException`) needn't be. Modern Spring code mostly uses unchecked. | `new URI` vs `URI.create` | 2 |
| `ConcurrentHashMap` | A thread-safe map for state shared by many request threads. | `InMemoryUserRepository` | 2 |
| `JdbcClient` | Spring's fluent API over `JdbcTemplate` for explicit SQL. | products and orders (Weeks 6+) | 2 |
| Bean Validation | The Jakarta standard for declaring rules as annotations on fields (`@NotBlank`, `@Email`, `@Size`); Hibernate Validator implements it. Like `zod`, but on the record itself. | `CreateUserRequest` | 2 |
| `@Valid` | Triggers validation of a parameter. Without it, constraint annotations do nothing. Failure → `MethodArgumentNotValidException` → 400. | `create(@Valid @RequestBody …)` | 2 |
| `@NotNull` / `@NotEmpty` / `@NotBlank` | Reject `null` / also `""` (and empty collections) / also whitespace-only strings. `@NotBlank` for text. | `email`, `fullName` | 2 |
| Check-then-act race | Checking a condition, then acting on it, when another request can change it in between. Only an atomic DB constraint or lock is safe. | Duplicate email (Week 3), overselling (Week 7) | 2 |
| Spring profile | A named set of config (`application-<name>.yaml`) loaded on top of the base file when active. | `local`, activated with `SPRING_PROFILES_ACTIVE=local` | 2 |
| Property precedence | Command-line args > env vars > profile file > base file. Files hold defaults; the environment overrides them. | Same build runs locally, in Compose and in the cloud | 2 |
| `@ConfigurationProperties` | Binds a group of properties (`users.db.*`) into a typed record; with `@Validated`, a violation stops startup with a clear report. | `UsersDbProperties` | 2 |
| Relaxed binding | Env var names map to properties: `SPRING_PROFILES_ACTIVE` → `spring.profiles.active`. | Activating the profile from the Makefile | 2 |
| Secure by default | Defaults are the safe choice; a forgotten setting fails toward less exposure. | `show-details: never` in the base file | 2 |
| Problem Details (RFC 9457) | A standard JSON error format (`application/problem+json`): `type`, `title`, `status`, `detail`, `instance`, plus extension fields. Spring's class is `ProblemDetail`. | Every users-service error | 2 |
| `@RestControllerAdvice` | A bean whose `@ExceptionHandler` methods apply to every controller: one place that turns exceptions into responses (like Express's error middleware). The most specific matching handler wins. | `GlobalExceptionHandler` | 2 |
| `ResponseEntityExceptionHandler` | A Spring base class that already handles Spring MVC's own exceptions (bad JSON, wrong method, wrong content type) as `ProblemDetail`; override a method to customize one. | `handleMethodArgumentNotValid` adds `errors` | 2 |
| Domain exception | An exception named in business terms (`UserNotFoundException`), thrown by the service with no HTTP knowledge; the web layer maps it to a status code. | 404 for an unknown user | 2 |
| SLF4J logger | The standard Java logging API (`log.error("msg", ex)` logs the stack trace); Logback implements it in Spring Boot. Like `pino`/`winston` behind one interface. | The 500 handler | 2 |
| JUnit 5 | The Java test framework: finds `@Test` methods, creates a new test-class instance for each, runs it and reports pass/fail. Like Jest. | `InfoServiceTest`, `UserControllerTest` | 2 |
| Assertion | A check that throws if it isn't true; a test passes if nothing throws. AssertJ: `assertThat(actual).isEqualTo(expected)`. | Every test | 2 |
| Arrange / Act / Assert | The shape of a test: set up inputs and doubles, call one thing, check the result. | Every test | 2 |
| Test double: stub vs mock | Stand-ins for a dependency. A stub returns fixed answers (`Clock.fixed`); a mock is programmed per test and can be asked how it was called. | `Clock.fixed`; mocked `UserService` | 2 |
| Mockito | The Java mocking library. `given(x.m(a)).willReturn(r)` / `willThrow(e)` to program; `then(x).shouldHaveNoInteractions()` to verify. Unprogrammed calls return `null`/0/false. | `UserControllerTest` | 2 |
| Argument matcher | Decides which calls a mock answers. `any()` matches everything, including `null`; an exact value matches only an equal argument. | Exact `CreateUserRequest` in the POST test | 2 |
| `@WebMvcTest` (slice test) | Starts only the web layer for the named controller(s): MVC, `@RestControllerAdvice`, Jackson, validation. No services, repositories or `DataSource`. | `@WebMvcTest(UserController.class)` | 2 |
| `@MockitoBean` | Puts a Mockito mock into the Spring test context in place of a real bean (replaces the removed `@MockBean`). | `UserService` in the slice | 2 |
| `MockMvcTester` | Sends fake HTTP requests straight into Spring MVC in memory (no port, no network) and asserts on the response, AssertJ style. Like `supertest(app)`. | `mvc.get().uri(...)` | 2 |
| JsonPath | A query language for JSON: `$` is the root, `$.errors[0].field` selects a nested value. | `extractingPath("$.detail")` | 2 |
| `CHECK` constraint | A true/false rule about one row, checked on every `INSERT` and `UPDATE`; `false` fails the statement. Passes on `NULL`, so pair it with `NOT NULL`. Can't see other rows. | `users_email_lowercase_chk` | 3 |
| Invariant | A rule that must hold for every row, whoever writes it. Enforced by the database, unlike input formats, which are checked at the API. | Unique lowercase email, non-blank name | 3 |
| UUIDv7 | A UUID whose first 48 bits are a millisecond timestamp, followed by random bits: unique without coordination and roughly time-ordered. | `users.id` | 3 |
| B-tree index | The sorted structure behind primary keys and most indexes. Inserting random keys splits pages all over it; increasing keys append at the end. | Why v7 beats v4 | 3 |
| `timestamptz` | Postgres type for an absolute moment (stored in UTC, shown in the session's zone). Maps to `Instant`. Neither it nor `timestamp` stores a zone name. | `users.created_at` | 3 |
| Enumeration | Guessing valid IDs by counting through them; sequential IDs allow it and leak volumes. Unguessable IDs help, but authorization is the real defense. | Why not `BIGINT` in URLs | 3 |
| Migration | A numbered SQL file holding one schema change, kept in git and run once per database, in order. | `V1__create_users.sql` | 3 |
| `flyway_schema_history` | The table where Flyway records each applied version and its checksum, so it knows what to run and whether an applied file changed. | `users_db` | 3 |
| Schema drift | Environments that should have the same schema but don't, e.g. after editing an applied migration or changing a database by hand. | Why applied migrations are never edited | 3 |
| Expand and contract | Changing a schema in small steps so the old and new app versions both keep working: add, write both, copy, switch, remove. | Future column renames | 3 |
| Security through obscurity | Relying on hidden details for safety. Real protection comes from credentials, network access and authorization. | Why a public schema is fine | 3 |
| ORM | Object-relational mapper: turns objects into rows and back, like Prisma or Sequelize. | Hibernate in users-service | 3 |
| JPA | The Java standard for ORMs: annotations and interfaces, no implementation. | `@Entity`, `@Id` on `User` | 3 |
| Hibernate | The library that implements JPA: generates and runs the SQL, and builds objects from rows. | Inserts into `users` | 3 |
| Spring Data JPA | Writes the repository implementation at startup from an interface. | `UserRepository extends JpaRepository<User, UUID>` | 3 |
| Entity | A class mapped to a table; one object is one row, identified by its `@Id`. | `User` | 3 |
| N+1 problem | One query loads a list, then one more runs for each item in it. A common hidden cost of ORMs. | To watch for with relationships | 3 |
| Flush | Hibernate sending its queued SQL to the database. Not a commit: the transaction can still roll back. Happens before commit, before some queries, or on `saveAndFlush`. | `saveAndFlush` in `create` | 3 |
| `DataIntegrityViolationException` | Spring's exception for a broken database rule; its cause says which constraint. | Duplicate email | 3 |
| `@BeforeEach` | A JUnit method that runs before every test in the class, for shared setup. | `UserServiceTest` | 3 |
| User enumeration | Learning whether an account exists from how the system responds. | The 409 on sign-up | 3 |
| Testcontainers | A Java library that starts real services (Postgres, Kafka…) in Docker from a test and removes them afterwards. | `PostgresIntegrationTest` | 3 |
| Integration test | Tests several real parts together (here: Spring, Hibernate, Flyway and Postgres), unlike a unit test with mocks. | `UserServiceIntegrationTest` | 3 |
| `@DynamicPropertySource` | Sets Spring properties when the test starts, for values only known then, like a container's random port. | Database URL in tests | 3 |
| Ryuk | Testcontainers' helper container that removes test containers even if the test run crashes. | Seen in the test logs | 3 |
| `abstract` class | A class that can't be created by itself, only extended; shares setup across subclasses. | `PostgresIntegrationTest` | 3 |
| | | | |

Coming up: JPA/Hibernate, Flyway migrations, JWT/JWKS, RBAC, optimistic locking, cache-aside, idempotency, transactional outbox, circuit breaker, consumer groups, DLQ, RED metrics, distributed tracing, saga, CQRS.

---

## LinkedIn

### Post archive

| Week | Topic | Link | Reactions | Comments | What resonated |
|---|---|---|---|---|---|
| 1 | Postgres `PUBLIC` defaults broke per-service DB isolation; fixed with `REVOKE ALL` + a two-way negative test | [Post](https://www.linkedin.com/feed/update/urn:li:activity:7534624856030564353/) (2026-12-04) | | 8 | Specific follow-up questions from engineers (schema grants, connection caps, drift checks); three became roadmap items |
| 2 | A missing DB password reported as "wrong password"; fail-fast config with `@ConfigurationProperties` + `@Validated`, an empty default, and a `DataSource` built from the validated record | [Post](https://www.linkedin.com/feed/update/urn:li:share:7537995856273129472/) (2026-12-13) | | | _(fill in after a few days)_ |

### Post formula

1. **Hook:** one surprising line or problem ("I wrote zero lines of Java on Day 1 of my Java project. Here's why.")
2. **What I built or broke** this week, in 2–3 sentences
3. **One concept** explained simply, ideally with a diagram or 5-line code snippet
4. **One lesson** I'd tell someone starting out
5. **What's next** + 3–5 hashtags

Keep it to 150–250 words. Write it from this week's session log and problems table.

### Week 1 draft

Story: Day 3's isolation gap (Postgres `PUBLIC` defaults). Audience: recruiters and engineers. As the first post of the series, it adds a short introduction **after** the hook (the hook stays first, since LinkedIn shows only 2–3 lines before "see more").

```text
I gave every microservice its own database user. It wasn't enough.

I'm building a distributed e-commerce backend from scratch to learn how real production systems are designed: Java 21, Spring Boot, PostgreSQL, Docker, and later Kafka, Redis and Kubernetes. Every week I'll share one thing I built, broke or learned.

Week 1 was the foundation. Here's the bug that taught me the most.

The design: each service (users, products, orders) owns its own database, and each gets its own Postgres user that should only reach that database.

So I tested it. I logged in as the users service and connected to the products database.

It worked.

Why? Every new Postgres database grants CONNECT and TEMPORARY to PUBLIC, a built-in role meaning "every user". Separate users and passwords didn't matter.

No data leaked: reading tables needs a separate grant nobody had. But any service could see another's table names, use its connection slots and create temp tables. The isolation I claimed wasn't real, and it was one careless GRANT away from a leak.

The fix was one line per database:

REVOKE ALL ON DATABASE products_db FROM PUBLIC;

Then I made it an automated test that tries every service user against every database, in both directions. Each user must reach its own database AND be refused by the others. A refusal-only test would also pass if Postgres were down. I broke the isolation on purpose to watch the test fail.

Lessons:
→ Least privilege is about what the defaults already grant, not just what you grant.
→ A test you've never seen fail proves nothing.

Next week: Spring core and my first real REST API.

Follow along or check out the code: github.com/sasank-tadepalli/distributed-ecommerce-platform

#Java #SpringBoot #PostgreSQL #Microservices #BackendEngineering
```

### Week 2 draft

Story: Week 2 Day 3's fail-fast config (a missing password reported as a wrong one; two gaps before the fix worked), told as my own experience, with a short snippet at each step.

```text
My service said "wrong password." The real problem: there was no password at all.

I'm in week 2 of building a distributed e-commerce backend in Spring Boot, and I wanted one thing: if a required setting is missing, the app should refuse to start and tell me exactly what's missing.

So I tested it. I removed the database password and started the service. I expected a clear error. Instead I got:

FATAL: password authentication failed for user "users_svc"

That confused me for a while. It turns out Spring keeps an unresolved ${USERS_DB_PASSWORD} as literal text, so it had sent that string to Postgres as the password.

My first fix was a validated config object:

@Validated
@ConfigurationProperties("users.db")
record UsersDbProperties(@NotBlank String password) {}

I ran it again. Same error. The literal text isn't blank, so my check happily passed it. Giving the variable an empty default finally made "missing" look missing:

password: ${USERS_DB_PASSWORD:}

I thought I was done. I wasn't. Now the error said "no password was provided", and it came from the database driver, not from my check. Spring had created the connection pool before my config object, so it tried to connect before anything validated the password.

What finally worked was building the connection pool from the validated object, so Spring has to check the password first:

@Bean
HikariDataSource dataSource(DataSourceProperties props, UsersDbProperties db) {
    return props.initializeDataSourceBuilder()
        .type(HikariDataSource.class)
        .password(db.password())
        .build();
}

Now the service refuses to start and says exactly what's wrong:

Property: users.db.password
Value: ""
Reason: must not be blank

Why I cared: the service failed to start either way, but "wrong password" sends whoever is debugging off to check a secret that was never set. An error that names the missing property turns that into a one-minute fix.

What I took away:
→ A check only protects what actually passes through it.
→ "Missing" has to look like a violation, or the rule never fires.

Next week: a real database with Flyway, JPA and Testcontainers.

Code: github.com/sasank-tadepalli/distributed-ecommerce-platform

#Java #SpringBoot #PostgreSQL #BackendEngineering #Microservices
```

---

## Interview story bank

After each milestone, write one STAR story (Situation, Task, Action, Result). Use real numbers from tests and dashboards; never invent them.

| Milestone | Story topic | Status |
|---|---|---|
| Users & Auth | How services verify JWTs without calling the auth service | ⬜ |
| Products | How I proved no overselling under concurrent checkouts | ⬜ |
| Orders | Handling a reserved-stock-but-failed-order partial failure | ⬜ |
| Kafka | Taking a consumer down without losing events | ⬜ |
| Observability | Finding a latency bottleneck with traces | ⬜ |

### Questions this project prepares me for

| Question | Where I'll learn the answer |
|---|---|
| How would you prevent overselling the last item when 1,000 users buy at once? | Week 7: optimistic locking |
| How do you stop a retried request from creating two orders? | Week 10: idempotency keys |
| How do you guarantee an event is published if the DB commit succeeds? | Week 11: transactional outbox |
| What happens when the notification service is down? | Week 13: consumer groups, offsets, DLQ |
| How would you debug a slow request that crosses 4 services? | Week 15: distributed tracing |
| How do you handle a payment that succeeds but the order fails? | E1: saga + compensation |
| How would you scale this to 10x traffic? | E3/E4: horizontal scaling, partitions, caching |

---

## Reading list

Read alongside the week that uses it, not all up front.

- [ ] [The Twelve-Factor App](https://12factor.net/) (Week 1, 30 min)
- [ ] [Spring Boot reference docs](https://docs.spring.io/spring-boot/) and the [Spring guides](https://spring.io/guides) (Weeks 2+)
- [ ] [Baeldung](https://www.baeldung.com/): practical Spring how-tos (whenever stuck)
- [ ] [Vlad Mihalcea's blog](https://vladmihalcea.com/): JPA, Hibernate and locking in depth (Weeks 3, 7)
- [ ] [OWASP Authentication Cheat Sheet](https://cheatsheetseries.owasp.org/cheatsheets/Authentication_Cheat_Sheet.html) (Week 4)
- [ ] [microservices.io patterns](https://microservices.io/patterns/) (Weeks 9–13)
- [ ] _Designing Data-Intensive Applications_, Martin Kleppmann: chapters 5, 7, 9 and 11 alongside Phases 3–4
- [ ] [Google SRE book](https://sre.google/sre-book/), chapters 6, 21 and 22 (Week 15)

---

_Last updated: 2026-12-18 · Current: Week 3, Day 5 done → next: Week 3 wrap-up (week summary and LinkedIn post #3). Optional follow-ups: a 500 test proving internals stay hidden; load Mockito as a Java agent. Fill in post #1's reactions and post #2's numbers in the archive._
