# 0001. Split into services, each with its own database

- Status: Accepted
- Date: 2026-12-04 (decided 2026-11-15, recorded at the end of Week 1)

## Context
This project is an e-commerce backend: user accounts, a product catalog with inventory, and orders with checkout. It's built by **one developer, about 6 hours a week, with no prior experience of distributed systems**.

The honest primary goal is **learning**: to understand, hands on, the problems that appear when a system is split across a network (partial failures, consistency, duplicate requests, cross-service tracing) and the patterns that solve them. The secondary goals are a portfolio project and interview preparation for backend roles, so the design should follow patterns used in real production systems.

An e-commerce domain contains business capabilities that change for different reasons and at different paces: identity and accounts, catalog, inventory, cart and checkout, orders, payments, shipping, notifications, search, reviews and recommendations.

## Decision
Split the backend into services along **business capability** lines, starting with three core services:

| Service | Owns |
|---|---|
| users-service | Accounts, credentials, roles and permissions (RBAC), token issuing |
| products-service | Catalog (categories, products, SKUs, prices) and inventory |
| orders-service | Carts, orders, order status history |

An API gateway (Week 12) and a notification-service (Week 13) come later. Inventory stays inside products-service for now, as a simplification; it can be extracted later.

**Each service owns its data**, in its own Postgres database with its own non-superuser role, and **only the owner writes it**. The isolation is enforced and tested (`make verify-isolation`). Other services get data in three ways:
1. **API calls** to the owning service (e.g. orders asks products to reserve stock)
2. **Events** the owner publishes, that others react to (`order.created`, Week 13)
3. **Snapshots** copied at a point in time (an order line stores the product name and price when the order is placed)

Services share **contracts only** (API shapes, the JWT format, event schemas), never domain classes or tables.

**Build order: users → products → orders**, in dependency order. Orders depends on both other services, and products relies on users for authentication and roles. Building users-service first and deeply means learning Spring, JPA, security and testing before adding network complexity.

## Alternatives considered
- **Monolith (one app, one database).** Simpler to build, test and deploy, with real ACID transactions and joins. **Usually the right choice for a small team in a new domain**, because boundaries are still unclear and moving one is just a refactor. Rejected here only because it can't teach the distributed-systems problems this project exists to learn.
- **Modular monolith.** One deployable app, with code split into modules that have strict boundaries: each module owns its tables, and others use only its public API, through method calls instead of network calls. It gets clean ownership without distributed-systems costs, and modules can be extracted into services later. **This is what I would recommend for a real early-stage product.** Rejected for the same reason as the monolith: it avoids the problems I want to learn.
- **Separate services sharing one database.** Rejected: a known anti-pattern. A schema change in one service can break another, so services can't deploy or evolve independently, and nothing stops any service writing any table. It has the costs of microservices with the coupling of a monolith (a **distributed monolith**).

## Consequences
What gets easier:
- Each service has a small, focused codebase and schema that can change, deploy and scale independently.
- Clear ownership: every table has exactly one service responsible for it.
- The architecture mirrors how large companies structure teams and systems.

What gets harder, and what I now have to live with:
- **No joins across services.** Combining data needs API calls or local copies.
- **No ACID transaction across services.** Placing an order touches orders and inventory, so a failure halfway needs compensation instead of a rollback.
- **Partial failures.** One service can be down while others run, and a call can time out or succeed without the caller knowing, which risks duplicate requests.
- **Eventual consistency.** Copies of data and event-driven updates can be briefly stale.
- **Higher latency and harder debugging.** A request may cross several services over the network.
- **More to operate:** multiple deployables, databases, connection pools and versioned contracts, and end-to-end testing is harder.

Much of the plan exists **because of this decision**; a monolith would need none of it:

| Problem created by the split | Pattern | Plan |
|---|---|---|
| Services must trust a user's identity without calling users-service | JWT signed with RS256, verified via JWKS | Weeks 4, 8 |
| Prices change after an order is placed | Price snapshots on order lines | Week 9 |
| A network call can hang or fail | Timeouts, retries with backoff, circuit breaker | Week 10 |
| A retried request can create two orders | Idempotency keys | Week 10 |
| Stock is reserved, but the order fails | Transactional outbox + compensation; sagas | Week 11; E1 |
| Clients shouldn't know about every service | API gateway | Week 12 |
| Services must react to each other without tight coupling | Kafka events, idempotent consumers, DLQ | Week 13 |
| One request crosses several services; where is it slow? | Distributed tracing | Week 15 |

**Splitting into services doesn't remove problems; it creates them, deliberately, so this project can practise the patterns that solve them.**
