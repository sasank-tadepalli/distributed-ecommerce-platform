# Flyway (database migrations)

Git gives every machine the same code; Flyway gives every database the same structure. Each schema change is a numbered SQL file, a **migration**, in `src/main/resources/db/migration/`.

## How it works
When the app starts, Flyway:
1. reads the migration files
2. checks `flyway_schema_history` for the versions that already ran
3. compares the **checksum** of each applied file with the recorded one, and refuses to start if one changed
4. runs the new files in order and records them

**Filename:** `V1__create_users.sql`: `V`, the version, **two** underscores, a description. The folder is `db`, then `migration` inside it, not one folder named `db.migration`.

In Postgres, a migration that fails halfway is normally rolled back completely.

```sql
SELECT version, description, success FROM flyway_schema_history;
```

## Never edit an applied migration
A database that already ran it won't run it again. New databases would get the edited version and existing ones keep the old one: **schema drift**. The checksum is the alarm that catches this. To change something, add a new migration.

Exception: a migration that only ever ran on your own local database. Undo it there (`DROP TABLE users, flyway_schema_history;` or `make reset`), then edit it.

## Two people both create V6
1. Git reports no conflict, because the filenames differ. Flyway refuses to start: `Found more than one migration with version 6`.
2. Whoever merges second renames theirs to V7.
3. Their local database still has the old V6 recorded, so Flyway now reports a checksum mismatch. Rebuild the local database.

⚠️ `flyway repair` is the wrong fix here: it updates the recorded checksum but **doesn't run** the teammate's SQL.

**Prevention:** CI runs all migrations on an empty database using the merged code. Larger teams often use timestamps as versions (`V20261215143000__…`); an older timestamp merged later then fails by default, unless `outOfOrder` is on.

## Which database runs what
| Database | Who runs migrations | Can it be dropped? |
|---|---|---|
| Local (Docker, one per developer) | You, from your branch | Yes; a seed script refills it |
| Shared dev | Only the deployment, after merging | No |
| Staging, production | Only the deployment | Never |

**If an unmerged V6 already ran on shared dev:** tell the team, undo only your change, then renumber. This is a cleanup for a dev mistake, never a production step.
```sql
ALTER TABLE users DROP COLUMN phone;
DELETE FROM flyway_schema_history WHERE version = '6';
```

## Changing production safely
Old and new app versions run side by side during a deployment, so the schema must work for both. **Expand and contract**, e.g. renaming `full_name` to `name`:
1. Add `name`; the app writes to both columns.
2. Copy the old data.
3. Switch reads to `name`.
4. Drop `full_name` in a later release.

Also: review the SQL, rehearse it in CI and staging, keep backups, and watch for changes that lock large tables. Small services often migrate at startup (as here); larger teams often use a separate deployment step.

## Is it safe to commit the schema?
Yes, even in a public repo. The structure isn't a secret; **credentials and data are**. A system should stay safe even if an attacker has read all its code (the opposite is *security through obscurity*). Never put real passwords or real user data in a migration.
