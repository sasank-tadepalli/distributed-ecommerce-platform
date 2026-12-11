# Spring Boot

## Spring Boot for an Express developer
| Express | Spring Boot |
|---|---|
| `const app = express(); app.listen(3000)` | `@SpringBootApplication` + `SpringApplication.run(...)`. Embedded Tomcat on **8080** |
| `npm install` and wire each piece yourself | **Starters** + **auto-configuration** wire things for you |
| `dotenv` + `process.env` | `application.yaml` + `${ENV_VAR}` placeholders |
| A hand-written `GET /health` | **Actuator**: `/actuator/health` for free |

## Starters
Bundles of dependencies for one capability. `spring-boot-starter-webmvc` = Spring MVC + Tomcat + Jackson (JSON).

**Spring Boot 4 split the starters into smaller modules:** the web starter is `spring-boot-starter-webmvc` (it was `spring-boot-starter-web` before Boot 4), and each feature has its own test starter (`-webmvc-test`, `-data-jpa-test`, …). **Trust what start.spring.io generates for the exact Boot version.**

Flyway also needs a database-specific module (`flyway-database-postgresql`), or it fails with *"Unsupported Database"*.

## Auto-configuration
At startup, Spring Boot checks **what's on the classpath** and **what's in the config**, then creates matching objects (**beans**):
- Postgres driver on the classpath + `spring.datasource.url` set → a **DataSource** (HikariCP pool)
- Flyway on the classpath → runs migrations at startup
- JPA on the classpath → an `EntityManagerFactory` (Hibernate)
- Actuator on the classpath → `/actuator/*` endpoints, with a `db` health check because a DataSource exists

When something "magically" appears, the answer is almost always *"a dependency is on the classpath, so an auto-configuration kicked in"*. To see every decision, run with `--debug`, which prints the **condition evaluation report**.

> 🎯 **Interview:** "How did Spring know to create a connection pool?" → Auto-configuration classes are **conditional**: they only apply when certain classes are on the classpath (`@ConditionalOnClass`) and certain properties are set, and only if you haven't defined that bean yourself (`@ConditionalOnMissingBean`). Your own beans always win.

## The BOM: why dependencies have no versions
Spring Boot publishes a **BOM** (Bill of Materials): a tested list of compatible versions for hundreds of libraries. The **dependency-management plugin** applies it, so `implementation(libs.postgresql)` with no version resolves to the version the Spring team tested with Boot 4.2.0. **Upgrading Spring Boot upgrades the whole set together.**
```bash
./gradlew :services:users-service:dependencies --configuration runtimeClasspath
# org.postgresql:postgresql -> 42.7.14     (-> = the version chosen)
```
In the version catalog, these libraries have **no `version.ref`**.

## Reading a startup failure
1. Find the **`APPLICATION FAILED TO START`** box, and read *Description* and *Reason*.
2. The long log line before it shows the **bean chain**. Read the **innermost** failure; everything above it failed because of it:
   ```
   entityManagerFactory (JPA) → needs flyway → needs dataSource → ❌ the real cause
   ```
   JPA depends on Flyway, because migrations must run before Hibernate validates the schema.
