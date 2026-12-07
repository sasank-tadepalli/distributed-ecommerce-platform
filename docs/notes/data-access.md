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

At large scale, teams often avoid heavy ORMs in hot paths and prefer explicit SQL. Interviews test the **database concepts** (transactions, isolation, locking, indexes, N+1), not the tool.

### This project: hybrid, one choice per service
| Service | Data access | Why |
|---|---|---|
| users-service | Spring Data JPA | Mostly CRUD; the most common Spring stack; teaches N+1, lazy loading, the persistence context |
| products, orders | `JdbcClient` | Locking, conditional updates and the outbox are clearer as explicit SQL; matches my company's move to `JdbcTemplate` |

Services share contracts, not implementations, so each can choose its own data access (ADR-0001). Details in the roadmap's "Data access per service".
