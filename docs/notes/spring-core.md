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

## Conventions used here
- **API versioning in the path:** `/api/v1/...`. A breaking change becomes `/v2` while old clients keep working.
- **Package by feature**, not by layer: `users/info/` holds the controller, service and DTO together; `users/config/` holds shared configuration. A feature can be read (or deleted) as one folder.
- **Controllers stay thin:** HTTP in and out only; logic lives in the service.
- **Inject a `Clock`** instead of calling `Instant.now()`, so time can be controlled in tests (see [testing.md](testing.md)).
