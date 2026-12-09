# API

Request collections (Postman or Bruno) for every service, including RBAC negative cases (requests that should return 401/403).

Each running service also serves live OpenAPI docs through Swagger UI at `/swagger-ui.html`.

## Postman
| File | What it is |
|---|---|
| [users-service.postman_collection.json](users-service.postman_collection.json) | Pass and fail cases for every users-service endpoint, each with a status check |
| [local.postman_environment.json](local.postman_environment.json) | The `Local` environment: service hosts on `localhost` |

**Use it:** in Postman, **Import** both files, select the **Local** environment (top right), start the app with `make run-users`, then **⋯ → Run collection** on Users Service.

Variables:
- **Environment** (changes per place the system runs): `usersHost`, plus `userId`, which "Create user → Valid" saves.
- **Collection** (belongs to one service): `usersApi` = `{{usersHost}}/api/v1`.

Never put tokens or passwords in an exported file. Keep them as **current values** (type secret), which stay on your machine.

**Status:** 🟡 users-service collection started (Week 2)
