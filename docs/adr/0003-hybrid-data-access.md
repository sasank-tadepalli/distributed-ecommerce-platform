# 0003. Hybrid data access: Spring Data JPA in users-service, `JdbcClient` in products and orders

- Status: Accepted
- Date: 2026-12-08 (decided 2026-12-05)

## Context
The original plan used Spring Data JPA (Hibernate) in every service. Looking closer, the services have two different kinds of data-access needs:

- **CRUD-heavy:** users-service mostly creates, reads and updates users, roles and tokens. There's little contention and few tricky queries.
- **Concurrency- and correctness-heavy:** products-service must decrement inventory without overselling, and orders-service moves orders through a state machine and relays outbox events. These need precise control over the SQL: `SELECT … FOR UPDATE`, conditional updates (`UPDATE … WHERE reserved + :qty <= on_hand`), and `FOR UPDATE SKIP LOCKED` for the outbox poller.

Two outside forces also apply:
- **My company is moving away from JPA to `JdbcTemplate` only**, so explicit-SQL skills transfer directly to my job.
- **Interview and job-market value:** JPA is still the most common Spring data stack, and interviewers ask about its failure modes (N+1 queries, lazy loading, the persistence context).

ADR-0001 means services share contracts, not implementations, so each service is free to choose its own data access.

## Decision
- **users-service: Spring Data JPA.** Entities plus repository interfaces; JPA auditing fills `created_*`/`updated_*`; `@Version` for optimistic locking.
- **products-service and orders-service: `JdbcClient`** (Spring 6.1+), the fluent API over `JdbcTemplate`. The SQL is written by hand, results are mapped with a `RowMapper` or record mapping, and audit columns are set explicitly.

What stays **the same** in every service:
- **Flyway owns the schema.** Migrations are plain SQL in both styles. JPA runs with `spring.jpa.hibernate.ddl-auto=validate`, never `update`, so Hibernate checks the schema but never changes it.
- **Transactions use Spring's `@Transactional`**, which works the same over JPA and JDBC.
- **The service layer depends on a repository interface**, so it doesn't know which data-access style sits behind it.
- **Integration tests run against real Postgres with Testcontainers.**
- **Interfaces between services are unchanged:** REST APIs and events, never shared database access.

## Alternatives considered
- **JPA everywhere (the original plan).** One style to learn and the least code for CRUD. Rejected because locking, conditional updates and `SKIP LOCKED` fight Hibernate's abstractions (the persistence context, flush timing, generated SQL), and it doesn't match where my company is going.
- **`JdbcClient` everywhere.** One style, full control, and exactly what my company uses. Rejected because I'd never learn JPA, which is still the most common Spring stack in job postings and interviews.
- **jOOQ.** Builds type-safe SQL in Java from classes generated from the schema, so a wrong column name is a compile error. Rejected for now: it adds a code-generation step and another tool, and it's less common than JPA or `JdbcTemplate`.
- **MyBatis.** Maps hand-written SQL (in XML or annotations) to objects. Rejected because it's less common in the Spring Boot ecosystem and `JdbcClient` gives similar control with no extra dependency.
- **Spring Data JDBC.** Generated repositories without Hibernate's persistence context or lazy loading; a middle ground. Rejected to keep two clearly different styles to compare rather than three.

## Consequences
What gets easier:
- **Each service uses the tool that fits its problem.** The correctness-critical SQL (inventory, orders, outbox) is explicit and easy to review.
- **I learn both styles** and can explain the trade-off from experience: JPA for my interviews, `JdbcClient` for my job.
- **The hard database concepts stay visible.** Writing the locking SQL by hand in Week 7 teaches transactions and isolation better than an annotation would.

What gets harder, and what I now have to live with:
- **Two styles to learn and maintain.** Patterns from one service can't be copied into another as-is.
- **Cross-cutting features are built twice.** Auditing is automatic with JPA but hand-written with `JdbcClient`; optimistic locking is `@Version` in one and a `WHERE version = ?` check in the other.
- **More code in products and orders:** SQL strings, row mappers and audit columns, with typos in SQL found only by tests (Testcontainers is required, not optional).
- **JPA's hidden behavior in users-service** (N+1 queries, lazy loading) has to be watched for, e.g. by logging the SQL in tests.

## When to revisit
- users-service needs locking, bulk updates or tuned queries that fight Hibernate → move it to `JdbcClient` too.
- Maintaining two styles costs more than it teaches (check at the end of Phase 2, Week 8).
- Practicing my company's stack becomes the top priority → `JdbcClient` everywhere.

A change here means a new ADR that supersedes this one.
