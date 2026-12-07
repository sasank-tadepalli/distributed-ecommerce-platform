# Spring Core: Dependency Injection

## Inversion of Control (IoC) and Dependency Injection (DI)
In Node, a module builds or `require`s its own dependencies:
```js
const clock = require('./clock');          // the module decides what it gets
```
In Spring, a class only **declares** what it needs in its constructor, and the **container** (the `ApplicationContext`) creates the objects and passes them in:
```java
public InfoService(Clock clock) { ... }    // "I need a Clock"; Spring decides which one
```
- **IoC:** the framework controls object creation and wiring, not your code.
- **DI:** the technique, where dependencies are handed in from outside.
- **Bean:** an object created and managed by the container.

**Why it exists:** classes depend on what they need, not on how to build it. So you can swap implementations (a real clock in production, a fixed clock in tests) without changing the class, and every piece can be tested in isolation.

## How Spring finds beans
1. **Component scanning:** `@SpringBootApplication` scans **its own package and every package below it**. A class outside that tree (e.g. `io.github.other`) is never found.
2. **Stereotype annotations** mark a class to become a bean:

| Annotation | Use for | Extra behavior |
|---|---|---|
| `@RestController` | HTTP endpoints | Return values become the JSON response body |
| `@Service` | Business logic | None; it documents the role |
| `@Repository` | Data access | Translates DB exceptions into Spring's exception hierarchy |
| `@Component` | Anything else | The generic version; the others are specializations of it |
| `@Configuration` | Classes holding `@Bean` methods | |

3. **`@Bean` methods** register objects of classes **you don't own** and so can't annotate (e.g. `java.time.Clock` from the JDK):
```java
@Configuration
public class ClockConfig {
    @Bean
    public Clock clock() { return Clock.systemUTC(); }
}
```

## Constructor injection (the default to use)
```java
@Service
public class InfoService {
    private final Clock clock;
    private final String serviceName;

    public InfoService(Clock clock, @Value("${spring.application.name}") String serviceName) {
        this.clock = clock;
        this.serviceName = serviceName;
    }
}
```
- With **one constructor**, no `@Autowired` is needed.
- Fields are **`final`**: set once, never reassigned, and the object is never half-built.
- Dependencies are **visible** in the constructor. Too many parameters is a signal the class does too much.
- **Testable without Spring:** `new InfoService(Clock.fixed(...), "users-service")`.
- `@Value("${...}")` injects a config property. (Week 2: typed, validated config with `@ConfigurationProperties`.)

**Avoid field injection** (`@Autowired private Clock clock;`): the field can't be `final`, dependencies are hidden, and a test can't set them without Spring or reflection.

> 🎯 **Interview:** "Why constructor injection over field injection?" → Immutability (`final` fields), explicit required dependencies, fails at construction if something is missing, and plain unit tests with `new`.

## A missing bean fails at startup
Experiment: remove `@Service` from `InfoService`.
```
Parameter 0 of constructor in InfoController required a bean of type 'InfoService' that could not be found.
Action: Consider defining a bean of type 'InfoService' in your configuration.
```
Without the annotation, scanning skips the class, so the controller's constructor can't be satisfied and **the app refuses to start**. In Node, a missing dependency often surfaces as `undefined` on the first request in production. Spring catches it at startup (fail fast).

## Beans are singletons, so they must be stateless
Experiment: a `System.out.println` in the `InfoService` constructor prints **once, at startup**, no matter how many requests arrive.
- By default there is **one instance per bean**, created **eagerly** at startup.
- Tomcat handles each request on its **own thread** (a pool of about 200), so **many threads use the same instance at the same time**.
- A field holding per-request data (e.g. `private String currentUser`) would be overwritten by concurrent requests: a **race condition**, where one user can see another user's data.
- Rule: singleton fields hold only **dependencies and config** (`final`, set once). Per-request data lives in **parameters and local variables**, which belong to each thread's own stack.

