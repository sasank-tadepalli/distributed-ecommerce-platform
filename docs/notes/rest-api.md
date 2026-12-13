# REST API Design

## DTOs vs the domain model
Never expose an internal object (the domain model, later a JPA entity) as the API. Use separate request and response DTOs:

| | Controlled by | users-service example |
|---|---|---|
| **Request DTO** | The client | `CreateUserRequest(email, fullName)` |
| **Domain model** | The system, internal | `User(id, email, fullName, createdAt)`, later `passwordHash`, `status`… |
| **Response DTO** | You choose what to reveal | `UserResponse(id, email, fullName, createdAt)` |

Why:
- **Mass assignment protection:** the request DTO only *has* the fields a client may set. Experiment: POSTing `"id": "000…"` was **ignored**. The request has no `id` field, and Spring Boot configures Jackson to **ignore unknown JSON fields**, so the server generated its own ID.
- **No leaks:** a response DTO means fields like `passwordHash` (Week 4) can never be serialized by accident.
- **A stable contract:** internals can change without breaking API clients.

Mapping lives next to the shape it produces: `static UserResponse from(User user)`.

> 🎯 **Interview:** "Why not return your JPA entity from a controller?" → Mass assignment on input, leaking internal fields on output, coupling the API contract to the database schema, and (with JPA) lazy-loading surprises during serialization.

### Naming
Name DTOs by **role**, not pattern: `CreateUserRequest`, `UserResponse`, not `UserDto`. `UserDto` doesn't say whether it's input or output, and one class tends to get reused for both (bringing back mass assignment). A name says what something is **for**.

