# Project Journal: Distributed E-Commerce Platform

> **Purpose:** My learning log, interview prep notebook, and source for the weekly LinkedIn posts.
> **Plan:** [Roadmap](roadmap/learning-and-build-plan.md) · **Architecture:** [docs/architecture](architecture/)

## How to use this journal

Entries are written in a **teacher-review session**. When I say *"Let's journal"*, my mentor (Claude) asks me questions about the session. I answer in my own words, without looking anything up, and get corrected where I'm wrong. Then the **reviewed, corrected version** is written here. The learning happens in the Q&A; this journal keeps the correct reference.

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
| 1 | 2026-12-05 → 07 | Built the first real resource: `POST /api/v1/users` (201 + `Location` + body) and `GET /api/v1/users/{id}` (200 or 404), layered as controller → service → repository, with request/response DTO records and an in-memory, thread-safe repository behind a `UserRepository` interface. Review fixes: removed catch-all `try/catch` blocks, fixed a relative `Location` URL, tightened visibility. Re-planned: hybrid data access (JPA in users, `JdbcClient` in products/orders) and the `verify-isolation` rewrite moved to Week 5. | **Layers** keep business rules in one place and let storage change without touching the web layer. **DTOs** protect input (mass assignment) and output (leaks). **Interfaces only where a second implementation is real.** "Stateless beans" means no *per-request* state; *shared* state must be thread-safe. **Only catch exceptions you can handle**: checked exceptions tempt you into swallowing everything. | 1.5 h |
| 2 | 2026-12-08 | Recorded the hybrid data-access decision as [ADR-0003](adr/0003-hybrid-data-access.md) (Q&A). Added Bean Validation to `POST /api/v1/users`: `email` (not blank, email format, max 254) and `fullName` (not blank, max 100), enabled with `@Valid`. Tested with curl: 4 bad requests → 400, 1 good → 201. | **Annotations do nothing without `@Valid`**; with it, bad input is rejected before the controller method runs. `@NotNull` < `@NotEmpty` < `@NotBlank`. `@Size` is for length, `@Min`/`@Max` for numeric values. The default 400 body hides which field failed (a safe default); **the server knows, the client doesn't** until global error handling (Day 4). Validation accepts or rejects; normalization changes data and belongs in the service. | 1 h |
| 3 | 2026-12-08 → 09 | Added a `local` profile: health details are hidden by default and shown only locally (`make run-users` activates it). Made a missing `USERS_DB_PASSWORD` fail at startup with an error naming `users.db.password`: a validated `@ConfigurationProperties` record, and a `DataSource` bean built from it. Hit two gaps on the way (below). Added a Postman collection with pass/fail cases for every users-service endpoint, plus a standing rule to keep it current. Answered LinkedIn comments, which added three items to the plan (schema-level grants, per-service connection caps, a scheduled drift check). | **Profiles** layer environment-specific config over a base file; the base holds **safe defaults** (secure by default). **`@ConfigurationProperties` + `@Validated`** = typed, validated config. A validation gate only works if (1) a missing value actually fails the rule and (2) the gate runs **before** anything uses the value. Defining my own bean replaces the auto-configured one (`@ConditionalOnMissingBean`). | 2 h |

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

*Why:* If services shared one database, they would be coupled through the schema. Renaming a column in `users` could break orders-service without anyone noticing until production. With a database per service, each team can change its schema, pick its own storage, and scale or deploy independently. Other services can only get the data through the owning service's API or events. That API becomes a contract, and the internals stay private.

*What I give up:*
1. **No cross-service joins.** "Orders with the customer's name" needs an API call, or a copy of the name kept in orders (which is why order lines store a snapshot of the product name and price).
2. **No single ACID transaction across services.** Placing an order touches orders and inventory, so I need patterns like the outbox and sagas instead of one `BEGIN … COMMIT`.
3. **Eventual consistency.** Copies of data in other services can be briefly out of date.
4. **More to operate:** more databases to back up, migrate and monitor.

