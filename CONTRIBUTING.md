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

### Maven Central (Central Portal) publishing

The `central` Maven profile attaches `-sources.jar` (`maven-source-plugin`), `-javadoc.jar` (`maven-javadoc-plugin`), GPG signatures (`maven-gpg-plugin`), and publishes all library modules via `central-publishing-maven-plugin` (excluding `rowguard-demo` and `rowguard-report-ui`).

#### One-time Sonatype & GitHub setup
1. Sign in to [central.sonatype.com](https://central.sonatype.com/) (GitHub OAuth) and verify your `io.github.xi11a` namespace.
2. Generate a **User Token** in Central Portal (**Account → Generate User Token**).
3. Generate and publish a GPG key pair (if you don't already have one):
   ```bash
   gpg --full-generate-key
   gpg --keyserver keyserver.ubuntu.com --send-keys <KEY_ID>
   gpg --armor --export-secret-keys <KEY_ID>
   ```
4. Add four repository secrets in GitHub (**Settings → Secrets and variables → Actions**):
   - `CENTRAL_TOKEN_USERNAME`
   - `CENTRAL_TOKEN_PASSWORD`
   - `MAVEN_GPG_PRIVATE_KEY` (armored private key output above)
   - `MAVEN_GPG_PASSPHRASE`

Once configured, pushing a `v*` tag (or running the **Release** workflow manually via `workflow_dispatch`) signs and publishes to Maven Central automatically.

#### Local manual deploy / dry-run
```bash
# Dry-run bundle locally (creates target/central-publishing/central-bundle.zip without uploading):
./mvnw -B -Pcentral -DskipTests -DskipITs -Dgpg.skip=true -Dcentral.skipUpload=true deploy

# Full signed upload (requires <server><id>central</id>...</server> in ~/.m2/settings.xml):
./mvnw -B -Pcentral -DskipTests -DskipITs deploy
```