### Nested DTOs
Every nested object in a response is a DTO too, never an internal object. If the child is only used by one response, nest it as a record (automatically `static`), and let each level map itself:
```java
public record OrderResponse(UUID id, List<Line> lines) {
    public record Line(String sku, int quantity) {
        static Line from(OrderLine l) { return new Line(l.sku(), l.quantity()); }
    }
    public static OrderResponse from(Order o) {
        return new OrderResponse(o.id(), o.lines().stream().map(Line::from).toList());
    }
}
```
If several responses reuse a shape, make it a top-level `…Response` record. **Never share DTO classes between services**: each service defines its own shape (snapshots, not another service's DTO). Keep nesting to 2–3 levels.

### Package layout
Keep a feature's DTOs, model, controller, service and repository **flat in one package** (`users/user/`), with consistent suffixes (`*Request`, `*Response`, `*Service`…). Don't add `dto/` or `model/` subpackages:
- It's package-by-layer again, one level down.
- Java has **no subpackage visibility**: `user` and `user.dto` are unrelated packages, so everything would have to be `public`.

When a feature grows past ~15–20 files, split by **sub-feature** (`user/registration/`), not by layer.

## Status codes and `ResponseEntity`
| Endpoint | Success | Not found |
|---|---|---|
| `POST /api/v1/users` | **201 Created** + `Location` header + body | |
| `GET /api/v1/users/{id}` | **200 OK** + body | **404 Not Found** |

```java
URI location = ServletUriComponentsBuilder.fromCurrentRequest()
        .path("/{id}").buildAndExpand(user.id()).toUri();      // http://localhost:8080/api/v1/users/<id>
return ResponseEntity.created(location).body(UserResponse.from(user));

return userService.findById(id)
        .map(u -> ResponseEntity.ok(UserResponse.from(u)))
        .orElseGet(() -> ResponseEntity.notFound().build());
```
- `ResponseEntity` controls the status and headers; returning a plain object always means 200.
- `@RequestBody` → Jackson parses JSON into the record. `@PathVariable UUID id` → Spring converts the path segment, and an invalid UUID gets a 400 before the method runs.

⚠️ **Bug I hit:** `new URI("api/v1/users/" + id)`, with **no leading slash**, is a *relative* reference. Resolved against `/api/v1/users`, it becomes `/api/v1/api/v1/users/<id>`. Build the URL from the current request instead.

## Input validation (Bean Validation)
**Jakarta Bean Validation** declares rules as annotations on the request DTO, and **Hibernate Validator** implements them (it comes with `spring-boot-starter-validation`). It's like `zod`/`joi` in Node, but the rules live on the record itself:
```java
public record CreateUserRequest(
        @NotBlank @Email @Size(max = 254) String email,
        @NotBlank @Size(max = 100) String fullName
) { }

public ResponseEntity<UserResponse> create(@Valid @RequestBody CreateUserRequest request) { … }
```
- ⚠️ **The annotations do nothing without `@Valid`** on the parameter. With it, a failure throws `MethodArgumentNotValidException` **before the method runs**, and the client gets a 400.
- Import from `jakarta.validation`, not the old `javax.validation` (Spring Boot 3+).

| Annotation | Rejects | Use for |
|---|---|---|
| `@NotNull` | `null` | Non-strings (UUIDs, numbers, objects) |
| `@NotEmpty` | `null`, `""`, empty collections | Collections |
| `@NotBlank` | `null`, `""`, `"   "` | **Almost all text** |
| `@Size(min, max)` | Wrong **length** | Strings, collections |
| `@Min` / `@Max` / `@Positive` | Wrong **numeric value** | Numbers |
| `@Email` | Malformed email (lenient: `a@b` passes) | A sanity check, not a real verification |

⚠️ **Bug I hit:** `@Max(100)` on `fullName`. `@Max` checks a numeric *value*; on a `String`, Hibernate Validator tries to parse it as a number, so normal names are rejected. It compiled fine, because the compiler doesn't check which constraint fits which type. Use `@Size` for length, and test every rule with one passing and one failing request.

**The default 400 body hides the details** (`server.error.include-binding-errors=never`): it says "Bad Request" but not which field failed. It's a safe default, so errors don't leak internals. The details only appear in the server's `WARN` log. Fixed with `@RestControllerAdvice` + `ProblemDetail` (Week 2, Day 4).

**Validation ≠ normalization.** Validation accepts or rejects; normalization (trimming, lowercasing an email) *changes* data. It's a domain decision, so it goes in the service, and it must run before a uniqueness check.

### Where validation belongs
| Layer | Checks | Example |
|---|---|---|
| Controller | **Shape** of client input; stateless, fails fast | `@NotBlank`, `@Email`, `@Size` |
| Service | **Business rules** needing state or context; doesn't trust its caller (could be a Kafka consumer) | "Email already registered", "can't cancel a shipped order" |
| Database | **Invariants**; the only layer safe under concurrency | `NOT NULL`, `UNIQUE`, `CHECK`, foreign keys |

A service-level "SELECT, then INSERT" uniqueness check is a **check-then-act race**: two concurrent requests can both see "not found" and both insert. The `UNIQUE` constraint is the real guarantee; map its violation to **409 Conflict**.

> 🎯 **Interview:** "Where should validation happen?" → In every layer, each checking something different: shape at the edge, business rules in the service, invariants in the database. Only the database is safe under concurrency.

## Error responses (`ProblemDetail` + `@RestControllerAdvice`)

**RFC 9457 Problem Details** is the standard JSON error format, sent as `Content-Type: application/problem+json`:

| Field | Meaning | Example |
|---|---|---|
| `status` | The HTTP status, repeated in the body | `404` |
| `title` | Short summary of the error *type* | `"Not Found"` |
| `detail` | What went wrong *this time* | `"User 1111… was not found"` |
| `type` | A URI identifying the error type; omitted when it's the default `about:blank` | `https://errors.example.com/user-not-found` |
| `instance` | The URI of this occurrence. **Not filled in automatically** by this Spring version | `/api/v1/users/1111…` |
| *extensions* | Any extra field you add with `setProperty` | `errors: [{field, message}]` |

Spring's class is `ProblemDetail`. Return one from a handler and Spring sets the status and content type.

**One place maps exceptions to responses**, like Express's `(err, req, res, next)` error middleware:
```java
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    @ExceptionHandler(UserNotFoundException.class)            // specific → wins
    ProblemDetail handleUserNotFound(UserNotFoundException ex) {
        return ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, ex.getMessage());
    }

    @ExceptionHandler(Exception.class)                        // catch-all → last resort
    ProblemDetail handleUnexpected(Exception ex) {
        log.error("Unhandled exception", ex);                 // full stack trace, server side only
        return ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "An unexpected error occurred.");
    }
}
```
- **The most specific handler wins.** `Exception.class` only catches what nothing else matched.
- **Extending `ResponseEntityExceptionHandler`** handles Spring MVC's own exceptions (malformed JSON → 400, wrong method → 405, wrong content type → 415, failed `@Valid` → 400) as `ProblemDetail` for free. To customize one, **override** its method (e.g. `handleMethodArgumentNotValid` to add an `errors` array from `ex.getBindingResult().getFieldErrors()`). Don't write a second `@ExceptionHandler` for the same exception, because Spring rejects two handlers for one exception.
- **Handler parameters are limited** to what Spring can supply: the exception, `WebRequest`, `HttpServletRequest`, and a few others. ⚠️ An unsupported one (I added `HttpHeaders`) makes the handler itself fail, and Spring falls back to Boot's default error JSON. It looks as if your handler was ignored.

**Domain exceptions keep HTTP out of the service.** The service throws `UserNotFoundException` (unchecked, with a business-language message), and the advice decides it means 404. The same service can then be called from a Kafka consumer or a job.
- `getById(id)` **throws** when the user is missing: use it when absence is an error.
- `findById(id)` returns **`Optional`**: use it when absence is a normal outcome the caller must handle.
- `repository.findById(id).orElseThrow(() -> new UserNotFoundException(id))` turns one into the other.

**What to log**

| Status | Whose fault | Log | Response body |
|---|---|---|---|
| 4xx | The client's | Nothing, or `debug`/`info`. Track the rate as a metric | Specific and actionable (which field, which id) |
| 5xx | Mine | `log.error("…", ex)`: pass the exception **as the last argument** so the stack trace is printed | Generic. **Never** stack traces, exception messages, SQL, class names or hostnames |

**Logger:** `private static final Logger log = LoggerFactory.getLogger(MyClass.class);` uses SLF4J, the logging API; Logback does the writing in Spring Boot. `static` gives one logger per class, not per instance. Lombok's `@Slf4j` generates exactly this line. I don't use it here, because adding a compile-time code generator isn't worth saving one line.

**Naming:** avoid class names that already exist in `java.lang` (`Error`, `Exception`, `Record`, `Process`). That package is imported automatically everywhere, so your class silently **shadows** it.

> 🎯 **Interview:** "What should a 500 contain?" → Only the status, a generic message, and ideally a trace id the client can quote. Everything an engineer needs goes to the server log, found by that trace id.

## Modeling names
Use one **`fullName`** field, not `firstName` + `lastName`. Many names don't fit that shape (single names, family name first, two family names, particles like *van der*). See "Falsehoods programmers believe about names". Split only for a real requirement (a payment or shipping provider demands it), and then use `givenName` / `familyName`. For greetings, add an optional `preferredName` instead of parsing.
