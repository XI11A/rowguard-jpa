# Contributing to rowguard-jpa

Thank you for helping improve `rowguard-jpa`!

## Prerequisites

- **Java 21+** (CI tests on Java 21 and Java 25)
- **Docker** (required for Testcontainers PostgreSQL 16 integration tests)
- **Node.js 22+** (optional locally — Maven builds `rowguard-report-ui` via `frontend-maven-plugin`, or run directly in `rowguard-report-ui/`)

## Development workflow

1. Build and run all unit tests, Testcontainers ITs, UI tests, Spotless check, and JaCoCo coverage check (>= 80% line coverage on `rowguard-core`):
   ```bash
   ./mvnw -B verify
   ```
2. Format Java sources before committing:
   ```bash
   ./mvnw -B spotless:apply
   ```
3. Run report UI lint, Vitest unit/contract tests, and single-file build directly:
   ```bash
   cd rowguard-report-ui
   npm ci
   npm run lint
   npm test
   npm run build
   ```
   Use `npm run dev` and open `http://localhost:5173/?demo` to preview the UI against `fixtures/demo-result.json`.

## Coding standards

- Follow **Conventional Commits** (`feat(core): ...`, `fix(cli): ...`, `docs: ...`).
- Preserve the **read-only guarantee**: all queries must go through `SqlGuard` (`SELECT`-only), use JDBC bind parameters for values, and validate/quote identifiers via `information_schema.columns`.
- Keep all Hibernate API calls strictly inside `MappingExtractor` (`rowguard-core`) and its tests.
- Keep `rowguard-core` and `rowguard-cli` free of Spring dependencies, and keep JSON serialization inside `JsonReporter`.
- Never log or print passwords or JDBC credentials.
- Document public classes and methods with Javadoc; use Java records for model types.
- See [ARCHITECTURE.md](ARCHITECTURE.md) for adding a new validation rule.

## Releasing (maintainers)

Automated release artifacts (shaded CLI jar, SHA-256 checksums, GitHub Release, and GHCR Docker image `ghcr.io/xi11a/rowguard-jpa`) are handled by `.github/workflows/release.yml` when pushing a `v*` tag:

```bash
git tag -a v0.1.0 -m "Release v0.1.0"
git push origin v0.1.0
```

### Manual Maven Central (Central Portal) publishing

1. Set the release version (remove `-SNAPSHOT`):
   ```bash
   ./mvnw -B versions:set -DnewVersion=0.1.0 -DgenerateBackupPoms=false
   ```
2. Configure `~/.m2/settings.xml` with your Central Portal username/token and GPG signing key.
3. Build, sign, and deploy `rowguard-core` (and `rowguard-cli`) via `central-publishing-maven-plugin` / GPG:
   ```bash
   ./mvnw -B -DskipTests clean deploy -Prelease
   ```
4. Verify the deployment bundle on [central.sonatype.com](https://central.sonatype.com/) and publish.
