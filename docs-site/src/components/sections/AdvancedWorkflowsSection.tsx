import { Callout } from '../Callout'
import { CodeBlock } from '../CodeBlock'

export function AdvancedWorkflowsSection() {
  return (
    <div className="space-y-10">
      <header className="border-b border-slate-200 pb-6 dark:border-slate-800">
        <p className="mb-1 text-xs font-semibold uppercase tracking-widest text-teal-700 dark:text-teal-400">
          Operations &amp; Workarounds
        </p>
        <h1 className="text-3xl font-bold tracking-tight text-slate-900 dark:text-slate-50">
          CI, Incremental Scans, Filtering &amp; Reports
        </h1>
        <p className="mt-2 text-base text-slate-600 dark:text-slate-300">
          Scale scans to large production replicas using timestamp watermarks, surgical glob
          exclusions, custom naming strategies, and CI artifact reporting.
        </p>
      </header>

      <section id="wf-incremental" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          Incremental Scanning (<code className="font-mono">--changed-since</code>)
        </h2>
        <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          When <code className="font-mono">--changed-since &lt;iso-instant&gt;</code> is provided, every
          probe adds a bound parameterized <code className="font-mono">watermark &gt;= ?</code> predicate.
          Supported database watermark column types are{' '}
          <code className="font-mono">timestamp</code>, <code className="font-mono">timestamptz</code>,{' '}
          <code className="font-mono">datetime</code>, and <code className="font-mono">date</code>.
        </p>
        <p className="text-sm text-slate-600 dark:text-slate-300">
          <code className="font-mono">IncrementalConfig</code> resolves the watermark column for each
          entity in strict precedence order:
        </p>
        <ol className="list-decimal space-y-1 pl-5 font-mono text-xs text-slate-700 dark:text-slate-300">
          <li>entity.entityName() (e.g. demo.hr.Employee=modified_at)</li>
          <li>entity.javaClass()</li>
          <li>schema + &quot;.&quot; + entity.table() (e.g. public.employees=modified_at)</li>
          <li>entity.table() (e.g. employees=modified_at)</li>
          <li>defaultWatermarkColumn (e.g. --watermark-column updated_at)</li>
        </ol>
        <CodeBlock
          language="bash"
          title="Mixed default + per-table watermark overrides"
          code={`java -jar rowguard-cli-2.0.0-all.jar scan \\
  --classes target/classes \\
  --jdbc-url "jdbc:postgresql://replica:5432/app" \\
  --user rowguard_ro --password-env ROWGUARD_DB_PASSWORD \\
  --changed-since 2026-12-20T00:00:00Z \\
  --watermark-column updated_at \\
  --watermark-column audit_events=created_at`}
        />
        <Callout kind="note" title="What happens if a table has no valid watermark column?">
          If an entity&apos;s physical table lacks the resolved watermark column, it emits{' '}
          <code className="font-mono">MISSING_WATERMARK_COLUMN</code>; if the column exists with a
          non-temporal type, it emits <code className="font-mono">INVALID_WATERMARK_COLUMN</code>. Both
          skip the entity safely instead of failing the scan.
        </Callout>
      </section>

      <section id="wf-exclusions" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          Entity, Table &amp; Column Glob Exclusions
        </h2>
        <p className="text-sm text-slate-600 dark:text-slate-300">
          All exclusion flags are repeatable and evaluated with Java NIO glob syntax (<code className="font-mono">FileSystem.getPathMatcher(&quot;glob:...&quot;)</code>).
          <code className="font-mono"> --exclude-column</code> matches any of four target strings:
        </p>
        <ul className="list-disc space-y-1 pl-5 font-mono text-xs text-slate-700 dark:text-slate-300">
          <li>columnName — e.g. legacy_blob</li>
          <li>entityName.columnName — e.g. com.acme.Employee.legacy_blob</li>
          <li>tableName.columnName — e.g. employees.legacy_blob</li>
          <li>entityName.attributePath — e.g. com.acme.Employee.address.postalCode (supports @Embedded paths)</li>
        </ul>
      </section>

      <section id="wf-naming" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          Naming Strategies &amp; Classpath Loading
        </h2>
        <p className="text-sm text-slate-600 dark:text-slate-300">
          Use <code className="font-mono">--naming-strategy</code> to match how your application boots
          Hibernate:
        </p>
        <ul className="list-disc space-y-1.5 pl-5 text-sm text-slate-600 dark:text-slate-300">
          <li>
            <code className="font-mono">spring</code> (default): Hibernate{' '}
            <code className="font-mono">CamelCaseToUnderscoresNamingStrategy</code> (matches Spring Boot default snake_case).
          </li>
          <li>
            <code className="font-mono">jpa</code>: Hibernate{' '}
            <code className="font-mono">PhysicalNamingStrategyStandardImpl</code> (uses exact Java/annotation identifiers).
          </li>
          <li>
            <code className="font-mono">com.acme.CustomNamingStrategy</code>: any FQCN implementing{' '}
            <code className="font-mono">org.hibernate.boot.model.naming.PhysicalNamingStrategy</code>{' '}
            (supply its JAR via <code className="font-mono">--classpath</code> if outside <code className="font-mono">--classes</code>).
          </li>
        </ul>
      </section>

      <section id="wf-ci" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          GitHub Actions Workflow &amp; JSON/HTML Reports
        </h2>
        <CodeBlock
          language="yaml"
          title=".github/workflows/rowguard-scan.yml"
          code={`name: JPA Data Integrity Scan

on:
  pull_request:
    branches: [ main ]
  schedule:
    - cron: '0 4 * * 1-5'

jobs:
  rowguard-scan:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: temurin
          java-version: '21'

      - run: ./mvnw -B test-compile

      - name: Download rowguard CLI
        run: |
          curl -fsSL -o rowguard-cli.jar \\
            https://github.com/xi11a/rowguard-jpa/releases/download/v2.0.0/rowguard-cli-2.0.0-all.jar

      - name: Run scan against staging replica
        env:
          ROWGUARD_DB_PASSWORD: \${{ secrets.STAGING_ROWGUARD_RO_PASSWORD }}
        run: |
          java -jar rowguard-cli.jar scan \\
            --classes target/classes \\
            --jdbc-url "\${{ vars.STAGING_JDBC_URL }}" \\
            --user rowguard_ro \\
            --password-env ROWGUARD_DB_PASSWORD \\
            --statement-timeout 30 \\
            --redact-values \\
            --fail-on error \\
            --report target/rowguard-report.html \\
            --json target/rowguard-report.json

      - if: always()
        uses: actions/upload-artifact@v4
        with:
          name: rowguard-reports
          path: |
            target/rowguard-report.html
            target/rowguard-report.json`}
        />
        <p className="text-sm text-slate-600 dark:text-slate-300">
          The <code className="font-mono">--json</code> report serializes{' '}
          <code className="font-mono">ScanResult</code> (<code className="font-mono">meta</code>,{' '}
          <code className="font-mono">summaries</code>, <code className="font-mono">findings</code>,{' '}
          <code className="font-mono">notices</code>) with ISO-8601 UTC timestamps. In golden-file tests,
          call <code className="font-mono">JsonReporter.normalizeForGolden(result)</code> to normalize{' '}
          <code className="font-mono">toolVersion</code>, timestamps, <code className="font-mono">durationMs</code>, and{' '}
          <code className="font-mono">databaseVersion</code>.
        </p>
      </section>
    </div>
  )
}
