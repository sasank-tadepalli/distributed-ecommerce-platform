# Gradle

The build tool for every service: it compiles, tests, packages and runs them. The repo is one **multi-project build**: the root holds shared settings, and each service is a subproject.

## Gradle for a Node developer
| Gradle | npm equivalent | Purpose |
|---|---|---|
| `build.gradle.kts` | `package.json` (deps + scripts) | Plugins, dependencies and config for **one** project |
| `settings.gradle.kts` | `"workspaces"` in a root `package.json` | Which projects belong to the build |
| `gradle/libs.versions.toml` | a shared versions file (pnpm catalog) | **One place** for all dependency and plugin versions |
| `./gradlew` (wrapper) | `.nvmrc` + corepack | Pins the exact Gradle version and downloads it automatically |
| tasks (`build`, `test`, `bootRun`) | `npm run …` | Things Gradle can do |
| `~/.gradle/caches` | `node_modules` (shared across projects) | Downloaded dependencies |

`.kts` = **Kotlin script**: typed, with autocomplete and compile-time errors in IntelliJ. (`build.gradle` without `.kts` is the older, untyped Groovy DSL.)

## How a build runs
**Tasks form a dependency graph and are incremental.** `./gradlew build` runs `compileJava → test → jar …` in order. If inputs haven't changed, a task is **UP-TO-DATE** and skipped.

**Three phases**, which explain many confusing errors:
1. **Initialization:** read `settings.gradle.kts` to find out which projects exist.
2. **Configuration:** evaluate every `build.gradle.kts` to build the task graph. **No tasks run yet.**
3. **Execution:** run only the tasks that are needed.

⚠️ Since Gradle 9, a directory **must have a settings file** to run *any* task, even `gradle wrapper`. Otherwise: *"does not contain a Gradle build"*. Create `settings.gradle.kts` first. Don't run `gradle init` unless you want a generated sample project.

## The wrapper
```
gradlew, gradlew.bat                      ← run these instead of `gradle`
gradle/wrapper/gradle-wrapper.jar         ← tiny bootstrapper (MUST be committed)
gradle/wrapper/gradle-wrapper.properties  ← distributionUrl = which Gradle version
```
- Install Gradle globally **once**, only to generate it: `gradle wrapper --gradle-version 9.9.2 --distribution-type bin`. After that, always use `./gradlew`.
- First run on a fresh machine: the jar reads `distributionUrl`, downloads that Gradle into `~/.gradle/wrapper/dists/`, and runs it. Only Java is needed beforehand.
- Upgrade later with `./gradlew wrapper --gradle-version <new>`.

> 🎯 **Interview:** the wrapper makes builds reproducible (same Gradle everywhere), but it's a **committed binary that everyone executes**, so it's a supply-chain target. Mitigations: `distributionSha256Sum` in the properties file, and validating the jar in CI (`gradle/actions/wrapper-validation`).

### Line endings (`.gitattributes`)
`gradlew` is a shell script. If it's checked out with Windows line endings (CRLF), it fails on Mac/Linux with `bad interpreter`. Pin it:
```
/gradlew  text eol=lf
*.bat     text eol=crlf
*.jar     binary
```

