# Using rowguard-jpa in CI

Run `rowguard-jpa` in CI against a **staging database snapshot or read-only replica** (avoid running unthrottled scans against primary production instances during peak traffic) so broken data drift is caught before deployment.

## GitHub Actions example

```yaml
name: JPA Data Integrity Scan

on:
  pull_request:
    branches: [ main ]
  schedule:
    - cron: '0 4 * * 1-5'

jobs:
  rowguard-scan:
    runs-on: ubuntu-latest
    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Set up Java 21
        uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '21'

      - name: Compile application classes
        run: ./mvnw -B test-compile

      - name: Download rowguard CLI jar
        run: |
          curl -fsSL -o rowguard-cli.jar \
            https://github.com/xi11a/rowguard-jpa/releases/download/v2.0.0/rowguard-cli-2.0.0-all.jar

      - name: Run rowguard scan (read-only user, redacted values)
        env:
          ROWGUARD_DB_PASSWORD: ${{ secrets.STAGING_ROWGUARD_RO_PASSWORD }}
        run: |
          java -jar rowguard-cli.jar scan \
            --classes target/classes \
            --jdbc-url "${{ vars.STAGING_JDBC_URL }}" \
            --user rowguard_ro \
            --password-env ROWGUARD_DB_PASSWORD \
            --statement-timeout 30 \
            --redact-values \
            --fail-on error \
            --report target/rowguard-report.html \
            --json target/rowguard-report.json

      - name: Upload rowguard HTML & JSON reports
        if: always()
        uses: actions/upload-artifact@v4
        with:
          name: rowguard-reports
          path: |
            target/rowguard-report.html
            target/rowguard-report.json
```

## Tips for CI pipelines

- **Supports PostgreSQL 16+, MySQL 8.x, and MariaDB 11.x**: omit `--schema` to auto-detect `"public"` on PostgreSQL or the JDBC catalog on MySQL/MariaDB.
- **Always use a read-only database role** granted only `SELECT` (plus `USAGE ON SCHEMA` on PostgreSQL) on target tables.
- **Pass `--redact-values`** when CI artifacts are downloadable by broader engineering teams so row contents are masked (`«redacted»`) while row IDs and counts remain visible.
- **Start with `--fail-on warning` or `--fail-on error`**: use `--fail-on none` temporarily during baseline onboarding while backfilling legacy rows.
- **Never pass `--password` inline**: use `--password-env` (with GitHub `secrets.*`) or `--password-file`.