*In this project:* one Postgres server with three databases, and each service gets its own DB user, so one service *can't* read another's tables even by accident.

*Follow-up an interviewer might ask:* "Isn't one Postgres server with 3 databases still a shared database?" → It's a shared **server**, not a shared **schema**. That's fine for local dev and small scale. The isolation is logical (separate databases and users). In production, each database could move to its own server without code changes.

### Day 2: What's the difference between a Docker image, a container and a volume? What happens to your database data after `docker compose down` vs `docker compose down -v`?

*Answer:*
- An **image** is a read-only, versioned template (OS + binaries + config), like a published npm package pinned to a version. **One image can start many containers.**
- A **container** is a running (or stopped) instance of an image. It gets its own thin **writable layer**, and anything written there is **lost when the container is removed**. Containers are meant to be disposable.
- A **volume** is storage managed by Docker that lives **outside** any container's lifecycle. Pointing Postgres's data directory (`/var/lib/postgresql/data`) at a volume is what lets the database survive container restarts and re-creation.

`docker compose down` removes containers and networks but **keeps volumes**. On the next `up`, the same volume is mounted and all the data is still there. `docker compose down -v` also **deletes the volumes**. The next `up` starts from an empty volume, so init scripts run again, and the old data is gone for good.

*In this project:* the named volume `postgres_data` (created as `distributed-ecommerce-platform_postgres_data`) holds all three service databases. I use `down -v` deliberately, only when I want init to run again. It also explains a bug I hit: a volume left over from an old setup was silently reused (see Problems).

*Follow-up an interviewer might ask:* "If containers are disposable, how do you run a database in production?" → Data must live in persistent storage outside the container: a volume backed by a cloud disk (e.g. an AWS EBS volume in Kubernetes via a StatefulSet and a PersistentVolumeClaim), or more commonly a **managed database** (RDS, Cloud SQL) so the provider handles storage, backups and failover.

### Day 3: You've given each microservice its own database user. Is that enough to isolate them? What else could still leak, and how would you prove the isolation actually works?

*Answer:* **No. Separate users are necessary but not sufficient**, because isolation depends just as much on what the **defaults** already grant:
1. **Default privileges.** Postgres grants `CONNECT` and `TEMPORARY` on every new database to `PUBLIC` (every role). With only separate users and databases, `users_svc` could still connect to `products_db`. The fix is `REVOKE ALL ON DATABASE … FROM PUBLIC`, leaving only the owner.
2. **What still leaks on a shared server**, even after the revoke:
   - catalog metadata visible to any connected role (table and column names)
   - shared resources: connection slots (`max_connections`), CPU, memory and disk. One misbehaving service can starve the others (the "noisy neighbor" problem). Stronger isolation means per-role connection limits, or separate servers/instances in production.
3. **Credentials.** Services must never use the superuser, which bypasses every check. Each service gets only its own credentials.
4. **Least privilege inside the database too.** The owner of a table always holds every privilege on it, so an "INSERT-only" rule (e.g. for an append-only audit log) needs a separate non-owner **app role**, with the **migration role** owning the tables.

*How to prove it:* with an **automated negative test**, not a one-off manual check. My `make verify-isolation` connects as every service role to every database. Each role must reach its own database and be **refused** by the others. Checking both directions matters: a refusal-only check would also pass if Postgres were down. It runs without a terminal, so it can run in CI on every change. I also broke isolation on purpose (`GRANT CONNECT … TO users_svc`) to confirm the check fails.

*Follow-up an interviewer might ask:* "Why not just use one database with a schema per service?" → It's possible (schema `USAGE`/`CREATE` grants work the same way), and cheaper. But separate databases make accidental cross-service queries and joins impossible, and they let each service be moved to its own server later without changing code. The trade-off is more connection pools and more things to back up.

### Day 4: Why do teams commit the Gradle wrapper instead of asking everyone to install the build tool? What risk does that introduce, and how do you mitigate it?

