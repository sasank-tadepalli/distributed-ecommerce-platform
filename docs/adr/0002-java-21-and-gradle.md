# 0002. Java 21 (Temurin) and Gradle with the Kotlin DSL, with every version pinned

- Status: Accepted
- Date: 2026-12-04 (decided 2026-11-15 and 2026-11-24, recorded at the end of Week 1)

## Context
Before this project, the machine had **Java 19**, a non-LTS release whose security updates ended about six months after it shipped. It also had an obsolete Intel-only Java 8 browser plugin that can't run on Apple Silicon.

The project's goals (learning modern backend development and preparing for backend interviews) mean the stack should match what companies run in production today. Companies run **LTS** Java releases, mostly 17 and 21. **Spring Boot 4 requires Java 17 or later.**

The repo is a monorepo with several services, so the build tool must handle a **multi-project build** well. Because everything has to work the same on any machine and in CI, **every tool and dependency version must be pinned**.

## Decision
- **Java 21 LTS**, using the **Eclipse Temurin** distribution, installed with **SDKMAN** (a version manager, like `nvm` for Node). Temurin is a free, certified OpenJDK build with no licensing questions. Java 21 is the most widely deployed LTS, and it adds records, pattern matching for `switch`, and virtual threads.
- **Gradle 9.9.2 with the Kotlin DSL**, as one multi-project build at the repo root, with each service as a subproject. The Kotlin DSL makes build files statically typed, so the IDE can autocomplete them and catch mistakes at compile time.
- **Pin every layer** for reproducible builds:

| Layer | Pins | Where |
|---|---|---|
| Wrapper | The Gradle version (9.9.2), downloaded automatically | `gradle/wrapper/gradle-wrapper.properties` |
| Daemon JVM criteria | The JVM that runs Gradle (21) | `gradle/gradle-daemon-jvm.properties` |
| Toolchain + foojay resolver | The JDK that compiles and tests the code (21), downloaded if missing | each service's `build.gradle.kts`, `settings.gradle.kts` |
| Version catalog | Plugin versions (Spring Boot 4.2.0, dependency management) | `gradle/libs.versions.toml` |
| Spring Boot BOM | Library versions, tested together by the Spring team | applied by the dependency-management plugin |

## Alternatives considered
- **Java 17.** Still very common in production. But 21 is also a mature LTS, adds virtual threads and modern pattern matching, and a new project should start on a current LTS.
- **Java 25.** The newest LTS (September 2025), and also a reasonable choice. 21 was chosen because it's the most widely deployed LTS today, with the most settled tooling and documentation. Upgrading from 21 to 25 later is a small step.
- **Maven.** Simpler, with a fixed lifecycle and declarative XML, easier to learn, and the most widely used Java build tool overall. Gradle was chosen for faster builds (incremental builds, build cache, configuration cache), better multi-project support for a monorepo, and its wide use at large tech companies (Android, LinkedIn, Netflix).
- **Gradle with the Groovy DSL.** Dynamically typed, so IDE support is weaker and mistakes only show up when the build runs. The Kotlin DSL has been Gradle's default for new builds since 8.2.

## Consequences
What gets easier:
- **Reproducible builds:** a fresh clone (or CI) only needs a JDK to run `./gradlew build`, and the wrapper and toolchains bring the exact versions.
- **Fast builds** as services are added, thanks to caching, parallel execution and the configuration cache.
- **Upgrades are one reviewed change:** bumping Spring Boot in the catalog upgrades the whole tested set of libraries.
- Modern Java features and a stack that matches production at the companies I'm targeting.

What gets harder, and what I now have to live with:
- **Gradle has a steeper learning curve than Maven** (build phases, settings files, toolchains), and its flexibility lets build scripts become complex. Mitigation: shared configuration through convention plugins (Week 6), not `subprojects {}`.
- **Supply-chain risk:** the committed `gradle-wrapper.jar` runs on every machine, and the wrapper downloads Gradle from a URL in the repo. Mitigations: `distributionSha256Sum` and wrapper validation in CI (Week 14).
- **Gradle major upgrades can break plugins**, so upgrades need testing.
- **The Kotlin DSL compiles more slowly** than Groovy the first time a build is configured.
- **Java 21 isn't the newest LTS**, so an upgrade to 25 is ahead at some point.
