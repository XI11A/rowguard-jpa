import { useState } from 'react'
import { Callout } from '../Callout'
import { CodeBlock } from '../CodeBlock'

type DbTab = 'postgres' | 'mysql' | 'mariadb'

export function DatabasesSection() {
  const [tab, setTab] = useState<DbTab>('postgres')

  return (
    <div className="space-y-10">
      <header className="border-b border-slate-200 pb-6 dark:border-slate-800">
        <p className="mb-1 text-xs font-semibold uppercase tracking-widest text-teal-700 dark:text-teal-400">
          Core Reference
        </p>
        <h1 className="text-3xl font-bold tracking-tight text-slate-900 dark:text-slate-50">
          Databases &amp; Dialects (v2.0.0)
        </h1>
        <p className="mt-2 text-base text-slate-600 dark:text-slate-300">
          <code className="font-mono">DialectRegistry.forJdbcUrl(...)</code> detects your database
          engine from the JDBC URL and configures identifier quoting, read-only session setup, timeouts,
          and pushdown SQL predicates automatically.
        </p>
      </header>

      <section id="db-matrix" className="scroll-mt-20 space-y-4">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          Dialect Capability Matrix
        </h2>
        <div className="overflow-x-auto rounded-lg border border-slate-200 dark:border-slate-800">
          <table className="w-full text-left text-sm">
            <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase text-slate-500 dark:border-slate-800 dark:bg-slate-900 dark:text-slate-400">
              <tr>
                <th className="px-4 py-3 font-semibold">Feature</th>
                <th className="px-4 py-3 font-semibold">PostgreSQL 16+</th>
                <th className="px-4 py-3 font-semibold">MySQL 8.x+</th>
                <th className="px-4 py-3 font-semibold">MariaDB 11.x+</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200 bg-white text-xs text-slate-700 dark:divide-slate-800 dark:bg-slate-950/60 dark:text-slate-300">
              <tr>
                <td className="px-4 py-2.5 font-semibold">JDBC Prefix</td>
                <td className="px-4 py-2.5 font-mono">jdbc:postgresql://</td>
                <td className="px-4 py-2.5 font-mono">jdbc:mysql://</td>
                <td className="px-4 py-2.5 font-mono">jdbc:mariadb://</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-semibold">Default Schema / Catalog</td>
                <td className="px-4 py-2.5 font-mono">&quot;public&quot;</td>
                <td className="px-4 py-2.5 font-mono">connection.getCatalog()</td>
                <td className="px-4 py-2.5 font-mono">connection.getCatalog()</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-semibold">Identifier Quoting</td>
                <td className="px-4 py-2.5 font-mono">&quot;col&quot;</td>
                <td className="px-4 py-2.5 font-mono">`col`</td>
                <td className="px-4 py-2.5 font-mono">`col`</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-semibold">Session Timeout SQL</td>
                <td className="px-4 py-2.5 font-mono">SET LOCAL statement_timeout = ms</td>
                <td className="px-4 py-2.5 font-mono">SET SESSION MAX_EXECUTION_TIME = ms</td>
                <td className="px-4 py-2.5 font-mono">SET SESSION max_statement_time = sec</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-semibold">Enum Case Check (RG001)</td>
                <td className="px-4 py-2.5 font-mono">col::text NOT IN (...)</td>
                <td className="px-4 py-2.5 font-mono">COLLATE utf8mb4_bin NOT IN (...)</td>
                <td className="px-4 py-2.5 font-mono">COLLATE utf8mb4_bin NOT IN (...)</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-semibold">Temporal Validation (RG008)</td>
                <td className="px-4 py-2.5 font-mono">pg_input_is_valid(col::text, ?)</td>
                <td className="px-4 py-2.5 font-mono">REGEXP + DATE_ADD(STR_TO_DATE(...))</td>
                <td className="px-4 py-2.5 font-mono">REGEXP + DATE_ADD(STR_TO_DATE(...))</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-semibold">JSON Shape Check (RG009)</td>
                <td className="px-4 py-2.5 font-mono">pg_input_is_valid + jsonb_typeof</td>
                <td className="px-4 py-2.5 font-mono">JSON_VALID + JSON_TYPE</td>
                <td className="px-4 py-2.5 font-mono">JSON_VALID + JSON_TYPE</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-semibold">All Rules RG001–RG010</td>
                <td className="px-4 py-2.5 font-semibold text-emerald-700 dark:text-emerald-400">Full support</td>
                <td className="px-4 py-2.5 font-semibold text-emerald-700 dark:text-emerald-400">Full support</td>
                <td className="px-4 py-2.5 font-semibold text-emerald-700 dark:text-emerald-400">Full support</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>

      <section id="db-grants" className="scroll-mt-20 space-y-4">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          Minimal Read-Only User Grants
        </h2>
        <p className="text-sm text-slate-600 dark:text-slate-300">
          Always connect with a least-privilege account granted only <code className="font-mono">SELECT</code>.
          Never use superuser or migration credentials in CI.
        </p>

        <div className="flex gap-2">
          {(['postgres', 'mysql', 'mariadb'] as DbTab[]).map((id) => (
            <button
              key={id}
              type="button"
              onClick={() => setTab(id)}
              className={`rounded-md px-3 py-1.5 text-xs font-semibold transition ${
                tab === id
                  ? 'bg-teal-700 text-white dark:bg-teal-500 dark:text-slate-950'
                  : 'bg-slate-100 text-slate-700 hover:bg-slate-200 dark:bg-slate-800 dark:text-slate-300'
              }`}
            >
              {id === 'postgres' ? 'PostgreSQL 16+' : id === 'mysql' ? 'MySQL 8.x+' : 'MariaDB 11.x+'}
            </button>
          ))}
        </div>

        {tab === 'postgres' && (
          <CodeBlock
            language="sql"
            title="PostgreSQL read-only role"
            code={`CREATE ROLE rowguard_ro WITH LOGIN PASSWORD 'change-me';
GRANT CONNECT ON DATABASE app_db TO rowguard_ro;
GRANT USAGE ON SCHEMA public TO rowguard_ro;
GRANT SELECT ON ALL TABLES IN SCHEMA public TO rowguard_ro;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT ON TABLES TO rowguard_ro;`}
          />
        )}

        {tab === 'mysql' && (
          <CodeBlock
            language="sql"
            title="MySQL 8.x read-only user"
            code={`CREATE USER 'rowguard_ro'@'%' IDENTIFIED BY 'change-me';
GRANT SELECT ON app_db.* TO 'rowguard_ro'@'%';
FLUSH PRIVILEGES;`}
          />
        )}

        {tab === 'mariadb' && (
          <CodeBlock
            language="sql"
            title="MariaDB 11.x read-only user"
            code={`CREATE USER 'rowguard_ro'@'%' IDENTIFIED BY 'change-me';
GRANT SELECT ON app_db.* TO 'rowguard_ro'@'%';
FLUSH PRIVILEGES;`}
          />
        )}
      </section>

      <section id="db-schema-resolution" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          Schema &amp; Catalog Auto-Detection
        </h2>
        <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          In v2.0.0, <code className="font-mono">RowGuard.Builder.schema</code> defaults to{' '}
          <code className="font-mono">null</code>. When omitted:
        </p>
        <ul className="list-disc space-y-1.5 pl-5 text-sm text-slate-600 dark:text-slate-300">
          <li>
            <strong>PostgreSQL</strong> defaults to <code className="font-mono">&quot;public&quot;</code> (or the explicit{' '}
            <code className="font-mono">--schema</code> / <code className="font-mono">@Table(schema = ...)</code>).
          </li>
          <li>
            <strong>MySQL &amp; MariaDB</strong> query <code className="font-mono">connection.getCatalog()</code>{' '}
            (the database name from <code className="font-mono">jdbc:mysql://host:3306/app_db</code>) and fall back
            to <code className="font-mono">connection.getSchema()</code>.
          </li>
        </ul>

        <Callout kind="warning" title="Entities with hardcoded @Table(schema = 'public')">
          If your entities explicitly declare <code className="font-mono">@Table(schema = &quot;public&quot;)</code>{' '}
          and you scan MySQL or MariaDB where the database name is <code className="font-mono">app_db</code>,
          either remove the hardcoded Postgres schema annotation or create a matching <code className="font-mono">public</code>{' '}
          catalog/view on the target database.
        </Callout>
      </section>
    </div>
  )
}