*Why:* the wrapper (`gradlew` + `gradle/wrapper/`) pins the **exact Gradle version** in the repo. Anyone, including CI, runs `./gradlew build`, and the wrapper downloads and uses that version. Nothing needs installing except Java. That gives **reproducible builds** (no "works on my machine" from version drift), **zero setup** for new developers and CI runners, and **upgrades as a reviewed one-line commit** that everyone gets at once. The same idea exists in other ecosystems: `mvnw` for Maven, `packageManager` + corepack for Node.

*The risk:* the wrapper includes a **committed binary**, `gradle-wrapper.jar`, that every developer and every CI job executes automatically, and it downloads Gradle from the URL in `gradle-wrapper.properties`. A tampered jar or a modified URL is a **supply-chain attack** that runs everywhere with nobody noticing.

*Mitigations:*
1. `distributionSha256Sum` in `gradle-wrapper.properties`: the wrapper verifies the downloaded Gradle against the official checksum and refuses to run a mismatch.
2. **Wrapper validation in CI** (`gradle/actions/wrapper-validation`): checks the committed jar against Gradle's published checksums. The checksum in (1) doesn't cover the jar itself.
3. Careful code review of any change under `gradle/wrapper/`.

*In this project:* the wrapper pins Gradle 9.9.2, and the daemon JVM file plus toolchains pin Java 21. Wrapper validation is planned for CI in Week 14.

*Follow-up an interviewer might ask:* "What's the difference between pinning Gradle and pinning dependencies?" → The wrapper pins the **build tool**. The version catalog pins **libraries and plugins**. Both are needed for a reproducible build. Many teams also add **dependency locking** or verification metadata, so even transitive dependencies can't change silently.

### Day 5: What is Spring Boot auto-configuration? When your app started, how did Spring know to create a database connection pool, without you writing any code for it?

*Answer:* auto-configuration is Spring Boot's mechanism for creating and wiring beans automatically, based on **what's on the classpath**, **which properties are set**, and **which beans already exist**. Spring Boot ships many auto-configuration classes, and each one is **conditional**:
- `@ConditionalOnClass`: only applies if a certain class is on the classpath (e.g. a JDBC driver, HikariCP)
- `@ConditionalOnProperty`: only applies if a property is set (or has a certain value)
- `@ConditionalOnMissingBean`: only applies if **I haven't defined that bean myself**, so my own configuration always wins

*The concrete trace in users-service:* the PostgreSQL driver and HikariCP were on the classpath (from the starters), and `spring.datasource.url` was set in `application.yaml`. So the DataSource auto-configuration created a **`HikariDataSource`** (a connection pool), and the driver was chosen from the URL prefix `jdbc:postgresql:`. Because a DataSource then existed, more conditions matched: **Flyway** auto-configured and ran migrations, **JPA/Hibernate** created an `EntityManagerFactory` (after Flyway), and **Actuator** added a `db` health check.

*How I'd debug it:* run with `--debug` to print the **condition evaluation report**, which lists every auto-configuration and why it did or didn't apply. When a startup fails, the bean chain in the error (`entityManagerFactory → flyway → dataSource`) shows the same dependency order, and the innermost failure is the real cause.

*Follow-up an interviewer might ask:* "How would you replace the auto-configured DataSource?" → Define my own `@Bean DataSource` (e.g. with custom pool settings or a routing DataSource). `@ConditionalOnMissingBean` makes Spring Boot **back off** and use mine. For small changes, set `spring.datasource.hikari.*` properties instead of replacing the bean.

### Day 6: Your Spring service is a singleton handling thousands of concurrent requests. A teammate adds a field `private Order currentOrder;` that each request sets and then reads. What goes wrong, how would you catch it, and how do you fix it?

*What goes wrong:* a Spring bean is a **singleton** by default: **one instance** serves every request. Tomcat handles each request on its **own thread**, so many threads use that instance **at the same time**, and an instance field is **shared state**. Request A sets `currentOrder`, request B overwrites it, and A then reads **B's order**. That's a **race condition**, and here it's also a **security bug**: one user can see or act on another user's data.

