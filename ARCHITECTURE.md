# Architecture

## 1. Pipeline overview

```text
 entity classes (dirs / jars)
        │  ClassGraph scan (EntityScanner)
        ▼
 Hibernate boot-time metadata (no DB connection, PostgreSQLDialect explicit)
        │  MappingExtractor (isolated behind neutral records)
        ▼
 List<EntityMapping> / List<ColumnMapping>
        │  RuleEngine: ask each applicable Rule for a SQL Probe
        ▼
 Read-only PostgreSQL transaction (setReadOnly, SET TRANSACTION READ ONLY, rollback)
        │  COUNT(*) + LIMIT sample query per probe (SqlGuard checked)
        ▼
 ScanResult (Meta, ColumnSummary, Finding, Notice)
        │
        ├── ConsoleReporter (plain-ASCII / optional ANSI summary table)
        ├── JsonReporter    (isolated Jackson serializer)
        └── HtmlReporter    (injects JSON into single-file /report/template.html)
```

## 2. Module responsibilities

- **`rowguard-core`** (Java library, zero Spring dependency):
  - `mapping`: Discovers JPA-annotated classes via ClassGraph (`EntityScanner`), inspects bytecode annotation explicitness (`BytecodeAnnotationIndex`), and extracts neutral mapping records (`EntityMapping`, `ColumnMapping`, `EnumMapping`) inside `HibernateMappingExtractor`. All `org.hibernate.*` imports are isolated here.
  - `model`: Immutable Java records (`Meta`, `ColumnSummary`, `Finding`, `Notice`, `ScanResult`, `Severity`).
  - `sql`: `SqlGuard` enforces `SELECT`-only statements; `SchemaIntrospector` validates identifiers against `information_schema.columns`; `SqlIdentifier` quotes PostgreSQL identifiers safely.
  - `rule` & `engine`: Pushdown SQL probe definitions (`RG001`–`RG005`), de-duplication, read-only transaction runner (`ReadOnlyConnectionSupport`), redaction/truncation, and `RowGuard` builder entry point.
  - `report`: `Reporter` implementations (`ConsoleReporter`, `JsonReporter`, `HtmlReporter`). All Jackson imports live solely inside `JsonReporter`.
- **`rowguard-report-ui`** (React 19 + TypeScript + Vite):
  - Builds a completely self-contained HTML template (`dist/template.html`) via `vite-plugin-singlefile` with zero external requests and a Zod runtime contract test (`src/__tests__/contract.test.ts`) validated against `docs/assets/sample-result.json`.
  - Copied into `rowguard-core` classpath at `/report/template.html` during build.
- **`rowguard-cli`** (picocli CLI, zero Spring dependency):
  - Subcommands `scan`, `rules`, `explain`, credential/URL scrubbing (`PasswordResolver`, `JdbcUrlSanitizer`), exit codes `0`–`3`, and a shaded uber-jar (`rowguard-cli-<version>-all.jar`).
- **`rowguard-demo`** (isolated Spring Boot 4.2.x HR app):
  - Provides sample JPA entities, Docker Compose Postgres 16 setup, and deterministic `seed.sql` (18 known bad rows). No other module depends on `rowguard-demo`.

## 3. Design decisions and trade-offs

- **Pushdown SQL over ORM row loading**: Loading whole tables through Hibernate would OOM large tables and abort on the very first bad row. Pushdown `COUNT(*)` + `ORDER BY ... LIMIT N` queries run fast inside PostgreSQL and find every bad column across the entire schema in one pass.
- **Neutral mapping model**: Isolating Hibernate 7.4 behind `MappingExtractor` and neutral Java records prevents ORM upgrades from leaking across rule logic, reporters, or tests.
- **Bytecode explicitness for `@Column(length)`**: JPA sets `@Column.length()` to default `255` in annotation metadata, making `@Column(nullable = false)` on a `text` column indistinguishable from `@Column(length = 255)`. Reading declared annotation parameters from bytecode via ClassGraph avoids false positives unless `length = ...` was written explicitly (or `--assume-default-length` is opted into).
- **Single-file HTML report**: Inlining React, CSS, and the JSON payload into one `.html` file makes CI artifact download and offline incident sharing trivial with zero server, CDN, or telemetry dependencies.
- **Read-only by construction**: Every connection runs `setReadOnly(true)`, `setAutoCommit(false)`, `SET TRANSACTION READ ONLY`, and `rollback()`, backed by `SqlGuard.check(...)` verifying `SELECT`-only probes and `information_schema` identifier validation.

## 4. How to add a new rule (worked example)

Suppose you want to add `RG006` (`NEGATIVE_POSITIVE_ONLY` or similar domain rule):

1. **Implement `Rule` in `rowguard-core/src/main/java/io/github/xi11a/rowguard/rule/`**:
   ```java
   public final class ExampleRule implements Rule {
     @Override public String id() { return "RG006"; }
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
       String qSchema = SqlIdentifier.quote(schema);
       String qTable = SqlIdentifier.quote(table);
       String qCol = SqlIdentifier.quote(dbCol);
       String predicate = qCol + " IS NOT NULL AND " + qCol + " = ?";
       // Build Probe with SqlGuard-safe SELECT COUNT(*) and ORDER BY id LIMIT ?
       ...
     }
   }
   ```
   Always validate every SQL fragment with `SqlGuard.check(...)`, bind values as `?` parameters via `SqlParam`, and quote identifiers with `SqlIdentifier.quote(...)`.
2. **Register it in `Rules.java`**: Add `new ExampleRule()` to `Rules.ALL`.
3. **Add rule documentation**: Create `docs/rules/RG006.md` (and copy to `rowguard-cli/src/main/resources/rules/RG006.md`) explaining what breaks, minimal reproducible example, data vs mapping fixes, and false positives.
4. **Add tests**:
   - Unit test in `RulesTest.java` verifying `appliesTo`, `Probe` SQL/bind params, and redaction.
   - Integration test against PostgreSQL 16 (Testcontainers).
   - Run `./mvnw -B spotless:apply verify` and ensure `rowguard-core` JaCoCo line coverage stays >= 80%.
