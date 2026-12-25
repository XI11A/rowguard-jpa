import { Search } from 'lucide-react'
import { useMemo, useState } from 'react'
import { CLI_FLAGS } from '../../data/docsData'
import { Callout } from '../Callout'
import { CodeBlock } from '../CodeBlock'

export function CliReferenceSection() {
  const [query, setQuery] = useState('')

  const filteredFlags = useMemo(() => {
    const q = query.trim().toLowerCase()
    if (!q) return CLI_FLAGS
    return CLI_FLAGS.filter(
      (f) =>
        f.flag.toLowerCase().includes(q) ||
        f.configKey.toLowerCase().includes(q) ||
        f.description.toLowerCase().includes(q),
    )
  }, [query])

  return (
    <div className="space-y-10">
      <header className="border-b border-slate-200 pb-6 dark:border-slate-800">
        <p className="mb-1 text-xs font-semibold uppercase tracking-widest text-teal-700 dark:text-teal-400">
          Core Reference
        </p>
        <h1 className="text-3xl font-bold tracking-tight text-slate-900 dark:text-slate-50">
          CLI Reference &amp; Exit Codes
        </h1>
        <p className="mt-2 text-base text-slate-600 dark:text-slate-300">
          Complete reference for <code className="font-mono">rowguard-cli</code> (Picocli, zero Spring
          dependencies) including subcommands, every <code className="font-mono">scan</code> flag,
          password handling, and CI exit codes.
        </p>
      </header>

      <section id="cli-subcommands" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">Subcommands</h2>
        <CodeBlock
          language="bash"
          title="CLI subcommands"
          code={`rowguard scan [OPTIONS]     # Run read-only scan against PostgreSQL, MySQL, or MariaDB
rowguard rules              # List built-in rules RG001..RG010 with severities
rowguard explain RG001      # Print detailed rule explanation, examples, and fixes
rowguard --version          # Print tool version
rowguard --help             # Show CLI usage summary`}
        />
      </section>

      <section id="cli-flags" className="scroll-mt-20 space-y-4">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
            All <code className="font-mono">scan</code> Flags
          </h2>
          <div className="relative w-full sm:w-72">
            <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
            <input
              type="text"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Filter flags or config keys..."
              className="w-full rounded-lg border border-slate-300 bg-white py-1.5 pl-9 pr-3 text-xs text-slate-900 placeholder-slate-400 focus:border-teal-600 focus:outline-none dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
            />
          </div>
        </div>

        <div className="overflow-x-auto rounded-lg border border-slate-200 dark:border-slate-800">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-slate-200 bg-slate-50 uppercase text-slate-500 dark:border-slate-800 dark:bg-slate-900 dark:text-slate-400">
              <tr>
                <th className="px-3.5 py-2.5 font-semibold">Flag</th>
                <th className="px-3.5 py-2.5 font-semibold">Default</th>
                <th className="px-3.5 py-2.5 font-semibold">Config Key</th>
                <th className="px-3.5 py-2.5 font-semibold">Description</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200 bg-white text-slate-700 dark:divide-slate-800 dark:bg-slate-950/60 dark:text-slate-300">
              {filteredFlags.map((f) => (
                <tr key={f.flag}>
                  <td className="whitespace-nowrap px-3.5 py-2.5 font-mono font-semibold text-teal-700 dark:text-teal-300">
                    {f.flag} <span className="font-normal text-slate-400">{f.arg}</span>
                  </td>
                  <td className="whitespace-nowrap px-3.5 py-2.5 font-mono">{f.defaultVal}</td>
                  <td className="whitespace-nowrap px-3.5 py-2.5 font-mono text-slate-500 dark:text-slate-400">
                    {f.configKey}
                  </td>
                  <td className="px-3.5 py-2.5 leading-relaxed">
                    {f.description}
                    {f.repeatable && (
                      <span className="ml-1.5 inline-block rounded bg-slate-100 px-1.5 py-0.5 font-mono text-[10px] text-slate-600 dark:bg-slate-800 dark:text-slate-300">
                        repeatable
                      </span>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>

      <section id="cli-passwords" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          Password Resolution Rules
        </h2>
        <p className="text-sm text-slate-600 dark:text-slate-300">
          <code className="font-mono">PasswordResolver</code> enforces providing <strong>exactly one</strong>{' '}
          credential source. Combining multiple flags (or providing zero) exits immediately with code{' '}
          <code className="font-mono">2</code>:
        </p>
        <ul className="list-disc space-y-1.5 pl-5 text-sm text-slate-600 dark:text-slate-300">
          <li>
            <code className="font-mono">--password-env VAR</code> (recommended): fails if variable is unset or empty.
          </li>
          <li>
            <code className="font-mono">--password-file path</code>: reads UTF-8 file and strips trailing{' '}
            <code className="font-mono">\r</code> / <code className="font-mono">\n</code>.
          </li>
          <li>
            <code className="font-mono">--password literal</code> (discouraged): prints a security warning to stderr.
          </li>
        </ul>
        <Callout kind="danger" title="Credential scrubbing in error output">
          Even when JDBC connection setup or reporting throws an exception,{' '}
          <code className="font-mono">JdbcUrlSanitizer</code> strips userinfo credentials from JDBC URLs
          and redacts any resolved secret before writing messages.
        </Callout>
      </section>

      <section id="cli-exits" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          Exit Codes &amp; <code className="font-mono">--fail-on</code>
        </h2>
        <div className="overflow-x-auto rounded-lg border border-slate-200 dark:border-slate-800">
          <table className="w-full text-left text-sm">
            <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase text-slate-500 dark:border-slate-800 dark:bg-slate-900 dark:text-slate-400">
              <tr>
                <th className="px-4 py-2.5 font-semibold">Code</th>
                <th className="px-4 py-2.5 font-semibold">Meaning</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200 bg-white text-slate-700 dark:divide-slate-800 dark:bg-slate-950/60 dark:text-slate-300">
              <tr>
                <td className="px-4 py-2.5 font-mono font-bold text-emerald-700 dark:text-emerald-400">0</td>
                <td className="px-4 py-2.5">Scan succeeded with zero findings meeting the <code className="font-mono">--fail-on</code> threshold.</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-mono font-bold text-amber-700 dark:text-amber-400">1</td>
                <td className="px-4 py-2.5">Findings reached threshold (<code className="font-mono">error</code> by default, or <code className="font-mono">warning</code>). Never returned with <code className="font-mono">--fail-on none</code>.</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-mono font-bold text-rose-700 dark:text-rose-400">2</td>
                <td className="px-4 py-2.5">Invalid CLI flags, missing <code className="font-mono">--classes</code>/<code className="font-mono">--jdbc-url</code>, conflicting options (<code className="font-mono">--quiet --verbose</code>), or malformed <code className="font-mono">--config</code>.</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-mono font-bold text-rose-700 dark:text-rose-400">3</td>
                <td className="px-4 py-2.5">Runtime failure (database connection refused, auth error, entity classloading failure, or report write I/O error).</td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </div>
  )
}
