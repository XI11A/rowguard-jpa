import { Callout } from '../Callout'
import { CodeBlock } from '../CodeBlock'

export function SecuritySection() {
  return (
    <div className="space-y-10">
      <header className="border-b border-slate-200 pb-6 dark:border-slate-800">
        <p className="mb-1 text-xs font-semibold uppercase tracking-widest text-teal-700 dark:text-teal-400">
          Operations &amp; Workarounds
        </p>
        <h1 className="text-3xl font-bold tracking-tight text-slate-900 dark:text-slate-50">
          Read-Only Safety &amp; Security Architecture
        </h1>
        <p className="mt-2 text-base text-slate-600 dark:text-slate-300">
          Built to run safely against sensitive production replicas and staging snapshots with zero
          database writes, zero telemetry, and strict credential/PII controls.
        </p>
      </header>

      <section id="sec-guarantees" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          Zero-Write Guarantees
        </h2>
        <ul className="list-disc space-y-1.5 pl-5 text-sm text-slate-600 dark:text-slate-300">
          <li>
            <strong>Read-only JDBC connections</strong>: <code className="font-mono">ReadOnlyConnectionSupport</code>{' '}
            calls <code className="font-mono">connection.setReadOnly(true)</code> and{' '}
            <code className="font-mono">connection.setAutoCommit(false)</code> before any query executes.
          </li>
          <li>
            <strong>Server-side read-only transaction + timeout</strong>: Every dialect issues{' '}
            <code className="font-mono">SET TRANSACTION READ ONLY</code> plus an explicit timeout (<code className="font-mono">statement_timeout</code>,{' '}
            <code className="font-mono">MAX_EXECUTION_TIME</code>, or <code className="font-mono">max_statement_time</code>).
          </li>
          <li>
            <strong>Explicit rollback</strong>: Every scan transaction ends with{' '}
            <code className="font-mono">rollback()</code> and never calls <code className="font-mono">commit()</code>.
          </li>
        </ul>
      </section>

      <section id="sec-sqlguard" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          SqlGuard &amp; Identifier Validation
        </h2>
        <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          Before any statement reaches JDBC:
        </p>
        <ol className="list-decimal space-y-1.5 pl-5 text-sm text-slate-600 dark:text-slate-300">
          <li>
            <strong>SqlGuard.check(...)</strong> strips leading comments/whitespace, rejects stacked
            semicolons outside string/quoted literals, and requires the statement to begin with{' '}
            <code className="font-mono">SELECT</code>.
          </li>
          <li>
            <strong>SchemaIntrospector</strong> verifies every schema, table, and column name against{' '}
            <code className="font-mono">information_schema.columns</code> before emitting queries.
          </li>
          <li>
            <strong>Dialect quoting &amp; bind parameters</strong>: Every identifier is escaped and
            quoted via <code className="font-mono">DbDialect.quoteIdentifier(...)</code> (<code className="font-mono">&quot;...&quot;</code>{' '}
            or <code className="font-mono">`...`</code>, rejecting NUL bytes), and every runtime value is bound via{' '}
            <code className="font-mono">PreparedStatement</code> parameters (<code className="font-mono">?</code>).
          </li>
        </ol>
        <CodeBlock
          language="text"
          title="Example generated probe SQL (Postgres)"
          code={`SELECT "id" AS pk_0, LEFT("status"::text, 120) AS sample_val
FROM "public"."employees"
WHERE "status" IS NOT NULL AND "status"::text NOT IN (?, ?, ?)
ORDER BY "id" ASC
LIMIT ?`}
        />
      </section>

      <section id="sec-credentials" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          Credential, PII &amp; Network Hygiene
        </h2>
        <ul className="list-disc space-y-1.5 pl-5 text-sm text-slate-600 dark:text-slate-300">
          <li>
            <strong>No telemetry</strong>: Zero outbound HTTP calls from <code className="font-mono">rowguard-core</code>,{' '}
            <code className="font-mono">rowguard-cli</code>, or generated HTML reports. Only your configured JDBC connection is opened.
          </li>
          <li>
            <strong>URL &amp; exception sanitization</strong>: <code className="font-mono">JdbcUrlSanitizer</code>{' '}
            strips embedded passwords from JDBC URLs and scrubs secrets from error stack messages.
          </li>
          <li>
            <strong>PII redaction</strong>: Pass <code className="font-mono">--redact-values</code> in CLI/Maven
            (enabled by default in <code className="font-mono">rowguard-spring-boot-starter</code>) to replace
            sampled column values with <code className="font-mono">&laquo;redacted&raquo;</code> while retaining row IDs and counts.
          </li>
        </ul>

        <Callout kind="tip" title="Even HTML suggested SQL avoids executing writes">
          Remediation SQL snippets shown in the HTML report and <code className="font-mono">--verbose</code>{' '}
          console output are purely advisory text for engineers to review—<code className="font-mono">rowguard-jpa</code>{' '}
          never executes them.
        </Callout>
      </section>
    </div>
  )
}
