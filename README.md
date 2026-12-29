<div align="center">
  <a href="https://xi11a.github.io/rowguard-jpa/">
    <picture>
      <source media="(prefers-color-scheme: dark)" srcset="docs/assets/logo-dark.png" />
      <source media="(prefers-color-scheme: light)" srcset="docs/assets/logo-light.png" />
      <img alt="RowGuard JPA — Read-only SQL scanner for Hibernate & JPA entity mappings" src="docs/assets/logo-light.png" width="520" />
    </picture>
  </a>
</div>

[![CI](https://github.com/xi11a/rowguard-jpa/actions/workflows/ci.yml/badge.svg)](https://github.com/xi11a/rowguard-jpa/actions/workflows/ci.yml)
[![CodeQL](https://github.com/xi11a/rowguard-jpa/actions/workflows/codeql.yml/badge.svg)](https://github.com/xi11a/rowguard-jpa/actions/workflows/codeql.yml)
[![Maven Central](https://img.shields.io/maven-central/v/io.github.xi11a/rowguard-core)](https://central.sonatype.com/artifact/io.github.xi11a/rowguard-core)
[![GitHub Downloads](https://img.shields.io/github/downloads/xi11a/rowguard-jpa/total?label=GitHub%20downloads)](https://github.com/xi11a/rowguard-jpa/releases)
[![Docs](https://img.shields.io/badge/Docs-GitHub_Pages-0f766e.svg)](https://xi11a.github.io/rowguard-jpa/)
[![License](https://img.shields.io/badge/License-Apache_2.0-blue.svg)](LICENSE)
[![Java](https://img.shields.io/badge/Java-21%2B-orange.svg)](https://adoptium.net/)

A read-only scanner that checks the **real rows in your PostgreSQL, MySQL, or MariaDB database** against your **JPA/Hibernate entity mappings** and reports the rows that would crash or misbehave when the application loads them — before production finds them for you.

Full documentation (rules, CLI, Java/Spring/Maven APIs, and workarounds): **[xi11a.github.io/rowguard-jpa](https://xi11a.github.io/rowguard-jpa/)**

![rowguard-jpa interactive HTML report demo](docs/assets/demo.gif)

## Why this exists

Schema-drift tools compare table definitions to entity annotations, but production data still drifts independently. Legacy scripts write removed enum strings, omit `NOT NULL` behind primitive Java fields, or store text wider than `@Column(length = ...)`, causing runtime crashes months later when a specific row is loaded. `rowguard-jpa` pushes read-only `SELECT` checks directly into your database from compiled entity classes so you find broken rows before Hibernate fails in production.

## Quick start (Docker Compose demo in 4 commands)

Prerequisites: Docker, Java 21+, and Node.js 22+ (or run via Docker).

```bash
git clone https://github.com/xi11a/rowguard-jpa.git && cd rowguard-jpa
docker compose -f rowguard-demo/docker-compose.yml up -d
./mvnw -B -DskipTests package
ROWGUARD_DEMO_PASSWORD=rowguard_ro ./bin/rowguard scan \
  --classes rowguard-demo/target/classes \
  --jdbc-url jdbc:postgresql://localhost:5432/rowguard_demo \
  --user rowguard_ro --password-env ROWGUARD_DEMO_PASSWORD \
  --report target/demo-report.html --json target/demo-report.json
```

Or run `./run-demo.sh` (`./run-demo.sh --db mysql`, `./run-demo.sh --db mariadb`, or `.\run-demo.ps1` on Windows) to automate all four steps and open `target/demo-report.html`. Each seeded HR demo database reports **18 bad rows across 6 column checks** and exits with code `1`.

## CLI usage

```bash
# PostgreSQL, MySQL, or MariaDB — dialect & default schema/catalog are auto-detected
rowguard scan \
  --classes build/classes/java/main \
  --jdbc-url jdbc:postgresql://db.example:5432/app \
  --user rowguard_ro \
  --password-env ROWGUARD_DB_PASSWORD \
  --report rowguard-report.html \
  --json rowguard-report.json

rowguard scan \
  --classes target/classes \
  --jdbc-url jdbc:mysql://db.example:3306/app \
  --user rowguard_ro \
  --password-env ROWGUARD_DB_PASSWORD \
  --config rowguard.properties

# Inspect built-in rules
rowguard rules
rowguard explain RG001
rowguard --version
```

Exit codes: `0` no findings at/above `--fail-on` (`error` by default, or `warning` / `none`), `1` findings present, `2` configuration or usage error, `3` runtime/connection/classloading error.

Key flags: `--config <path>` (`.properties` defaults, CLI flags override, literal `password` disallowed), `--password-env <VAR>` / `--password-file <path>`, `--classpath`, `--schema`, `--naming-strategy <spring|jpa|fqcn>`, `--hibernate-property k=v`, `--rules default|all|RG001,...`, `--include-opt-in`, `--exclude-entity <glob>`, `--exclude-table <glob>`, `--exclude-column <glob>`, `--assume-default-length`, `--redact-values`, `--changed-since <iso-instant>`, `--watermark-column <col|table=col>`, `--max-findings-per-rule`, `--statement-timeout`, `--quiet`, `--verbose`.

## CI usage

Run `rowguard-jpa` in CI against a staging snapshot or read-only replica and upload the self-contained HTML report as a build artifact. See [docs/ci-usage.md](docs/ci-usage.md) for a complete GitHub Actions workflow.

```yaml
- name: Scan staging data against JPA entities
  env:
    ROWGUARD_DB_PASSWORD: ${{ secrets.STAGING_RO_PASSWORD }}
  run: |
    java -jar rowguard-cli.jar scan \
      --classes target/classes \
      --jdbc-url "${{ vars.STAGING_JDBC_URL }}" \
      --user rowguard_ro \
      --password-env ROWGUARD_DB_PASSWORD \
      --redact-values \
      --report target/rowguard-report.html
```

## Installation

### Maven Central (`io.github.xi11a`)

| Artifact | Purpose |
|---|---|
| `io.github.xi11a:rowguard-core:2.0.0` | Programmatic Java API, dialects, rules `RG001`–`RG010`, JSON/HTML reporters (no Spring dep) |
| `io.github.xi11a:rowguard-junit:2.0.0` | JUnit 5 `RowGuardAssertions` (`EntityManagerFactory` integration) |
| `io.github.xi11a:rowguard-maven-plugin:2.0.0` | `rowguard:scan` Mojo bound to Maven `verify` |
| `io.github.xi11a:rowguard-spring-boot-starter:2.0.0` | Spring Boot 4.2 auto-configuration & `/actuator/rowguard` endpoint |
| `io.github.xi11a:rowguard-cli:2.0.0` | Standalone Picocli CLI & uber-JAR |

```xml
<dependency>
  <groupId>io.github.xi11a</groupId>
  <artifactId>rowguard-core</artifactId>
  <version>2.0.0</version>
</dependency>
```

### CLI Uber-JAR & Docker

Download `rowguard-cli-2.0.0-all.jar` (bundles PostgreSQL, MySQL, and MariaDB JDBC drivers) from [GitHub Releases](https://github.com/xi11a/rowguard-jpa/releases), or run via GHCR:

```bash
docker run --rm --network host -e ROWGUARD_DB_PASSWORD \
  -v "$PWD/target/classes:/workspace/classes:ro" \
  -v "$PWD/target/reports:/workspace/out" \
  ghcr.io/xi11a/rowguard-jpa:2.0.0 scan \
  --classes /workspace/classes \
  --jdbc-url "jdbc:postgresql://localhost:5432/app" \
  --user rowguard_ro --password-env ROWGUARD_DB_PASSWORD \
  --report /workspace/out/rowguard-report.html
```

## Integrations

### Java Library API (`rowguard-core`)

```java
RowGuard guard = RowGuard.builder()
    .entityClasses(List.of(Employee.class, LeaveRequest.class)) // or .scanPaths(...) + .extraClasspath(...)
    .dataSource(dataSource)                                     // read-only role recommended
    // .schema("public")                                        // auto-detected if omitted
    .namingStrategy(NamingStrategyOption.spring())
    .rules(Rules.defaults())
    .includeOptInRules(true)                                    // enables RG010
    .excludeEntity("*Audit*")
    .excludeTable("flyway_*")
    .excludeColumn("Employee.legacyNotes")
    .redactValues(true)
    .maxFindingsPerRule(100)
    .statementTimeoutSeconds(30)
    .build();

ScanResult result = guard.scan();
boolean hasErrors = result.hasFindingsAtOrAbove(Severity.ERROR);
new JsonReporter().write(result, Path.of("target/rowguard-report.json"));
```

`--json` / `JsonReporter` writes `{ meta, summaries, findings, notices }` (with `JsonReporter.normalizeForGolden(result)` for golden-file tests).

### JUnit 5 Assertions (`rowguard-junit`)

```java
// Default: fails on WARNING or ERROR (uses managed types, schema, and naming strategy from EMF)
RowGuardAssertions.assertNoBadRows(entityManagerFactory, dataSource);

// Customize severity threshold, opt-in RG010, incremental window, or RowGuard.Builder:
RowGuardAssertions.assertNoBadRows(entityManagerFactory, dataSource, Severity.ERROR);
RowGuardAssertions.assertNoBadRows(entityManagerFactory, dataSource, Severity.ERROR, true);
RowGuardAssertions.assertNoBadRows(entityManagerFactory, dataSource, cutoffInstant, "updated_at");
RowGuardAssertions.assertNoBadRows(
    entityManagerFactory, dataSource, Severity.ERROR, b -> b.excludeColumn("Legacy.raw").redactValues(true));
```

### Maven Plugin (`rowguard-maven-plugin`)

Binds `rowguard:scan` to `verify` and supports `-Drowguard.*` overrides (for example `-Drowguard.skip=true`, `-Drowguard.failOn=warning`, `-Drowguard.redactValues=true`):

```xml
<plugin>
  <groupId>io.github.xi11a</groupId>
  <artifactId>rowguard-maven-plugin</artifactId>
  <version>2.0.0</version>
  <configuration>
    <jdbcUrl>${env.ROWGUARD_JDBC_URL}</jdbcUrl>
    <user>rowguard_ro</user>
    <passwordEnv>ROWGUARD_DB_PASSWORD</passwordEnv>
    <namingStrategy>spring</namingStrategy>
    <rules>default</rules>
    <includeOptIn>false</includeOptIn>
    <redactValues>true</redactValues>
    <excludeTables><excludeTable>flyway_*</excludeTable></excludeTables>
    <htmlReport>${project.build.directory}/rowguard-report.html</htmlReport>
    <jsonReport>${project.build.directory}/rowguard-report.json</jsonReport>
    <failOn>error</failOn>
  </configuration>
  <executions><execution><goals><goal>scan</goal></goals></execution></executions>
</plugin>
```

### Spring Boot Starter & Actuator (`rowguard-spring-boot-starter`)

Auto-configures `RowGuardScanner` and the read-only **`GET /actuator/rowguard`** endpoint from your `EntityManagerFactory` and `DataSource`. Observed values are redacted by default (`redact-values: true`) and snapshots are cached for `5m` (`PT0S` disables caching).

```yaml
management:
  endpoints:
    web:
      exposure:
        include: health,rowguard

rowguard:
  enabled: true
  naming-strategy: spring
  rules: []                    # [] or [default] = RG001..RG009; [all] = all; or [RG001, RG003]
  include-opt-in: false
  exclude-entities: []
  exclude-tables: []
  exclude-columns: ["Employee.legacyNotes"]
  assume-default-length: false
  redact-values: true
  max-findings-per-rule: 100
  statement-timeout-seconds: 30
  cache-ttl: 5m
```

`GET /actuator/rowguard` always responds with **HTTP `200 OK`** and a JSON `RowGuardSnapshot` containing `{ status, totalBadRows, meta, summaries, findings, notices }` (where `status` is `"PASS"`, `"WARNING"`, or `"ERROR"`):

```json
{
  "status": "ERROR",
  "totalBadRows": 3,
  "meta": {
    "toolVersion": "2.0.0",
    "startedAt": "2026-12-29T09:40:00Z",
    "finishedAt": "2026-12-29T09:40:00.120Z",
    "durationMs": 120,
    "databaseProduct": "PostgreSQL",
    "databaseVersion": "16.4",
    "schema": "public",
    "entitiesScanned": 1,
    "columnsScanned": 3,
    "rulesEnabled": ["RG001", "RG002", "RG003", "RG004", "RG005", "RG006", "RG007", "RG008", "RG009"],
    "valuesRedacted": true
  },
  "summaries": [
    { "entity": "Member", "table": "sb_members", "column": "status", "ruleId": "RG001", "totalBadRows": 1, "sampledRows": 1 }
  ],
  "findings": [
    {
      "ruleId": "RG001",
      "severity": "ERROR",
      "entity": "Member",
      "schema": "public",
      "table": "sb_members",
      "column": "status",
      "attribute": "status",
      "rowId": { "id": 2 },
      "observedValue": "«redacted»",
      "message": "...",
      "suggestedSql": "...",
      "hint": "..."
    }
  ],
  "notices": []
}
```

## Rules

| ID | Name | Severity | Bad row condition | Docs |
|---|---|---|---|---|
| `RG001` | `UNKNOWN_ENUM_STRING` | `ERROR` | Non-null string not matching any enum constant (case-sensitive) | [RG001](docs/rules/RG001.md) |
| `RG002` | `ENUM_ORDINAL_OUT_OF_RANGE` | `ERROR` | Non-null ordinal `< 0` or `>= constants.size()` | [RG002](docs/rules/RG002.md) |
| `RG003` | `NULL_IN_PRIMITIVE` | `ERROR` | `NULL` column mapped to a Java primitive field | [RG003](docs/rules/RG003.md) |
| `RG004` | `NULL_IN_NON_NULLABLE` | `WARNING` | `NULL` column on non-primitive mapping marked non-nullable | [RG004](docs/rules/RG004.md) |
| `RG005` | `STRING_EXCEEDS_LENGTH` | `WARNING` | String longer than explicit `@Column(length = ...)` (or `255` with `--assume-default-length`) | [RG005](docs/rules/RG005.md) |
| `RG006` | `NUMERIC_OVERFLOW` | `ERROR` | Numeric value outside the mapped Java numeric type range (`byte`/`short`/`int`/`long`/`float`) | [RG006](docs/rules/RG006.md) |
| `RG007` | `INVALID_UUID` | `ERROR` | Non-null text value not matching canonical UUID format on a `java.util.UUID` field | [RG007](docs/rules/RG007.md) |
| `RG008` | `INVALID_TEMPORAL_FORMAT` | `ERROR` | Non-null value unparseable as the mapped Java date/time type | [RG008](docs/rules/RG008.md) |
| `RG009` | `INVALID_JSON_SHAPE` | `ERROR` | Malformed JSON or mismatched top-level JSON structure (`object` vs `array`) on `@JdbcTypeCode(SqlTypes.JSON)` | [RG009](docs/rules/RG009.md) |
| `RG010` | `ORPHAN_FOREIGN_KEY` | `ERROR` (opt-in) | Non-null `@ManyToOne` / `@OneToOne` foreign key referencing a missing parent row | [RG010](docs/rules/RG010.md) |

## Supported databases

- **PostgreSQL 16+** (`jdbc:postgresql://...`, default schema `public`)
- **MySQL 8.x+** (`jdbc:mysql://...`, default schema auto-resolved from JDBC catalog)
- **MariaDB 11.x+** (`jdbc:mariadb://...`, default schema auto-resolved from JDBC catalog)

## Safety

`rowguard-jpa` is **strictly read-only** with **no telemetry** and **no network calls** other than your JDBC connection:

- Opens connections with `readOnly = true`, `autoCommit = false`, runs `SET TRANSACTION READ ONLY` and a dialect-specific query timeout (`statement_timeout` / `MAX_EXECUTION_TIME` / `max_statement_time`), and always rolls back (`never` commits).
- Every SQL statement passes through `SqlGuard` (`SELECT`-only), binds all values as JDBC parameters, and validates/quotes every identifier against `information_schema.columns`.
- Passwords are never written to reports or logs (`.properties` `--config` files intentionally reject literal `password`); use `--redact-values` in CI to mask observed values.

## Limitations & Notice Codes

- Custom `@Convert` / `@Converter(autoApply = true)` columns and `@Inheritance(TABLE_PER_CLASS)` entities are skipped with explicit `SKIPPED` notices rather than guessed.
- Soft-delete filters (`@SQLRestriction`, `@Where`, `@Filter`) are intentionally ignored so deleted rows loaded by native queries or audit paths are still checked.
- Structured notice codes in `notices[]`: `CUSTOM_CONVERTER`, `UNSUPPORTED_INHERITANCE`, `MISSING_ID_COLUMN`, `MISSING_TABLE`, `MISSING_COLUMN`, `TYPE_MISMATCH`, `MISSING_TARGET_TABLE`, `MISSING_TARGET_COLUMN`, `MISSING_WATERMARK_COLUMN`, `INVALID_WATERMARK_COLUMN`.

## Architecture & Contributing

See [ARCHITECTURE.md](ARCHITECTURE.md) for pipeline design and worked rule-authoring steps, and [CONTRIBUTING.md](CONTRIBUTING.md) for build, formatting, and release instructions.

## Author

**Nivash Chandran** (`@XI11A`) — Software Engineer

- GitHub: [github.com/XI11A](https://github.com/XI11A)
- Website: [nivash.eu.org](https://nivash.eu.org)

## License

Apache License 2.0 — see [LICENSE](LICENSE).

<img referrerpolicy="no-referrer-when-downgrade" src="https://static.scarf.sh/a.png?x-pxid=9d09edf4-f31f-40f5-82fa-85b6a474c8b6" alt="" width="1" height="1" />