*How to catch it:* it's hard. A unit test runs on one thread, so it **passes**. The bug only appears under concurrent load, intermittently, and often only in production. So:
1. **Code review:** a mutable, non-`final` field in a `@Service`/`@RestController` is a red flag. Singleton fields should only hold **dependencies and config**, set once in the constructor.
2. **Concurrent tests or load tests** that send many overlapping requests with different data and check each response.
3. **Static analysis** rules that flag mutable fields in singleton beans.

*Fix:* keep per-request data in **method parameters and local variables**. Each thread has its own stack, so they're never shared. Pass the order from method to method instead of storing it. If request-scoped state is truly needed, Spring has request-scoped beans, but plain parameters are almost always the right answer.

*In this project:* `InfoService` holds only `final` fields (`Clock`, `serviceName`) set in the constructor. A `println` in its constructor printed **once, at startup**, no matter how many requests arrived, which shows the one shared instance directly.

*Follow-up an interviewer might ask:* "Couldn't you just make the method `synchronized`?" → It would remove the race, but every request would wait in line for one lock, so the service would handle one request at a time. It hides a design mistake behind a throughput collapse. Stateless beans need no locking at all.

### Week 2, Day 1: Why shouldn't you use your JPA entity (or internal domain object) directly as the request and response body of a REST API?

*Answer:* because the API is a **contract with clients**, and the entity is an **internal model of the database**. Using one for both causes four problems:
1. **Input: mass assignment.** If the request body binds to the entity, a client can set fields it should never control (`id`, `status`, `role`), and they get saved. A request DTO only *has* the fields a client may set.
2. **Output: leaking internals.** Every field on the entity is serialized, including ones like `passwordHash` or internal flags. A response DTO reveals only what you choose.
3. **Coupling.** The API shape becomes the database schema, so renaming a column or splitting a table breaks clients. With DTOs, internals change freely behind a stable contract.
4. **JPA-specific surprises.** When Jackson walks an entity's relationships, it can trigger **lazy-loading exceptions**, extra queries (**N+1**), or **infinite recursion** on two-way relationships.

*In this project:* `CreateUserRequest(email, fullName)` in, `UserResponse(id, email, fullName, createdAt)` out, and an internal `User`. I tested mass assignment: POSTing `"id": "000…"` was ignored, because the request has no `id` field and Spring Boot's Jackson ignores unknown fields, so the server generated its own ID. The mapping lives in `UserResponse.from(user)`.

*Follow-up an interviewer might ask:* "Isn't mapping between DTOs and entities a lot of boilerplate?" → Some, but it's simple and explicit, and it's where API decisions are made deliberately. Records keep DTOs to one line each. Mapping libraries (MapStruct) exist for large models, but hand-written `from()` methods are clearer at this size.

### Week 2, Day 2: In a layered service, where should validation happen: the controller, the service, or the database? Why might you need it in more than one place?

*Answer:* in all three, and each layer checks something **different**:
1. **Controller: shape.** Bean Validation checks the client's input (required fields, formats, lengths), so bad requests fail fast with a 400 before any work is done.
2. **Service: meaning.** Business rules that need state or context (e.g. "an order can't be cancelled after it ships"). The service doesn't assume its caller already validated input, because it may be called by a Kafka consumer or a scheduled job instead of the controller.
3. **Database: invariants.** `NOT NULL`, `UNIQUE`, `CHECK` and foreign keys. It's the only layer that's **safe under concurrency**.

Why the database is the real guarantee: a service-level "SELECT, then INSERT" uniqueness check is a **check-then-act race**. Two requests with the same email can both see "no user" and both insert. The service check still gives a friendly error in the common case; the `UNIQUE` constraint catches the race, and its violation is mapped to a **409 Conflict**.

*In this project:* `@NotBlank @Email @Size(max = 254)` on `CreateUserRequest.email` with `@Valid` on the controller; a duplicate-email check in the service and a `UNIQUE` constraint (Week 3).

