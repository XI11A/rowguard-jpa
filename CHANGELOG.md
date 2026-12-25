# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [2.0.0] - 2026-12-25

### Added
- **Multi-database GA release** supporting **PostgreSQL 16+**, **MySQL 8.x**, and **MariaDB 11.x** across `rowguard-core`, `rowguard-cli`, `rowguard-junit`, `rowguard-maven-plugin`, `rowguard-spring-boot-starter`, and `rowguard-report-ui` (incorporating M17–M19).
- M19 v2.0.0 GA release readiness: updated `Dockerfile`, `README.md`, `ARCHITECTURE.md`, `docs/ci-usage.md`, and `run-demo.sh` (`--db postgres|mysql|mariadb`) for multi-DB PostgreSQL 16+, MySQL 8.x, and MariaDB 11.x workflows.

## [2.0.0-beta.1] - 2026-12-25

### Added
- M18 multi-DB ecosystem integration: multi-DB `DataSource` and `DbDialect` routing across `rowguard-cli` (`ScanCommand`) and `rowguard-maven-plugin` (`RowGuardScanMojo`) with bundled `mysql-connector-j` & `mariadb-java-client`, auto-resolved default schema/catalog across CLI, Mojo, and `rowguard-spring-boot-starter` (`RowGuardProperties` + `excludeColumns`), `RG006`–`RG010` severity fallback parity in `rowguard-report-ui`, `rowguard-demo/seed-mysql.sql` + Compose `mysql`/`mariadb` profiles, and end-to-end CLI MySQL 8.4 + Mojo MariaDB 11.4 Testcontainers ITs.

## [2.0.0-alpha.1] - 2026-12-25

### Added
- M17 MySQL 8.x & MariaDB 11.x core support: `MySqlDialect` and `MariaDbDialect` (`AbstractMySqlFamilyDialect`), `DialectRegistry` multi-DB routing (`jdbc:mysql:`, `jdbc:mariadb:`), `SqlGuard` & `Probe` backtick identifier handling, catalog auto-resolution, pinned `mysql-connector-j` `26.10.0` & `mariadb-java-client` `4.0.0`, and Testcontainers MySQL 8.4 + MariaDB 11.4 integration suite (`RG001`–`RG010` + `--changed-since`).

## [1.0.0] - 2026-12-25

### Added
- M16 v1.0 GA polish: `--exclude-column` glob filtering (`RowGuard.Builder.excludeColumn(...)`, CLI `--exclude-column`, and Mojo `excludeColumns`), CLI `.properties` config file support (`--config <path>` via `CliConfigFile` with CLI flag overrides), `RowGuardAssertions` opt-in & incremental overloads (`includeOptInRules`, `changedSince` + `watermarkColumn`), and refreshed `ARCHITECTURE.md` / `README.md`.

## [0.9.0] - 2026-12-25

### Added
- M15 database dialect abstraction: `DbDialect` SPI, `DialectId`, `DialectRegistry`, `SqlFragment`, and `PostgresDialect` extracting PostgreSQL quoting, read-only session setup, `information_schema` inspection, type compatibility checks, pushdown predicates (`RG001`–`RG010`), and watermark filtering across `RuleEngine`, `SchemaIntrospector`, `Probe`, `ReadOnlyConnectionSupport`, `HibernateMappingExtractor`, and `RowGuard.Builder.dialect(...)`.

## [0.8.0] - 2026-12-25

### Added
- M14 read-only Spring Boot starter (`rowguard-spring-boot-starter`): isolated Spring Boot 4.2.x auto-configuration (`RowGuardAutoConfiguration`, `RowGuardProperties`, `RowGuardScanner`) and read-only `/actuator/rowguard` endpoint (`RowGuardEndpoint`, `redactValues = true` default, TTL cache), `ApplicationContextRunner` unit tests, and `@SpringBootTest` Testcontainers `RowGuardEndpointIT`.

## [0.7.0] - 2026-12-25

### Added
- M13 Maven verify-phase plugin (`rowguard-maven-plugin`): `rowguard:scan` Mojo (`RowGuardScanMojo`) bound to `verify` with `MavenCredentialSupport` secret/URL scrubbing, `passwordEnv`/`passwordFile`/`password`, incremental/opt-in/redaction/report configuration, `README.md` snippet, unit tests, and Testcontainers `RowGuardScanMojoIT`.

## [0.6.0] - 2026-12-25

### Added
- M12 incremental scanning: `IncrementalConfig`, `SqlParam.TimestampParam`, `Probe.withWatermark(...)`, `SchemaIntrospector.ColumnMetadata.isTemporalWatermark()`, `RowGuard.Builder.changedSince(...)` / `watermarkColumn(...)`, `--changed-since` and `--watermark-column` CLI flags, `MISSING_WATERMARK_COLUMN` / `INVALID_WATERMARK_COLUMN` skip notices, unit tests, and Testcontainers `IncrementalScanIT`.

## [0.5.0] - 2026-12-25

### Added
- M11 opt-in orphan foreign key integrity rule: `ForeignKeyTarget` extraction for single-column `@ManyToOne`/`@OneToOne` associations in `HibernateMappingExtractor`, `RG010` (`ORPHAN_FOREIGN_KEY`, opt-in via `Rule.optIn()`, `Rules.defaults()` vs `Rules.all()`, `--include-opt-in`, and `RowGuard.Builder.includeOptInRules(true)`), cross-table target validation (`MISSING_TARGET_TABLE`, `MISSING_TARGET_COLUMN`, `TYPE_MISMATCH` notices) in `RuleEngine`, `docs/rules/RG010.md` synced with `rowguard explain`, unit tests, and Testcontainers `OrphanForeignKeyRuleIT`.