## Choosing a Gradle version
- **Stable** = plain `major.minor.patch` (`9.9.2`). Avoid `-rc-N`, `-milestone-N` and nightlies. Always take the latest patch.
- Find it at [gradle.org/releases](https://gradle.org/releases), or `curl -s https://services.gradle.org/versions/current`.
- **Check compatibility**, not just stability: the Spring Boot docs (*System Requirements*) list the supported Gradle versions. The wrapper in a start.spring.io project is a tested reference.

## Java toolchains + the foojay resolver
```kotlin
java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }
```
Gradle compiles with Java 21 **whatever `JAVA_HOME` says**. To find a JDK, it:
1. looks on the machine (SDKMAN, `/Library/Java`, IntelliJ's JDKs, `JAVA_HOME`)
2. if there's no match, **downloads one**, but only if a **toolchain resolver** is configured

**foojay** (*Friends of OpenJDK*) runs the Disco API, a catalog of every JDK distribution. The `foojay-resolver-convention` plugin lets Gradle download a missing JDK into `~/.gradle/jdks/`. It goes in **`settings.gradle.kts`**, because it applies to the whole build and must be available before projects are configured:
```kotlin
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
```
- Why: CI runners, teammates and new laptops get the right JDK automatically.
- Trade-off: it downloads executables at build time from a third party. Strict CI often sets `org.gradle.java.installations.auto-download=false` and installs the JDK in a controlled step.
- Pin the vendor too, if needed: `vendor = JvmVendorSpec.ADOPTIUM`.

**Toolchain ≠ the JVM running Gradle.** The toolchain compiles your code, while Gradle itself runs on `JAVA_HOME` unless pinned with `./gradlew updateDaemonJvm --jvm-version=21` (creates `gradle/gradle-daemon-jvm.properties`).

### Reading `./gradlew javaToolchains`
It lists every JDK Gradle found, with its source ("Detected by: Current JVM", "MacOS java_home"…), and whether auto-detect and auto-download are on.

My machine showed an **invalid** one: the obsolete **Java 8 browser plugin** (`/Library/Internet Plug-Ins/JavaAppletPlugin.plugin`), failing with **error 86 "Bad CPU type in executable"**. It's an **x86_64 (Intel)** binary, and this Mac is **Apple Silicon (aarch64)** without Rosetta. It's harmless, but it's an unmaintained security liability, so uninstall it.

## Version catalog (`gradle/libs.versions.toml`)
```toml
[versions]
spring-boot = "4.2.0"

[plugins]
spring-boot = { id = "org.springframework.boot", version.ref = "spring-boot" }

[libraries]
# e.g. testcontainers-postgresql = { module = "org.testcontainers:postgresql", version.ref = "testcontainers" }
```
Used as `alias(libs.plugins.spring.boot)`: dashes become dots, and it's **type-safe**, so a typo is a compile error. Upgrading a version for every service is a one-line change.

## The `apply false` pattern
```kotlin
// root build.gradle.kts
plugins {
    alias(libs.plugins.spring.boot) apply false
    alias(libs.plugins.spring.dependency.management) apply false
}
```
**Declare** plugins once at the root (loaded once, which avoids class-loading conflicts between subprojects) without **applying** them. The root isn't a Spring app; each service applies what it needs.

## Shared config: not `subprojects {}`
Old tutorials use `allprojects {}` / `subprojects {}` in the root. **Modern Gradle discourages it**: it couples projects and breaks the configuration cache. Use **convention plugins** in a `build-logic/` folder instead (planned for Week 6, when products-service creates real duplication).

## `gradle.properties` (build performance)
```properties
# Reuse task outputs from previous builds (also across branches)
org.gradle.caching=true
# Build independent subprojects in parallel
org.gradle.parallel=true
# Skip the configuration phase when build scripts haven't changed
org.gradle.configuration-cache=true
```
⚠️ **`.properties` files have no inline comments.** `#` only starts a comment at the **beginning** of a line. `org.gradle.caching=true  # note` sets the value to the whole string `true  # note`, so the feature silently stays off. (Same rule as `.gitignore`.)

Check that it took effect: run `./gradlew help` twice. The second run should print **"Reusing configuration cache."**

## Useful commands
```bash
./gradlew --version          # Gradle version + the JVM running it
./gradlew projects           # project hierarchy
./gradlew tasks              # available tasks
./gradlew javaToolchains     # JDKs Gradle can see
./gradlew help               # quick full build check
./gradlew build --scan       # detailed online build report (asks before uploading)
```
When reading errors, the line under **`* What went wrong:`** is the actual problem. The `* Try:` suggestions are generic.
