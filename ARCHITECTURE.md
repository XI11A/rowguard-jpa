# Architecture

## 1. Pipeline overview

```text
 entity classes (dirs / jars)
        │  ClassGraph scan (EntityScanner)
        ▼
 Hibernate boot-time metadata (no DB connection, Dialect resolved explicitly)
        │  MappingExtractor (isolated behind neutral records)
        ▼
 List<EntityMapping> / List<ColumnMapping>
        │  Exclusions (entity / table / column globs) & RuleEngine
        ▼
 Read-only transaction via DbDialect (setReadOnly, READ ONLY, timeout, rollback)
        │  COUNT(*) + LIMIT sample query per Probe (+ optional watermark filter)
        ▼
 ScanResult (Meta, ColumnSummary, Finding, Notice)
        │
        ├── ConsoleReporter (plain-ASCII / optional ANSI summary table)
        ├── JsonReporter    (isolated Jackson serializer)
        └── HtmlReporter    (injects JSON into single-file /report/template.html)
```

## 2. Module responsibilities

- **`rowguard-core`** (Java library, zero Spring dependency):
  - `dialect`: `DbDialect` SPI, `DialectId`, `DialectRegistry`, `SqlFragment`, `PostgresDialect`, `AbstractMySqlFamilyDialect`, `MySqlDialect`, and `MariaDbDialect` isolating identifier quoting, read-only session setup, `information_schema` inspection, type compatibility, pushdown predicates (`RG001`–`RG010`), and watermark filtering.
  - `mapping`: Discovers JPA-annotated classes via ClassGraph (`EntityScanner`), inspects bytecode annotation explicitness (`BytecodeAnnotationIndex`), and extracts neutral mapping records (`EntityMapping`, `ColumnMapping`, `ForeignKeyTarget`, `EnumMapping`, `JsonShape`) inside `HibernateMappingExtractor`. All `org.hibernate.*` imports are isolated here.
  - `model`: Immutable Java records (`Meta`, `ColumnSummary`, `Finding`, `Notice`, `ScanResult`, `Severity`).
  - `sql`: `SqlGuard` enforces `SELECT`-only statements; `SchemaIntrospector` validates identifiers against `information_schema.columns`; `SqlIdentifier` quotes identifiers safely via `DbDialect`.
  - `rule` & `engine`: Pushdown SQL probe definitions (`RG001`–`RG010`, including opt-in `RG010`), incremental timestamp watermark filtering (`IncrementalConfig`), read-only transaction runner (`ReadOnlyConnectionSupport`), redaction/truncation, and `RowGuard` builder entry point.
  - `report`: `Reporter` implementations (`ConsoleReporter`, `JsonReporter`, `HtmlReporter`). All Jackson imports live solely inside `JsonReporter`.
- **`rowguard-report-ui`** (React 19 + TypeScript + Vite):
  - Builds a completely self-contained HTML template (`dist/template.html`) via `vite-plugin-singlefile` with zero external requests and a Zod runtime contract test (`src/__tests__/contract.test.ts`) validated against `docs/assets/sample-result.json`.
  - Copied into `rowguard-core` classpath at `/report/template.html` during build.
- **`rowguard-cli`** (picocli CLI, zero Spring dependency):
  - Subcommands `scan` (PostgreSQL/MySQL/MariaDB routing + `.properties` `--config` support), `rules`, `explain`, credential/URL scrubbing (`PasswordResolver`, `JdbcUrlSanitizer`), exit codes `0`–`3`, and a shaded uber-jar (`rowguard-cli-<version>-all.jar`).
- **`rowguard-junit`**:
  - JUnit 5 `RowGuardAssertions` helpers (`assertNoBadRows(...)`) deriving entity classes, default schema, and physical naming strategy directly from a JPA `EntityManagerFactory` (including opt-in and incremental overloads).
- **`rowguard-maven-plugin`**:
  - Maven `verify`-phase Mojo (`rowguard:scan`) scanning compiled classes against read-only PostgreSQL, MySQL, or MariaDB databases with credential/URL scrubbing.