*Follow-up an interviewer might ask:* "Isn't checking in three places duplication?" → Only if the *same* rule is repeated. Cheap, stateless rules go at the edge; rules needing state go in the service; the database guards what must never be violated, even by a bug or a race. The same idea prevents overselling inventory in Week 7.

### Week 2, Day 3: Your service is deployed with a required config value missing. How do you make sure it fails immediately with a clear error, instead of starting up and failing later in a confusing way?

*Answer:* validate configuration at startup, so a bad deploy never becomes a running service:
1. **Bind config into a typed, validated object:** a `@ConfigurationProperties` record with `@Validated` and constraints like `@NotBlank`. A violation stops startup with a report naming the property, its value, the file and line it came from, and the reason.
2. **No defaults for required values or secrets.** A default silently turns "missing" into "something". Watch for subtler versions too: Spring leaves an unresolved `${VAR}` as literal text, which passes `@NotBlank`, so the placeholder needs an *empty* default (`${VAR:}`) for the rule to see "missing".
3. **The check must run before anything uses the value.** Make the consumer depend on the validated object (here, the `DataSource` bean takes it as a parameter); otherwise it can use the raw value first.
4. **Only misconfiguration fails fast.** A dependency that's temporarily down (the database) shouldn't stop startup or kill the app: stay up, report not-ready, and recover.

Why it matters: in a rolling deploy, a new version that fails at startup never receives traffic, and the old version keeps running. A version that starts and fails later takes traffic down with it.

*In this project:* `UsersDbProperties(@NotBlank String password)` bound from `users.db.password: ${USERS_DB_PASSWORD:}`, and `DataSourceConfig` builds the pool from it. A missing password now fails with `Property: users.db.password, Value: "", Reason: must not be blank` instead of "password authentication failed".

