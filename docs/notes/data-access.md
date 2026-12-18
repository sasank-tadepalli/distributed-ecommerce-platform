# Data Access

## DAO vs repository
Both keep data access out of business logic, and in everyday Spring code the words are often used interchangeably.

| | DAO (Data Access Object) | Repository |
|---|---|---|
| Thinks in terms of | **The database**: tables, rows | **A collection of domain objects** |
| Origin | Older Java enterprise pattern (J2EE) | Domain-Driven Design |
| Typical methods | `insert`, `update`, `delete`, `selectBy…` | `save`, `findById`, `findByEmail` |
| In Spring | Hand-written (e.g. with `JdbcTemplate`) | `@Repository`; Spring Data can **generate** the implementation from an interface |

A repository should feel like an in-memory collection, which is exactly what `InMemoryUserRepository` is in Week 2. Node equivalent of both: a `userDb.js` module that wraps the `pg` queries.

> 🎯 **Interview:** "A DAO abstracts the persistence mechanism; a repository abstracts a collection of domain objects. In Spring Boot, the repository is the standard, usually via Spring Data."

## JPA vs `JdbcTemplate` / `JdbcClient`
| | Spring Data JPA (Hibernate) | `JdbcTemplate` / `JdbcClient` |
|---|---|---|
| You write | Entities + repository interfaces; Spring generates most SQL | The SQL, plus a `RowMapper` per result |
| Good at | CRUD with little code; auditing; `@Version` | Full control: locking, conditional updates, `SKIP LOCKED`, tuned queries |
| Risks | Hidden queries (N+1), lazy-loading surprises, "magic" | More code; mapping and audit columns by hand |

`JdbcClient` (Spring 6.1+) is a fluent API over `JdbcTemplate`; the skills transfer directly.

Other options you'll hear about:
| Tool | In one line |
|---|---|
| **jOOQ** | Type-safe SQL built in Java from classes generated from your schema; a wrong column name is a compile error |
| **MyBatis** | Hand-written SQL in XML or annotations, mapped to objects; less common in Spring Boot shops |
| **Spring Data JDBC** | Generated repositories like JPA, but no persistence context or lazy loading; a middle ground |

At large scale, teams often avoid heavy ORMs in hot paths and prefer explicit SQL. Interviews test the **database concepts** (transactions, isolation, locking, indexes, N+1), not the tool.

### This project: hybrid, one choice per service
| Service | Data access | Why |
|---|---|---|
| users-service | Spring Data JPA | Mostly CRUD; the most common Spring stack; teaches N+1, lazy loading, the persistence context |
| products, orders | `JdbcClient` | Locking, conditional updates and the outbox are clearer as explicit SQL; matches my company's move to `JdbcTemplate` |

Services share contracts, not implementations, so each can choose its own data access (ADR-0001). Details in the roadmap's "Data access per service" and [ADR-0003](../adr/0003-hybrid-data-access.md).

What stays the same in both styles: **Flyway owns the schema** (JPA runs with `ddl-auto=validate`, never `update`), `@Transactional` works the same over JPA and JDBC, and the service layer only sees a repository interface.

## JPA in practice (users-service)

| Name | What it is |
|---|---|
| **JPA** | The standard: annotations and interfaces, no implementation |
| **Hibernate** | Implements JPA: generates and runs SQL, turns rows into objects |
| **Spring Data JPA** | Writes the repository implementation from an interface, on top of Hibernate |

### Writing an entity
```java
@Entity
@Table(name = "users")
public class User {
    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)   // Hibernate sets the id on save
    private UUID id;
    private String email;
    private String fullName;        // maps to full_name automatically
    private Instant createdAt;

    protected User() { }            // for Hibernate only
    public User(String email, String fullName, Instant createdAt) { … }   // for my code; no id
    // getters, no setters
}

public interface UserRepository extends JpaRepository<User, UUID> { }    // entity, id type
```
- **An entity can't be a record.** Hibernate creates an empty object and then fills in its fields; a record has no empty constructor and its fields are final. DTOs stay records.
- **The empty constructor is `protected`** to signal "not for application code". The other one is `public`.
- **No setters until something needs them,** so nothing changes an entity by accident.
- **The id is `null` until the entity is saved.** In tests that need one: `ReflectionTestUtils.setField(user, "id", id)`.
- Flyway creates the table; `ddl-auto: validate` makes Hibernate check that the entity matches it at startup.

### What it costs
The SQL is hidden, so check it: `spring.jpa.show-sql=true` prints each statement (for local use). Watch for **N+1**: one query for a list, then one more per item.

### Constraint violations
If a row breaks a database rule, the save fails with `DataIntegrityViolationException` (Spring). Its cause, Hibernate's `ConstraintViolationException` (`org.hibernate.exception`, not the `jakarta.validation` one), names the constraint. Unhandled, it reaches the catch-all handler and becomes a 500.

