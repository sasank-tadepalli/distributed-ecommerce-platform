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

## Modeling names
Use one **`fullName`** field, not `firstName` + `lastName`. Many names don't fit that shape (single names, family name first, two family names, particles like *van der*). See "Falsehoods programmers believe about names". Split only for a real requirement (a payment or shipping provider demands it), and then use `givenName` / `familyName`. For greetings, add an optional `preferredName` instead of parsing.
