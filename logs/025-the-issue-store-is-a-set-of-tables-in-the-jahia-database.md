# 025 — The issue store is a set of tables in the database of Jahia, on the stack of content-versioning

**Status:** accepted (2026-12-09), checked on Jahia 8.2.2.9 with MariaDB; the comparison with a JCR store is open;
the table `running` revised by [045](045-the-api-rates-and-the-browser-presents.md) (2026-12-11)

## Decision

`DatabaseIssueStore` (package `store`) is the `IssueStore` service. It keeps the issues, the stamps and the running
audits ([013](013-issues-are-the-current-state.md), [020](020-a-rule-that-cannot-run-keeps-its-issues.md),
[021](021-the-halves-of-an-audit-meet-in-the-store.md)) in four tables of the database of Jahia. It uses the stack of
the content-versioning module, and none of its domain:

- **Hibernate 5.5.3, embedded in the bundle**, with `javax.persistence-api` 2.2: the version of Hibernate that Jahia
  ships. The bundle excludes `org.hibernate` and its dependencies from its imports, as content-versioning does. A DS
  component builds its own `SessionFactory` on `DatabaseUtils.getDatasource()`, and closes it on deactivation.
- **The SQL patcher of Jahia creates the tables.** One script per database type sits under
  `META-INF/patches/sql/<database>/01-content-governance-schema.resolved.sql`: derby, mariadb, mssql, mysql, oracle,
  postgresql. Jahia runs it once, on the processing server, when the bundle resolves, and records it in the JCR.
  Hibernate runs in `validate` mode, so a missing or older table stops the component when it starts. A later schema
  change is a new numbered script in every folder, and a shipped script never changes.
- **The tables**, all prefixed `jahia_content_governance_`:
  - `resource`: one row per main resource and language. A writer locks it.
  - `audit`: one row per stamp, with its failed rules as a JSON array.
  - `issue`: one row per issue, with the id of its audit row, and the extra of its target and its data as JSON.
  - `running`: one row per main resource, language and origin. Since [045](045-the-api-rates-and-the-browser-presents.md) (2026-12-11), one row per
    audit and origin, unique with the main resource and language: a replaced running audit stays, expired, for
    a day.
- **A write is one transaction.** It locks the resource rows of its stamps with an `update` that changes nothing, in
  one order for every writer, and creates the missing ones. A `select … for update` takes only an update lock on
  Derby, which a reader does not wait for. A writer that loses the race to create a row, or that the database
  rolls back on a deadlock or a lock timeout, runs again, up to 10 times. 20 writers of one main resource therefore
  all succeed, and one of them leaves its issues.
- **The newer audit wins.** Under the lock of its resource row, a replacement whose stamp started before a stored
  stamp of its origin is ignored ([021](021-the-halves-of-an-audit-meet-in-the-store.md)). The latest stamp is
  therefore the last one written for its main resource, language and origin, and the newest. A replacement deletes the
  stamps that hold no issue and that a later stamp of their origin superseded. The latest stamp stays, with no issue
  too.
- **A read takes a shared lock on the resource rows first**, so that it waits for a writer of the same main resource
  and language, and sees its replacement whole or not at all. The datasource of Jahia reads uncommitted rows on
  MariaDB, so one statement alone does not isolate a read.
- **The cleanup of a write stays in its main resources and languages.** Before, a writer in one language deleted
  the audits that a writer in another language was filling, which broke the foreign key of their issues.
- **`deleteMainResources` deletes the audits it read, by id, with their issues.** An audit that a writer adds
  meanwhile keeps its issues, and the foreign key holds.
- **Times are stored in UTC** (`hibernate.jdbc.time_zone`). In the zone of the JVM, the repeated hour of an autumn
  clock change read back one hour late.
- The tests run on an in-memory Derby, with the Derby script, as in content-versioning.

Declined:

- **JCR nodes under the main resource.** They were compared with the tables behind one issue store interface,
  and the tables won (2026-12-09).
- **JDBC without Hibernate.** It is less code at run time, but content-versioning, the reference for a module that
  stores rows in the database of Jahia, uses Hibernate, and a second stack would need its own review.
- **The `SessionFactory` of Jahia core.** Core does not expose it.
- **`hbm2ddl=update`, or a component that creates its tables when they are missing.** Both solve only the first
  install: a later schema change would need a ledger of scripts and a lock across the cluster, which the patcher
  already has (content-versioning, ADR-0014).
- **Liquibase or Flyway.** Neither is in content-versioning, and the patcher covers the need.
- **One row per audit with its issues as one JSON document.** A replacement changes the issues of some rules only, so
  it would read and write the whole document, and the deletion of a rule would rewrite every document.
- **Child tables for the maps of an issue.** They add two tables and their joins for values that the store never
  queries.
- **A compare-and-set on a generation**, as content-versioning does on the head of a timeline. Here a writer does not
  read before it writes, so a lock on the resource row is simpler.

Accepted as they are (2026-12-09):

- A writer that loses the race to create a resource row makes Hibernate and the database driver log the duplicate key
  as an error, although the write then runs again and succeeds. It happens on the first audits of a main resource that
  start at the same time.

Open:

- The Oracle script creates its ids with `generated by default as identity`. The content-versioning script creates a
  sequence that its `IDENTITY` mapping does not use. Neither was checked on Oracle, SQL Server or PostgreSQL.
- On SQL Server, the columns are `varchar`, as in content-versioning: the collation of the database must store the
  characters of the issues.
- `deleteMainResources` that runs while an audit of the same main resource stores its issues leaves that audit
  stored.
- On Derby, the JSON columns are `long varchar`, 32,700 characters at most: an issue at the size limits of a foreign
  audit fails to store. `clob` would need another type mapping, which PostgreSQL stores as a large object.

## The original

v1 keeps its audits in the JCR, under `/sites/<key>/content-governance/audits/<language>/<page identifier>`, as JSON
strings in `run-<millis>` children ([013](013-issues-are-the-current-state.md)).

## Why

The store answers per main resource and per page of rows of the site view, and it takes concurrent writes from the
two halves of an audit ([021](021-the-halves-of-an-audit-meet-in-the-store.md)). Rows with indexes and a row lock do
both, with no JCR save, journal record or index update for each audit. content-versioning already runs this stack in
the database of Jahia, so the module embeds the libraries of another Jahia module, at the same versions, and creates
its schema the same way.
