# Architecture Decision Records (ADRs)

An ADR is a short record of one significant decision: what was decided, why, and what was given up. Number the files in order (`0001-service-split.md`, `0002-java-21-and-gradle.md`, …). Never edit an accepted ADR. If a decision changes, write a new ADR that supersedes the old one.

## Template

```markdown
# NNNN. Title

- Status: Proposed | Accepted | Superseded by NNNN
- Date: YYYY-MM-DD

## Context
What problem or force makes this decision necessary?

## Decision
What we are doing.

## Alternatives considered
What else we looked at, and why we didn't choose it.

## Consequences
What gets easier, what gets harder, and what we now have to live with.
```

## Index

| # | Decision | Status |
|---|---|---|
| [0001](0001-split-into-services-with-database-per-service.md) | Split into services by business capability, each with its own database | Accepted |
| [0002](0002-java-21-and-gradle.md) | Java 21 (Temurin) and Gradle with the Kotlin DSL, with every version pinned | Accepted |
| [0003](0003-hybrid-data-access.md) | Hybrid data access: Spring Data JPA in users-service, `JdbcClient` in products and orders | Accepted |
