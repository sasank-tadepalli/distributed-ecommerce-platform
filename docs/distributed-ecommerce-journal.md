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
| 0 | 1 | Foundations: Java 21, repo skeleton, Gradle, Postgres in compose | 🟡 In progress | |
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
| 5 | | | | |
| 6 | | | | |
| 7 | | | | |

**Week summary:** _(Sunday: 3–5 sentences. What's working, what was hard, what's next.)_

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
| | | | | |

---

## Decisions log

Significant decisions also get a full ADR in [docs/adr](adr/).

| Date | Decision | Why | Alternatives considered | ADR |
|---|---|---|---|---|
| 2026-11-15 | Build one service deeply first (users), then add the others | Learn Spring, JPA, security and testing before adding network complexity | All services in parallel; modular monolith first | _to write_ |
| 2026-11-15 | Java 21 + Gradle (Kotlin DSL) | 21 is the most widely used LTS; Gradle is common at large tech companies | Java 25; Maven | _to write_ |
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
| | | | |

Coming up: dependency injection, JPA/Hibernate, Flyway migrations, JWT/JWKS, RBAC, optimistic locking, cache-aside, idempotency, transactional outbox, circuit breaker, consumer groups, DLQ, RED metrics, distributed tracing, saga, CQRS.

---

## LinkedIn

### Post archive

| Week | Topic | Link | Reactions | Comments | What resonated |
|---|---|---|---|---|---|
| 1 | | | | | |

### Post formula
1. **Hook:** one surprising line or problem ("I wrote zero lines of Java on Day 1 of my Java project. Here's why.")
2. **What I built or broke** this week, in 2–3 sentences
3. **One concept** explained simply, ideally with a diagram or 5-line code snippet
4. **One lesson** I'd tell someone starting out
5. **What's next** + 3–5 hashtags

Keep it to 150–250 words. Write it from this week's session log and problems table.

### Week 1 draft
_(Write on Sunday.)_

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

*Last updated: 2026-12-01 · Current: Week 1, Day 4 done (paused 11-25 → 11-30 for Thanksgiving) → next: Day 5 (generate users-service and connect it to `users_db`)*