**Turning one constraint into a domain error** (duplicate email → 409):
```java
try {
    return userRepository.saveAndFlush(user);
} catch (DataIntegrityViolationException ex) {
    if (ex.getCause() instanceof ConstraintViolationException violation
            && "users_email_key".equals(violation.getConstraintName())) {
        throw new EmailAlreadyUsedException(ex);     // keep the cause for the logs
    }
    throw ex;                                        // any other rule: still a 500
}
```
- **Let the database decide.** A "does it exist?" query first is a check-then-act race: two requests can both see "no".
- **Check the constraint name**, not just the exception type: a blank name breaks a rule too.

### `save` vs `saveAndFlush`
| Step | What happens |
|---|---|
| `save` | Queues the change in Hibernate |
| **flush** | Sends the queued SQL; the database checks constraints now |
| **commit** | Flushes what's left, then makes it permanent |

The constraint error appears at the flush. Inside a `@Transactional` method, `save` only queues the insert, which runs at commit, after the method returns, so a `catch` around `save` never fires. `saveAndFlush` sends it on that line. Flushing isn't committing: a later failure can still roll it back. Don't flush everywhere; batching is faster.

### Where the commit happens, and where an error can be caught
`@Transactional` works through a **proxy**: Spring puts a stand-in object in front of `UserService`. Callers talk to the proxy, which starts the transaction, calls the real method, and **commits after it returns**.

```text
controller ──calls──▶ [proxy: begin] ──▶ UserService.create() ──returns──▶ [proxy: commit] ──▶ back to controller
                                         ↑ a catch in here misses            ↑ a queued insert
                                           a commit-time error                 fails here
```

So an error raised at commit can be caught only **outside** the method, around the call:

```java
// in the controller (or any caller)
try {
    userService.create(request);              // the commit runs inside this call, in the proxy
} catch (DataIntegrityViolationException ex) {
    // reached: the failed commit is thrown out of the call
}
```

Spring's `JpaTransactionManager` translates a failed commit, so a constraint violation usually arrives as `DataIntegrityViolationException` here too.

### Three places to turn a constraint violation into a 409

| Where | How | Trade-off |
|---|---|---|
| **In the service, with `saveAndFlush`** (this project) | `try/catch` around `saveAndFlush`, throw `EmailAlreadyUsedException` | The service owns the rule and every caller gets the domain exception; one extra explicit flush |
| Around the call, in each caller | `try/catch` around `userService.create(...)` | Database details (`users_email_key`) leak into the web layer, and every caller (controller, Kafka consumer, job) repeats the `catch` |
| In `GlobalExceptionHandler` | `@ExceptionHandler(DataIntegrityViolationException.class)`, mapping constraint names to statuses | No `try/catch` in services; the web layer must know constraint names, and non-HTTP callers get no domain exception |

**Non-HTTP callers never reach the web layer.** `GlobalExceptionHandler` is part of Spring MVC, so it only handles errors from HTTP requests. A Kafka consumer calls the service directly:

```text
HTTP:   request → DispatcherServlet → controller → service ─✗─▶ GlobalExceptionHandler → 409
Kafka:  message → @KafkaListener ──────────────▶ service ─✗─▶ (no web layer involved)
```

If the mapping lives in the web layer, the consumer gets a raw `DataIntegrityViolationException` and must repeat the constraint-name check. If it lives in the service, the consumer gets `EmailAlreadyUsedException` and can act on it. That matters because consumers **retry** failures by default and then send them to a dead-letter queue (Week 13). A duplicate isn't temporary, so retrying is pointless: the consumer should treat "already exists" as done and retry only other errors (an **idempotent consumer**).

**Rule:** the service translates database errors into business meaning, because every caller passes through it. Each entry point then translates that meaning for itself: HTTP → 409, Kafka → skip or retry.

### Why the service catches with `saveAndFlush`
- **The error appears on the line that caused it.** With plain `save`, the SQL waits for the next flush, which happens at commit **or before certain queries** (Hibernate flushes so a query sees pending changes). The duplicate error could then surface on an unrelated later line, such as a `findBy…` call.
- **The meaning stays with the owner.** Only the service knows that `users_email_key` means "email already in use".
- **It keeps working when `@Transactional` is added** (Week 5), unlike a `catch` around plain `save`.

### After a constraint error, the transaction is finished
Postgres marks the transaction as failed. Any further SQL in it is refused (`current transaction is aborted, commands ignored until end of transaction block`), and Spring rolls it back. You can catch the error to **report** it, but you can't carry on with more database work in the same transaction. To keep going, the work would need a separate transaction.

### Related trap: calling your own `@Transactional` method
The proxy only sees calls that come **from outside** the class. If `UserService` calls another of its own `@Transactional` methods (`this.other()`), the call never passes through the proxy, so no transaction starts there. Covered properly in Week 5.

> 🎯 **Interview:** "Why didn't my `catch` around `save` fire?" → The insert was only queued. It ran at commit, which happens in the proxy after the method returns. Use `saveAndFlush` to get the error on that line, or catch around the call from outside.