3. The *Action* suggestions are generic guesses (like Gradle's `* Try:`), so read them critically.

Bug I hit: `jdbc:postgres://…` → *"Failed to determine a suitable driver class"*. Spring picks the JDBC driver from the URL prefix, and the correct one is **`jdbc:postgresql:`**.

## Configuration: `application.yaml`
```yaml
spring:
  datasource:
    url: ${USERS_DB_URL:jdbc:postgresql://localhost:5432/users_db}   # env var, with a default after ':'
    username: ${USERS_DB_USERNAME:users_svc}
                                      # password: not here, see "Validated configuration" below
  jpa:
    hibernate:
      ddl-auto: validate      # Hibernate checks the schema, never changes it. Flyway owns the schema.
    open-in-view: false       # performance trap that's on by default (explained in Week 3)
management:
  endpoint:                   # singular: settings for ONE endpoint (plural "endpoints" = all of them)
    health:
      show-details: never     # safe default; the local profile sets "always"
users:
  db:
    password: ${USERS_DB_PASSWORD:}   # secret: no real default; empty so a missing value fails @NotBlank
```
- `ddl-auto: update` is a famous production footgun: Hibernate silently alters tables. Use `validate` and let Flyway do migrations.
- ⚠️ **Spring Boot silently ignores unknown properties.** `management.endpoints.health.show-details` (plural) does nothing and causes no error. Verify the effect (the `db` component must appear in health).

### Unresolved placeholders become literal text ⚠️
If `USERS_DB_PASSWORD` isn't set, Spring Boot **doesn't** report a missing variable. It leaves the placeholder as **literal text**, sends the password `${USERS_DB_PASSWORD}`, and fails with:
```
FATAL: password authentication failed for user "users_svc"
```
It's the same pattern as `psql` leaving `:'var'` as literal text (see [postgres.md](postgres.md)). After a config change, "password authentication failed" may mean **the variable never reached the process**.
**Good:** it still fails **at startup**, not later. **Better (done in Week 2, Day 3):** validated configuration, so the error names the missing value. See [Validated configuration](#validated-configuration-configurationproperties).

### JDBC URL anatomy
```
jdbc:postgresql://localhost:5432/users_db
└─┬┘ └───┬────┘   └──┬───┘ └┬┘  └──┬───┘
 JDBC  driver        host  port  database
```
**JDBC** = Java's standard database API. Each database ships a driver. Note `postgresql`, not `postgres` (unlike Node connection strings).

### Where config values live
| Kind of value | Where | Example |
|---|---|---|
| Same everywhere, not secret | Default in `application.yaml` | The local DB URL and username |
| Different per environment, not secret | That environment's config: `docker-compose.yml`, K8s ConfigMap | `USERS_DB_URL=jdbc:postgresql://postgres:5432/users_db` in Compose (Week 5); host = the **service name** |
| Secret | `.env` locally, a secrets manager in the cloud, **never** a default | `USERS_DB_PASSWORD` |

### Loading `.env` for a local run
Spring reads **environment variables**, not `.env` files:
```makefile
run-users: ## Load .env and run users-service
	@set -a; . ./.env; set +a; SPRING_PROFILES_ACTIVE=local ./gradlew :services:users-service:bootRun
```
`set -a` exports every variable defined after it, `. ./.env` (= `source`) defines them, and `set +a` turns auto-export back off. `VAR=value command` sets a variable for that one command only. `:services:users-service:bootRun` is a **task path**: project, then task.

## Profiles
A **profile** is a named set of config that applies only when active. `application.yaml` always loads; `application-local.yaml` loads **on top of it** when `local` is active, and its values win.

| Node | Spring Boot |
|---|---|
| `NODE_ENV=development` | `SPRING_PROFILES_ACTIVE=local` |
| `config/default.json` + `config/development.json` | `application.yaml` + `application-local.yaml` |

**Rule: the base file holds safe defaults for every environment, including production; profiles add dev conveniences.** That's *secure by default*: if someone forgets to set a profile in production, the app shows *less*, not more. Example: `show-details: never` in the base file, `always` in `local`.

Check which profile is active in the startup log: `The following 1 profile is active: "local"`.

**Precedence** (higher wins): command-line args (`--server.port=9090`) > environment variables (`SERVER_PORT`) > `application-<profile>.yaml` > `application.yaml`. Files hold defaults; the environment overrides them, so the same JAR runs everywhere.

**Relaxed binding:** env var names map to properties: uppercase, `_` for `.` (`SPRING_PROFILES_ACTIVE` → `spring.profiles.active`, `USERS_DB_PASSWORD` could bind `users.db.password`).

## Validated configuration (`@ConfigurationProperties`)
| | `@Value("${x}")` | `@ConfigurationProperties` |
|---|---|---|
| Shape | One value per annotation, scattered | A **typed record** for a group (`users.db.*`) |
| Validation | None | `@Validated` + Bean Validation |
| Failure | When that bean is created, with a generic message | At startup, with a report naming the property |
| Testing | Needs Spring | Just `new` the record |
| Node equivalent | `process.env.X` inline | A `zod`/`envalid`-validated config object |

```java
@Validated
@ConfigurationProperties(prefix = "users.db")
public record UsersDbProperties(@NotBlank String password) { }
```
Register records with `@ConfigurationPropertiesScan` on the application class (like component scanning, but for properties).

A missing password now fails like this:
```
Binding to target …UsersDbProperties failed:
    Property: users.db.password
    Value: ""
    Origin: class path resource [application.yaml] - 17:15
    Reason: must not be blank
```

### Two gaps I hit making it work ⚠️
1. **The literal placeholder passes `@NotBlank`.** With `${USERS_DB_PASSWORD}` and no default, a missing variable becomes the 20-character text `${USERS_DB_PASSWORD}`, which isn't blank. **Fix:** an empty default, `${USERS_DB_PASSWORD:}`, so missing becomes `""`.
2. **Validation ran too late.** Spring validates the record only when it **creates** it. JPA's `entityManagerFactory` is created early (it's a `LoadTimeWeaverAware` bean) and pulls in Flyway → `DataSource` → a connection attempt, before anything needs the record. **Fix:** make the `DataSource` depend on it:
   ```java
   @Bean
   @ConfigurationProperties("spring.datasource.hikari")      // keep binding Hikari settings
   public HikariDataSource dataSource(DataSourceProperties props, UsersDbProperties usersDb) {
       return props.initializeDataSourceBuilder()
               .type(HikariDataSource.class)
               .password(usersDb.password())
               .build();
   }
   ```
   My bean **replaces** the auto-configured one (`@ConditionalOnMissingBean`). Spring Boot 4 moved `DataSourceProperties` to `org.springframework.boot.jdbc.autoconfigure`.

**Lessons:** a rule only catches "missing" if missing actually violates it, and **a validation gate only protects what has to pass through it**.

> 🎯 **Interview:** "How do you make a missing config value fail fast?" → Bind it into a validated `@ConfigurationProperties` object, give secrets no real default, make sure the check runs before anything uses the value, and fail fast only on misconfiguration. A dependency outage should be handled by readiness, not by crashing.

## HikariCP (connection pool)
Opening a DB connection is expensive (TCP handshake, password auth, Postgres starts a backend process per connection). A **pool** opens connections once and **lends** them to requests, which **return** them instead of closing them. HikariCP is Spring Boot's default pool ("hikari" = *light* in Japanese). Node equivalent: `new Pool()` in node-postgres.

| Setting (`spring.datasource.hikari.*`) | Default | Meaning |
|---|---|---|
| `maximum-pool-size` | 10 | Max open connections |
| `minimum-idle` | = max | Connections kept open while idle |
| `connection-timeout` | 30 s | How long a request **waits** for a free connection |
| `max-lifetime` | 30 min | Retire connections before a firewall/DB drops them |
| `leak-detection-threshold` | off | Warn when code holds a connection too long |

- **Pool exhaustion:** all connections busy → requests queue → after 30 s: *"Connection is not available, request timed out after 30000ms"*. A classic incident: "slow, then everything fails", while the DB itself is fine.
- **Bigger isn't better:** Postgres runs only about as many queries at once as it has CPU cores. Start around `(cores × 2) + disks`.
- **Connections are shared and limited:** `max_connections` defaults to 100 across all services. **Total = instances × pool size.** Scaling a service multiplies its pool. Mitigations: `CONNECTION LIMIT` per role, or a proxy (PgBouncer, RDS Proxy).
- **Self-healing:** after a DB outage, Hikari replaces broken connections, so the app recovers without a restart.
- Metrics (Week 15): `hikaricp.connections.active`, `hikaricp.connections.pending`.

> 🎯 **Interview:** "When you scale a service horizontally, you multiply its connection pool. Instances × pool size must fit under the database's `max_connections`."

## Actuator health
`GET /actuator/health` → **200** when UP, **503** when DOWN. Load balancers and Kubernetes look **only at the HTTP code**.

| Component | Checks |
|---|---|
| `db` | Borrows a pooled connection and validates it (`isValid()`): proves app → DB connectivity end to end |
| `diskSpace` | Free disk above a threshold |
| `ping` | Always UP: the app answers HTTP |
| `livenessState` / `readinessState` | Groups for Kubernetes probes (see below) |

### Liveness vs readiness
| Probe | Question | Who acts on a failure | Action |
|---|---|---|---|
| **Readiness** | "Should I receive traffic?" | **Load balancer** / Service routing | Stops sending requests to this instance |
| **Liveness** | "Should I be restarted?" | **Orchestrator** (Kubernetes kubelet) | **Kills and restarts** the container |

- DB down → **not ready** (route traffic elsewhere), but **still alive**, because restarting doesn't fix the database.
- Spring Boot deliberately leaves the DB **out of** liveness. If it were in, a DB blip would restart **every instance at once**: cold starts on top of the outage, and all instances reconnecting simultaneously to a recovering DB (a **restart storm** + **thundering herd**).

> 🎯 **Interview:** "Never put dependency checks in a liveness probe. If the DB blips and liveness fails, Kubernetes restarts every instance at once and turns a blip into an outage."

## Fail fast vs degrade gracefully
| Situation | Right behavior | Seen in this project |
|---|---|---|
| **Misconfiguration** (missing or wrong password) | **Fail at startup.** Retrying can't fix it, and a failed deploy keeps the old version running | No password → startup failure |
| **Dependency outage** (DB down) | **Stay up**, report DOWN/not ready, **recover automatically** | `make down` → health DOWN (503); `make up` → UP, no restart |
