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
If a row breaks a database rule, the save fails with `DataIntegrityViolationException`. Unhandled, it reaches the catch-all handler and becomes a 500.