- **`rowguard-spring-boot-starter`**:
  - Isolated Spring Boot 4.2 auto-configuration (`RowGuardAutoConfiguration`) exposing a read-only Actuator endpoint (`/actuator/rowguard`, redacting observed values by default).
- **`rowguard-demo`** (isolated Spring Boot 4.2.x HR app):
  - Provides sample JPA entities, Docker Compose Postgres 16 + MySQL 8.4 + MariaDB 11.4 profiles, and deterministic `seed.sql` / `seed-mysql.sql` (18 known bad rows). No other module depends on `rowguard-demo`.

## 3. Design decisions and trade-offs

- **Pushdown SQL over ORM row loading**: Loading whole tables through Hibernate would OOM large tables and abort on the very first bad row. Pushdown `COUNT(*)` + `ORDER BY ... LIMIT N` queries run fast inside the database and find every bad column across the entire schema in one pass.
- **Neutral mapping model**: Isolating Hibernate 7.4 behind `MappingExtractor` and neutral Java records prevents ORM upgrades from leaking across rule logic, reporters, or tests.
- **`DbDialect` SPI**: Isolating quoting, `information_schema` column queries, type checks, and predicate expressions behind `DbDialect` cleanly supports PostgreSQL, MySQL, and MariaDB while keeping `SqlGuard` enforcement central.
- **Bytecode explicitness for `@Column(length)`**: JPA sets `@Column.length()` to default `255` in annotation metadata, making `@Column(nullable = false)` on a `text` column indistinguishable from `@Column(length = 255)`. Reading declared annotation parameters from bytecode via ClassGraph avoids false positives unless `length = ...` was written explicitly (or `--assume-default-length` is opted into).
- **Single-file HTML report**: Inlining React, CSS, and the JSON payload into one `.html` file makes CI artifact download and offline incident sharing trivial with zero server, CDN, or telemetry dependencies.
- **Read-only by construction**: Every connection runs `setReadOnly(true)`, `setAutoCommit(false)`, read-only session setup, and `rollback()`, backed by `SqlGuard.check(...)` verifying `SELECT`-only probes and `information_schema` identifier validation.

## 4. How to add a new rule (worked example)

Suppose you want to add `RG011` (a domain rule):

1. **Implement `Rule` in `rowguard-core/src/main/java/io/github/xi11a/rowguard/rule/`**:
   ```java
   public final class ExampleRule implements Rule {
     @Override public String id() { return "RG011"; }
     @Override public String title() { return "EXAMPLE_RULE"; }
     @Override public Severity severity() { return Severity.WARNING; }
     @Override public String description() { return "One-line summary."; }

     @Override
     public boolean appliesTo(ColumnMapping col, RuleContext ctx) {
       return !col.hasConverter() && col.javaKind() == JavaKind.STRING;
     }

     @Override
     public Probe buildProbe(
         EntityMapping entity, ColumnMapping col,
         String schema, String table, String dbCol, RuleContext ctx) {
       DbDialect dialect = ctx.dialect();
       String qCol = dialect.quoteIdentifier(dbCol);
       String predicate = qCol + " IS NOT NULL AND " + qCol + " = ?";
       return Probe.of(
           dialect, schema, table, entity.idColumns(),
           dialect.castAsTextExpr(qCol), predicate, List.of(SqlParam.ofString("bad")));
     }
   }
   ```
   Always validate every SQL fragment with `SqlGuard.check(...)`, bind values as `?` parameters via `SqlParam`, and quote identifiers with `ctx.dialect().quoteIdentifier(...)`.
2. **Register it in `Rules.java`**: Add `new ExampleRule()` to `Rules.ALL`.
3. **Add rule documentation**: Create `docs/rules/RG011.md` (and copy to `rowguard-cli/src/main/resources/rules/RG011.md`) explaining what breaks, minimal reproducible example, data vs mapping fixes, and false positives.
4. **Add tests**:
   - Unit test in `RulesTest.java` verifying `appliesTo`, `Probe` SQL/bind params, and redaction.
   - Integration test against PostgreSQL 16 (Testcontainers).
   - Run `./mvnw -B spotless:apply verify` and ensure `rowguard-core` JaCoCo line coverage stays >= 80%.