*Follow-up an interviewer might ask:* "What about values you can only check at runtime, like whether the database is reachable?" → Those aren't config errors. They go in readiness health checks: the instance stays up but gets no traffic until the dependency is back.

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
| 2026-11-18 | Postgres 17 container crashed: *"database files are incompatible with server … initialized by PostgreSQL version 15"*, after logging *"Skipping initialization"* | Compose names volumes `<folder>_<volume>`. An old compose file (deleted, never committed) used `postgres:15` with the same volume name `postgres_data` in the same folder, so the new file **reused** `distributed-ecommerce-platform_postgres_data`. Postgres saw existing data, skipped init, and refused to start because major versions change the on-disk format. | `docker compose down -v` (the old volume held no real data), then `up -d` | Deleting a compose file never deletes its volumes. Check `docker volume ls` when a fresh setup behaves like an old one. Major-version upgrades need `pg_upgrade` or dump/restore. |
| 2026-11-18 | Init script failed: `syntax error at or near ":"` at `CREATE ROLE users_svc LOGIN PASSWORD :'users_db_pwd'` | `environment:` had `USER_DB_PASSWORD` (missing `S`) on the left side, so the container never got `USERS_DB_PASSWORD`. `\getenv` **silently** did nothing, and `psql` left the unset `:'users_db_pwd'` as literal text, so the error surfaced in the SQL file, not the compose file. | Fixed the name, then `down -v` (a failed init leaves a half-initialized volume that skips init on every restart) and `up -d` | An env var's name must match in three places: `.env`, the left side of `environment:`, and `\getenv`. Silent failures move the error away from its cause, so trace back to where the input came from. Check what a container actually got: `docker compose run --rm postgres env \| cut -d= -f1` |
| 2026-11-21 | `make reset`: typing `n` (or anything except Enter) would have **deleted all data** | Two bugs. (1) I wrote the shell expression `${answer#[Nn]}` with a single `$`, so **Make** treated it as a Make variable named `answer#[Nn]` and replaced it with an empty string before the shell ran. The check became "is the answer non-empty?". (2) Even if escaped correctly, `${answer#[Nn]}` tests for a leading **n**, so the logic was inverted. | Rewrote it to default to "no": `[ "$$answer" = "y" ] \|\| { echo "Reset cancelled."; exit 1; }`, so only an explicit `y` proceeds | Every layer that uses `$` (Make, host shell, container shell) needs its own escaping. **Always dry-run with `make -n <target>`** before running anything destructive. Destructive confirmations should default to "no". |
| 2026-11-21 | `users_svc` could connect to `products_db` and `orders_db`, although each service had its own role and database | Every new Postgres database grants `CONNECT` + `TEMPORARY` to `PUBLIC` (all roles) by default. Privileges live on the **database's ACL**, and an **empty** ACL means "defaults apply", which `\l` doesn't display, so it looked fine. On Day 2 I'd only tested that each role could reach its **own** database. | `REVOKE ALL ON DATABASE <db> FROM PUBLIC;` for each database in the init script, then `make reset`. Added `make verify-isolation` to check all 9 role/database combinations. | Least privilege is about what the **defaults** already grant, not just what you grant. Test the **negative** case, and check both directions so the test can't pass when everything is down. |
| 2026-11-24 | `gradle wrapper` failed: *"Directory … does not contain a Gradle build"* | Since Gradle 9, a directory must have a **settings file** before any task can run, including `wrapper`. Initialization (phase 1) reads `settings.gradle.kts`, and without it there's no build. | Wrote `settings.gradle.kts` first, then generated the wrapper. Did **not** run the suggested `gradle init` (it generates a sample project). | Read the `* What went wrong:` line. The `* Try:` suggestions are generic. |
| 2026-11-24 | `./gradlew javaToolchains` listed an invalid JDK failing with *"error 86: Bad CPU type in executable"* | The obsolete **Java 8 browser plugin** (`/Library/Internet Plug-Ins/JavaAppletPlugin.plugin`) is an **x86_64 (Intel)** binary. This Mac is **Apple Silicon (aarch64)**, so macOS can't run it, but still reports it as a Java installation. | Harmless (Gradle skips it). Removing the plugin silences the warning and removes unmaintained software. | Exit code 86 = wrong CPU architecture. `javaToolchains` shows exactly which JDKs Gradle sees and where they came from. |
| 2026-11-24 | A suggested `gradle.properties` used comments at the end of lines (`org.gradle.caching=true  # note`) | In `.properties` files, `#` only starts a comment **at the beginning of a line**. The value would have been the whole string `true  # note`, not `true`, so each feature would have **silently stayed off**. | Moved every comment to its own line. Verified with two `./gradlew help` runs: the second printed **"Reusing configuration cache."** | Silent config: confirm the **effect**, not just the absence of errors. |
| 2026-12-01 | users-service failed to start: *"Failed to configure a DataSource … Failed to determine a suitable driver class"* | The datasource URL said `jdbc:postgres://…`. Spring picks the JDBC driver **from the URL prefix**, and only `jdbc:postgresql:` maps to the Postgres driver. The log's bean chain (`entityManagerFactory → flyway → dataSource`) showed the DataSource as the **innermost** failure; JPA and Flyway only failed because of it. | Changed the URL to `jdbc:postgresql://localhost:5432/users_db` | Read the innermost failure in the bean chain. JDBC URLs use `postgresql`, unlike Node's `postgres://`. The "Action" suggestions in the failure box are generic. |
| 2026-12-01 | `show-details` for the health endpoint had no effect, and there was **no error** | Wrote `management.endpoints.health.show-details`. `endpoints` (plural) is the group for **all** endpoints; per-endpoint settings live under **`management.endpoint.health`** (singular). Spring Boot **silently ignores unknown properties**. | Moved it to `management.endpoint.health.show-details: always` (and dropped the nonexistent `enabled`). Verified by the `db` component appearing in `/actuator/health`. | Unknown Spring properties fail silently, so verify the effect. IntelliJ (Ultimate) highlights unknown properties. |
| 2026-12-01 | Break test: running without `USERS_DB_PASSWORD` failed with *"password authentication failed for user users_svc"*, which suggests a **wrong** password, not a **missing** one | Spring Boot leaves an **unresolved placeholder as literal text**, so it sent the string `${USERS_DB_PASSWORD}` as the password (the same pattern as `psql` leaving `:'var'` as literal text on Day 2) | Expected for the test. Planned **validated configuration** (`@ConfigurationProperties` + `@Validated` + `@NotBlank`) for Week 2, so the error names the missing variable. | It still **failed fast at startup** (good), but a misleading message costs debugging time. After a config change, "auth failed" may mean the variable never reached the process. |
| 2026-12-02 | `Clock.systemUTC()`: *"The method systemUTC() is undefined for the type Clock"* | The IDE's auto-import picked `io.micrometer.core.instrument.Clock` (Micrometer's metrics clock), not `java.time.Clock`. Micrometer is on the classpath as a **transitive dependency** of the Actuator starter. Same simple name, completely different class. | `import java.time.Clock;` | A class's identity is its **fully qualified name**. Check auto-imports, especially for common names. Registered as a bean, the wrong `Clock` could even have replaced Micrometer's own (`@ConditionalOnMissingBean`). |
| 2026-12-02 | VS Code: *"The import java.time cannot be resolved"*, then the Java extension crashed on restart (*"AssertionFailedException: null argument"*). `./gradlew compileJava` succeeded. | (1) **GUI apps don't read `~/.zshrc`**, so VS Code never saw SDKMAN's JDK 21 and the project had no JDK at all. (2) The extension scanned every Java install and tried to run the old Intel-only Java 8 browser plugin, which failed with error 86 and crashed the language server. Found in the extension's log (`…/redhat.java/jdt_ws/.metadata/.log`). | Set `java.configuration.runtimes` to SDKMAN's `current` JDK in `.vscode/settings.json`, deleted the applet plugin with `sudo rm -rf`, cleaned the language server workspace. Moved to IntelliJ, which imports the Gradle toolchain directly. | **When the IDE and the build disagree, trust the build.** The Day 4 "harmless" plugin wasn't harmless to every tool. Read the tool's own log for the real cause. |
| 2026-12-02 | `make run-users`: *"password authentication failed for user users_svc"* again, with a correct `.env` | A trailing `\` after the echo joined the two recipe lines into `echo "Running users service..." set -a; . ./.env; …`, so **`echo` printed `set -a`** instead of running it. The variables were sourced but **not exported**, so the Gradle and Java processes never got `USERS_DB_PASSWORD`, and Spring sent the literal placeholder. Clue: the first output line, `Running users service... set -a`. | Put the echo on its own recipe line (it needs nothing from the next line). Verified with `make -n run-users`. | `\` joins lines; `;` separates commands. **Read the first line of output, not just the error at the bottom.** Same symptom as Day 5's missing-password test, same cause: the variable never reached the process. |
| 2026-12-04 | A LinkedIn commenter asked whether every **new** service database starts locked down. Answering it exposed a gap: `make verify-isolation` would **not** catch a new database missing its `REVOKE` | The test loops over **hardcoded** role and database lists. A database added to the init script but not to the test is never checked, and the test still passes. Adding a service means updating two places, and nothing catches forgetting one. | **Planned for Week 5** (rescheduled from Week 2 on 2026-12-05: no new databases arrive before then, and the two-role change in Week 5 requires rewriting the test anyway): discover databases from `pg_database` instead of a hardcoded list, and add a SQL check that fails if `PUBLIC` still has privileges on any service database (an empty ACL counts). | **A test only protects what it knows about.** Derive a test's inputs from the real system, not from a list that has to be kept in sync by hand. Explaining your work publicly is a review: the question found a gap I'd missed. |
| 2026-12-07 | Code review: both controller methods wrapped everything in `try/catch (Exception e)` → `400 Bad Request` | `new URI(String)` throws a **checked** `URISyntaxException`, so the compiler forced handling it, and the catch-all spread to both methods. The result: every failure (my bugs, a future DB outage) would tell the client *they* made a mistake, and the error would vanish with no log. | Removed both blocks. Built the URI without a checked exception. Errors now propagate, to be handled centrally by `@RestControllerAdvice` (Week 2, Day 4). | **Only catch what you can handle.** A client error is 4xx; a server failure is 5xx and must be logged. Spring already returns 400 for invalid path variables before the method runs. |
| 2026-12-07 | `Location` header pointed at the wrong URL: `/api/v1/api/v1/users/<id>` | `new URI("api/v1/users/" + id)` had **no leading slash**, so it's a *relative* reference, and clients resolve it against the request URL `/api/v1/users` | `ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri()` → an absolute `http://localhost:8080/api/v1/users/<id>` | Check headers with `curl -i`, not just the body. Build URLs from the request instead of concatenating strings. |
| 2026-12-08 | `fullName` length limit didn't work as expected with `@Max(100)` | `@Max` checks a **numeric value**, not a length. On a `String`, Hibernate Validator tries to parse it as a number, so a normal name doesn't parse and is rejected. The compiler doesn't check which constraint fits which type, so there was no error until runtime. | `@Size(max = 100)` | `@Size` = length (strings, collections); `@Min`/`@Max` = numeric values. Constraint mistakes compile fine, so test each rule with a request that should pass **and** one that should fail. |
| 2026-12-08 | Break test: with `@NotBlank` on the password, a missing `USERS_DB_PASSWORD` still failed with *"password authentication failed"* | `users.db.password: ${USERS_DB_PASSWORD}` had no default, so Spring left the placeholder as **literal text**: a 20-character string, which is not blank. The validation ran and passed. | Empty default: `${USERS_DB_PASSWORD:}`. Missing now becomes `""`, which `@NotBlank` rejects. | The same root cause as Week 1, Day 5. A rule only catches "missing" if missing actually looks like a violation. |
| 2026-12-08 | With the empty default, startup still reached Postgres first: *"no password was provided"*, and no validation error | Validation runs only when Spring **creates** the record. JPA's `entityManagerFactory` is created early (a `LoadTimeWeaverAware` bean) and pulls in Flyway, which pulls in the `DataSource`, which connects. Nothing depended on the record, so it was created later. | `DataSourceConfig`: my own `HikariDataSource` bean that takes `UsersDbProperties` as a parameter, so Spring must validate it first. My bean replaces the auto-configured one (`@ConditionalOnMissingBean`), and `@ConfigurationProperties("spring.datasource.hikari")` keeps the Hikari settings. Startup now fails with a box naming `users.db.password`. | **A validation gate only protects what passes through it.** Make the consumer depend on the validated object. Read the stack trace bottom-up to see the real creation order. |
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
| | | | |

Coming up: JPA/Hibernate, Flyway migrations, JWT/JWKS, RBAC, optimistic locking, cache-aside, idempotency, transactional outbox, circuit breaker, consumer groups, DLQ, RED metrics, distributed tracing, saga, CQRS.

---

## LinkedIn

### Post archive

| Week | Topic | Link | Reactions | Comments | What resonated |
|---|---|---|---|---|---|
| 1 | Postgres `PUBLIC` defaults broke per-service DB isolation; fixed with `REVOKE ALL` + a two-way negative test | [Post](https://www.linkedin.com/feed/update/urn:li:activity:7534624856030564353/) (2026-12-04) | | | _(fill in after a few days)_ |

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
- [ ] *Designing Data-Intensive Applications*, Martin Kleppmann: chapters 5, 7, 9 and 11 alongside Phases 3–4
- [ ] [Google SRE book](https://sre.google/sre-book/), chapters 6, 21 and 22 (Week 15)

---

*Last updated: 2026-12-10 · Current: Week 2, Day 3 done → next: Week 2, Day 4 (global error handling: `@RestControllerAdvice` + `ProblemDetail`, so 400s name the failing field). Post #1 published 2026-12-04; fill in its reactions/comments in the archive.*
