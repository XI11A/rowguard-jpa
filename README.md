# rowguard-jpa

A read-only scanner that checks the **real rows in your PostgreSQL database** against your **JPA/Hibernate entity mappings** and reports the rows that would crash or misbehave when the application loads them — before production finds them for you.

> Status: `0.1.0-SNAPSHOT` (core mapping extraction, read-only SQL pushdown engine, rules `RG001`–`RG005`, and HR demo dataset implemented; CLI, reporters, and HTML UI in progress).

## Why this exists

Schema-drift tools compare DDL definitions to entity mappings, but production data still drifts over time. Legacy scripts write invalid enum strings, add nullable columns behind primitive Java fields, or insert text wider than `@Column(length = ...)`. `rowguard-jpa` pushes lightweight, read-only `SELECT` probes down to PostgreSQL so you find broken rows before Hibernate fails at runtime.

## Rules

| ID | Name | Severity | What it detects |
|---|---|---|---|
| `RG001` | `UNKNOWN_ENUM_STRING` | `ERROR` | `@Enumerated(EnumType.STRING)` values not matching any declared Java enum constant |
| `RG002` | `ENUM_ORDINAL_OUT_OF_RANGE` | `ERROR` | `@Enumerated(EnumType.ORDINAL)` values `< 0` or `>= constants.size()` |
| `RG003` | `NULL_IN_PRIMITIVE` | `ERROR` | `NULL` rows mapped to Java primitive fields (`int`, `boolean`, etc.) |
| `RG004` | `NULL_IN_NON_NULLABLE` | `WARNING` | `NULL` rows on non-primitive columns marked `nullable = false` or `optional = false` |
| `RG005` | `STRING_EXCEEDS_LENGTH` | `WARNING` | Strings exceeding explicit `@Column(length = ...)` (or `255` when `assumeDefaultLength` is enabled) |

## Repository layout

- `rowguard-core/` — Entity scanning (`ClassGraph`), offline Hibernate metadata extraction, read-only SQL probe engine, and rules `RG001`–`RG005` (no Spring dependency)
- `rowguard-cli/` — Command-line interface module (stub)
- `rowguard-report-ui/` — Self-contained React report UI module (stub)
- `rowguard-demo/` — Sample HR domain entities, PostgreSQL 16 `docker-compose.yml`, and deterministic `seed.sql`

## Quick start (Library API)

```java
RowGuard guard = RowGuard.builder()
    .entityClasses(List.of(Employee.class, LeaveRequest.class)) // or .scanPaths(...)
    .dataSource(dataSource)                                     // read-only role recommended
    .schema("public")
    .rules(Rules.all())
    .maxFindingsPerRule(100)
    .build();

ScanResult result = guard.scan();
boolean hasErrors = result.hasFindingsAtOrAbove(Severity.ERROR);
```

## Build & test

Requires Java 21+ and Docker (for Testcontainers PostgreSQL 16 integration tests):

```bash
./mvnw -B verify
```

Start the sample PostgreSQL 16 HR database locally:

```bash
docker compose -f rowguard-demo/docker-compose.yml up -d
```

## Safety

- Strictly **read-only**: opens connections with `readOnly = true`, `autoCommit = false`, `SET TRANSACTION READ ONLY`, and always rolls back (`never` commits).
- Every query passes through `SqlGuard` (`SELECT`-only), uses JDBC bind parameters for values, and validates/quotes identifiers against `information_schema.columns`.
- No telemetry and no network calls other than your JDBC connection.

## License

Apache License 2.0 — see [LICENSE](LICENSE).