> 🎯 **Interview:** "Is a Spring service thread-safe?" → Only if it's stateless. One instance serves all request threads concurrently, so mutable instance fields are shared state.

## Life of a request
```
curl → Tomcat (thread from its pool) → DispatcherServlet → matches @GetMapping → InfoController.info()
     → InfoService.currentInfo() → returns a record → Jackson serializes it to JSON → response
```
- `DispatcherServlet` is Spring MVC's **front controller**: one entry point that routes every request to the right handler method. (Express equivalent: the router.)
- `@RequestMapping("/api/v1")` on the class + `@GetMapping("/info")` on the method → `GET /api/v1/info`.
- **Records make good DTOs** (response shapes): immutable, and Jackson serializes their components as JSON fields.

## Layered architecture
```
HTTP ─▶ Controller ─▶ Service ─▶ Repository ─▶ storage (a Map in Week 2, Postgres from Week 3)
```
| Layer | Its job | Never does |
|---|---|---|
| **Controller** | HTTP only: read the request, call the service, choose the status code, return a DTO | Business rules, data access |
| **Service** | Business rules ("emails are unique", "set `createdAt`"), later transactions | Anything HTTP (status codes, headers) |
| **Repository** | Store and find data | Business decisions |

- **Dependencies only point downward.** A controller never calls a repository.
- **Why:** each layer changes independently. In Week 3, the in-memory map is replaced by Postgres, and **only the repository changes**. Each layer can also be tested alone.
- Express equivalent: `routes/` → `services/` → `db/`.

## Shared state in a singleton must be thread-safe
"Beans must be stateless" means no **per-request** state. A repository's storage is **deliberately shared** application state, so it must be **thread-safe**:
```java
private final Map<UUID, User> users = new ConcurrentHashMap<>();
```
- `ConcurrentHashMap`, not `HashMap`: a `HashMap` written by two threads at once can lose entries or corrupt itself.
- `private final`: nothing else can touch or replace it, and `final` guarantees other threads see the initialized field.

## Interfaces only where there's a reason
The `UserService` + `UserServiceImpl` habit comes from older Spring, when proxies and mocks **required** interfaces. Today Spring proxies classes and Mockito mocks classes, so an interface with one implementation forever is just extra code. (If the best name you can find is `…Impl`, there's no real abstraction.)

**Rule:** add an interface when there is (or clearly will be) **more than one implementation**, or a boundary you want swappable.
- `UserService`: **no interface**. One implementation; the logic *is* the class.
- `UserRepository`: **interface**. The in-memory implementation is replaced by Spring Data JPA in Week 3, and Spring Data repositories are interfaces anyway. `JpaRepository` has the same `save`/`findById` signatures, so **`UserService` won't change**.
- The implementation (`InMemoryUserRepository`) is **package-private**: nothing outside the package can depend on it by accident.

## Don't catch exceptions you can't handle
```java
try { ... } catch (Exception e) { return ResponseEntity.badRequest().build(); }   // ❌
```
- It turns **your bugs into the client's fault**: an NPE or a DB outage becomes `400 Bad Request` instead of `500`.
- It **hides the error**: no log, no stack trace.
- Spring already returns 400 for real client errors it detects (e.g. `/users/abc` for a `UUID` path variable), before your method runs.

**Rule:** only catch what you can actually handle. Everything else propagates to **one central handler** (`@RestControllerAdvice`, Week 2 Day 4).

## Conventions used here
- **API versioning in the path:** `/api/v1/...`. A breaking change becomes `/v2` while old clients keep working.
- **Package by feature**, not by layer: `users/info/` holds the controller, service and DTO together; `users/config/` holds shared configuration. A feature can be read (or deleted) as one folder.
- **Controllers stay thin:** HTTP in and out only; logic lives in the service.
- **Inject a `Clock`** instead of calling `Instant.now()`, so time can be controlled in tests (see [testing.md](testing.md)).
