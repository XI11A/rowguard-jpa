import { Callout } from '../Callout'
import { CodeBlock } from '../CodeBlock'

export function ConfigReferenceSection() {
  return (
    <div className="space-y-10">
      <header className="border-b border-slate-200 pb-6 dark:border-slate-800">
        <p className="mb-1 text-xs font-semibold uppercase tracking-widest text-teal-700 dark:text-teal-400">
          Core Reference
        </p>
        <h1 className="text-3xl font-bold tracking-tight text-slate-900 dark:text-slate-50">
          Configuration Files (<code className="font-mono">--config</code>)
        </h1>
        <p className="mt-2 text-base text-slate-600 dark:text-slate-300">
          Store reusable non-secret defaults in a version-controlled <code className="font-mono">.properties</code>{' '}
          file via <code className="font-mono">--config rowguard.properties</code> and override individual
          flags per environment on the CLI.
        </p>
      </header>

      <section id="config-precedence" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          Precedence &amp; Key Normalization
        </h2>
        <ul className="list-disc space-y-1.5 pl-5 text-sm text-slate-600 dark:text-slate-300">
          <li>
            <strong>Explicit CLI flags always win</strong> over values loaded from <code className="font-mono">--config</code>.
          </li>
          <li>
            For repeatable options (<code className="font-mono">classes</code>, <code className="font-mono">classpath</code>,{' '}
            <code className="font-mono">excludeEntities</code>, <code className="font-mono">excludeTables</code>,{' '}
            <code className="font-mono">excludeColumns</code>, <code className="font-mono">watermarkColumns</code>), CLI
            arguments replace the corresponding file list when passed; <code className="font-mono">hibernate.*</code>{' '}
            properties merge with CLI <code className="font-mono">--hibernate-property</code> taking precedence per key.
          </li>
          <li>
            <code className="font-mono">CliConfigFile</code> normalizes keys case-insensitively by stripping hyphens
            and underscores—so <code className="font-mono">jdbcUrl</code>, <code className="font-mono">jdbc-url</code>,
            and <code className="font-mono">jdbc_url</code> are all equivalent.
          </li>
        </ul>

        <Callout kind="warning" title="Secret keys rejected in .properties files">
          Literal <code className="font-mono">password</code> is intentionally unsupported inside config
          files so credentials cannot be committed accidentally. Reference <code className="font-mono">passwordEnv</code>{' '}
          or <code className="font-mono">passwordFile</code> instead.
        </Callout>
      </section>

      <section id="config-keys" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          Supported Config Keys
        </h2>
        <div className="overflow-x-auto rounded-lg border border-slate-200 dark:border-slate-800">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-slate-200 bg-slate-50 uppercase text-slate-500 dark:border-slate-800 dark:bg-slate-900 dark:text-slate-400">
              <tr>
                <th className="px-3.5 py-2.5 font-semibold">Canonical Key</th>
                <th className="px-3.5 py-2.5 font-semibold">Aliases Accepted</th>
                <th className="px-3.5 py-2.5 font-semibold">Type / Format</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200 bg-white font-mono text-slate-700 dark:divide-slate-800 dark:bg-slate-950/60 dark:text-slate-300">
              <tr><td className="px-3.5 py-2">classes / classpath</td><td className="px-3.5 py-2">classes, classpath</td><td className="px-3.5 py-2 font-sans">Comma-separated paths</td></tr>
              <tr><td className="px-3.5 py-2">jdbcUrl / user</td><td className="px-3.5 py-2">jdbc-url, jdbc_url, user</td><td className="px-3.5 py-2 font-sans">String</td></tr>
              <tr><td className="px-3.5 py-2">passwordEnv / passwordFile</td><td className="px-3.5 py-2">password-env, password-file</td><td className="px-3.5 py-2 font-sans">Env var name / file path</td></tr>
              <tr><td className="px-3.5 py-2">schema / namingStrategy</td><td className="px-3.5 py-2">schema, naming-strategy</td><td className="px-3.5 py-2 font-sans">String / spring | jpa | FQCN</td></tr>
              <tr><td className="px-3.5 py-2">rules / includeOptIn</td><td className="px-3.5 py-2">rules, include-opt-in</td><td className="px-3.5 py-2 font-sans">default | all | RG001,... / boolean</td></tr>
              <tr><td className="px-3.5 py-2">excludeEntities / excludeTables / excludeColumns</td><td className="px-3.5 py-2">singular or plural</td><td className="px-3.5 py-2 font-sans">Comma-separated globs</td></tr>
              <tr><td className="px-3.5 py-2">maxFindingsPerRule / statementTimeout</td><td className="px-3.5 py-2">statement-timeout-seconds</td><td className="px-3.5 py-2 font-sans">Positive integer</td></tr>
              <tr><td className="px-3.5 py-2">assumeDefaultLength / redactValues</td><td className="px-3.5 py-2">kebab / snake / camel</td><td className="px-3.5 py-2 font-sans">true | false</td></tr>
              <tr><td className="px-3.5 py-2">changedSince / watermarkColumns</td><td className="px-3.5 py-2">watermark-column(s)</td><td className="px-3.5 py-2 font-sans">ISO instant / comma-separated col or table=col</td></tr>
              <tr><td className="px-3.5 py-2">report / json / failOn / quiet / verbose</td><td className="px-3.5 py-2">html-report, json-report, fail-on</td><td className="px-3.5 py-2 font-sans">Paths, threshold, booleans</td></tr>
              <tr><td className="px-3.5 py-2">hibernate.&lt;setting&gt;</td><td className="px-3.5 py-2">e.g. hibernate.hibernate.implicit_naming_strategy</td><td className="px-3.5 py-2 font-sans">Strips leading <code className="font-mono">hibernate.</code> and passes &lt;setting&gt; to Hibernate</td></tr>
            </tbody>
          </table>
        </div>
      </section>

      <section id="config-example" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          Annotated <code className="font-mono">rowguard.properties</code>
        </h2>
        <CodeBlock
          language="properties"
          title="rowguard.properties"
          code={`# Entity bytecode & classpath
classes=target/classes
classpath=libs/domain-enums.jar

# Connection (secret provided via env var name only)
jdbcUrl=jdbc:postgresql://staging-ro.internal:5432/orders_db
user=rowguard_ro
passwordEnv=ROWGUARD_DB_PASSWORD

# Mapping & filtering
namingStrategy=spring
rules=default
includeOptIn=true
excludeEntities=*AuditLog
excludeTables=flyway_schema_history,batch_*
excludeColumns=Employee.legacyBlob,*.internal_notes

# Safety & incremental mode
redactValues=true
statementTimeout=30
maxFindingsPerRule=100
changedSince=2026-12-01T00:00:00Z
watermarkColumns=updated_at,audit_events=created_at

# Reporters & CI gate
report=target/rowguard-report.html
json=target/rowguard-report.json
failOn=error

# CliConfigFile strips the outer 'hibernate.' prefix before calling applySetting(key, value)
hibernate.hibernate.implicit_naming_strategy=org.hibernate.boot.model.naming.ImplicitNamingStrategyComponentPathImpl`}
        />
      </section>
    </div>
  )
}
