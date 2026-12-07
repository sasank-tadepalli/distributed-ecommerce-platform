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

## Modeling names
Use one **`fullName`** field, not `firstName` + `lastName`. Many names don't fit that shape (single names, family name first, two family names, particles like *van der*). See "Falsehoods programmers believe about names". Split only for a real requirement (a payment or shipping provider demands it), and then use `givenName` / `familyName`. For greetings, add an optional `preferredName` instead of parsing.