## [0.4.0] - 2026-12-25

### Added
- M10 temporal & JSON column shape rules: `JsonShape` (`NONE`, `ANY`, `OBJECT`, `ARRAY`) extraction in `HibernateMappingExtractor`, `RG008` (`INVALID_TEMPORAL_FORMAT` using PostgreSQL 16 `pg_input_is_valid`), `RG009` (`INVALID_JSON_SHAPE` validating JSON syntax and `object`/`array` shape), `docs/rules/RG008.md`–`RG009.md` synced with `rowguard explain`, unit tests, and Testcontainers `TemporalAndJsonRulesIT`.

## [0.3.0] - 2026-12-25

### Added
- M9 numeric & UUID integrity rules: `RG006` (`NUMERIC_OVERFLOW` checking Java `byte`/`short`/`int`/`long`/`float` bounds via `SqlParam.BigDecimalParam`), `RG007` (`INVALID_UUID` checking canonical UUID syntax on `java.util.UUID` columns), `docs/rules/RG006.md`–`RG007.md` synced with `rowguard explain`, unit tests, and Testcontainers `NumericAndUuidRulesIT`.

## [0.2.0] - 2026-12-25

### Added
- M8 JUnit 5 helper module (`rowguard-junit`): `RowGuardAssertions.assertNoBadRows(entityManagerFactory, dataSource)` (plus severity threshold and builder customizer overloads), unit tests, and Testcontainers `RowGuardAssertionsIT`.

### Fixed
- `HibernateMappingExtractor`: enabled `ignoreClassVisibility()` in `BytecodeAnnotationIndex` so package-private JPA entity classes preserve explicit `@Column(length = ...)` metadata.

## [0.1.0] - 2026-12-25

### Added
- M0 project skeleton: parent POM with pinned dependency management, Spotless formatting, Maven Wrapper, module stubs (`rowguard-core`, `rowguard-cli`, `rowguard-report-ui`, `rowguard-demo`), Apache-2.0 license, and GitHub Actions CI workflow.
- M1 mapping extraction: neutral mapping model records, `MappingExtractor` with Hibernate 7.4 offline metadata bootstrapping and reflection fallback, ClassGraph entity scanning, naming strategy options, and HR demo entities.
- M2 pushdown rules (`RG001`–`RG003`), `SqlGuard` `SELECT`-only enforcement, `information_schema.columns` identifier validation and quoting, read-only transaction handling, ClassGraph bytecode `lengthExplicit` detection, `RowGuard` builder API, `rowguard-demo/seed.sql` + `docker-compose.yml`, and Testcontainers PostgreSQL 16 integration tests.
- M3 pushdown rules (`RG004`, `RG005`), `RG003`/`RG004` de-duplication, `CUSTOM_CONVERTER` skip notices, `--assume-default-length` rule semantics, redaction/truncation across all rules, and full 18-row demo acceptance verification.
- M4 reporting layer: `Reporter` interface, `JsonReporter` (isolating Jackson 2.21.10 with ISO-8601 UTC instants and golden normalization), `ConsoleReporter` (ASCII table, notices, verdict, written paths, quiet/verbose, `NO_COLOR`/TTY ANSI handling), `HtmlReporter` with self-contained `/report/template.html` placeholder and inline script escaping, deterministic mapping extraction order, unit tests, and `GoldenReportIT` matching `docs/assets/sample-result.json`.
- M5 React HTML report UI: React 19 + TypeScript + Vite single-file build (`vite-plugin-singlefile`) wired into `rowguard-core` (`/report/template.html`), summary cards, sensitivity banner, sortable & expandable column findings table, copyable row IDs and suggested SQL warnings, filters, notices tab, light/dark mode (`prefers-color-scheme` + toggle), responsive 360px layout, `?demo` dev fixture mode, Vitest UI tests, Zod Java↔UI contract test against `docs/assets/sample-result.json`, and CI Node 22 pipeline integration.
- M6 picocli CLI (`rowguard-cli`) & demo runner: `scan`, `rules`, `explain`, and `--version` commands, exit codes `0`/`1`/`2`/`3`, `--password-env`/`--password-file`/`--password` (with shell-history warning and credential/URL scrubbing), shaded runnable `rowguard-cli-<version>-all.jar`, `bin/rowguard` + `bin/rowguard.bat` wrappers, `run-demo.sh` + `run-demo.ps1`, unit tests, and Testcontainers `ScanCommandIT`.
- M7 documentation, packaging, coverage gate & release prep: full `README.md`, `ARCHITECTURE.md`, `docs/rules/RG001.md`–`RG005.md` (verified against `rowguard explain`), `docs/ci-usage.md`, `docs/assets/report-screenshot.png`, `CONTRIBUTING.md`, `SECURITY.md`, `CODE_OF_CONDUCT.md`, GitHub issue/PR templates, Dependabot, CodeQL, JaCoCo >= 80% line coverage enforcement on `rowguard-core`, CI report artifact uploads, multi-stage `Dockerfile`, and tag-based `.github/workflows/release.yml`.
