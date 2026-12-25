import { ChevronDown, ChevronRight, Search } from 'lucide-react'
import { useMemo, useState } from 'react'
import { RULES } from '../../data/docsData'
import { CodeBlock } from '../CodeBlock'

export function RulesSection() {
  const [filterText, setFilterText] = useState('')
  const [severityFilter, setSeverityFilter] = useState<'ALL' | 'ERROR' | 'WARNING' | 'OPT_IN'>('ALL')
  const [expanded, setExpanded] = useState<Record<string, boolean>>({ RG001: true })

  const filtered = useMemo(() => {
    return RULES.filter((rule) => {
      if (severityFilter === 'ERROR' && rule.severity !== 'ERROR') return false
      if (severityFilter === 'WARNING' && rule.severity !== 'WARNING') return false
      if (severityFilter === 'OPT_IN' && !rule.optIn) return false
      const q = filterText.trim().toLowerCase()
      if (!q) return true
      return (
        rule.id.toLowerCase().includes(q) ||
        rule.name.toLowerCase().includes(q) ||
        rule.summary.toLowerCase().includes(q) ||
        rule.appliesWhen.toLowerCase().includes(q)
      )
    })
  }, [filterText, severityFilter])

  const toggle = (id: string) => {
    setExpanded((prev) => ({ ...prev, [id]: !prev[id] }))
  }

  return (
    <div className="space-y-10">
      <header className="border-b border-slate-200 pb-6 dark:border-slate-800">
        <p className="mb-1 text-xs font-semibold uppercase tracking-widest text-teal-700 dark:text-teal-400">
          Core Reference
        </p>
        <h1 className="text-3xl font-bold tracking-tight text-slate-900 dark:text-slate-50">
          Rules Reference (RG001–RG010)
        </h1>
        <p className="mt-2 text-base text-slate-600 dark:text-slate-300">
          Nine default checks (<code className="font-mono">RG001–RG009</code>) plus one opt-in
          cross-table foreign key integrity check (<code className="font-mono">RG010</code>). Run{' '}
          <code className="font-mono">rowguard explain RG001</code> in the CLI anytime for offline lookup.
        </p>
      </header>

      <section id="rule-explorer" className="scroll-mt-20 space-y-4">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="relative flex-1">
            <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
            <input
              type="text"
              value={filterText}
              onChange={(e) => setFilterText(e.target.value)}
              placeholder="Filter rules by ID, name, annotation, or symptom..."
              className="w-full rounded-lg border border-slate-300 bg-white py-2 pl-9 pr-3 text-sm text-slate-900 placeholder-slate-400 focus:border-teal-600 focus:outline-none dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
            />
          </div>
          <div className="flex flex-wrap gap-1.5">
            {(['ALL', 'ERROR', 'WARNING', 'OPT_IN'] as const).map((mode) => (
              <button
                key={mode}
                type="button"
                onClick={() => setSeverityFilter(mode)}
                className={`rounded-md px-3 py-1.5 text-xs font-semibold transition ${
                  severityFilter === mode
                    ? 'bg-teal-700 text-white dark:bg-teal-500 dark:text-slate-950'
                    : 'bg-slate-100 text-slate-700 hover:bg-slate-200 dark:bg-slate-800 dark:text-slate-300'
                }`}
              >
                {mode === 'ALL' ? 'All (10)' : mode === 'OPT_IN' ? 'Opt-in' : mode}
              </button>
            ))}
          </div>
        </div>

        <div className="space-y-3">
          {filtered.map((rule) => {
            const isOpen = Boolean(expanded[rule.id])
            return (
              <article
                key={rule.id}
                id={rule.id}
                className="scroll-mt-24 overflow-hidden rounded-xl border border-slate-200 bg-white dark:border-slate-800 dark:bg-slate-900/60"
              >
                <button
                  type="button"
                  onClick={() => toggle(rule.id)}
                  className="flex w-full items-start justify-between gap-4 px-4 py-3.5 text-left transition hover:bg-slate-50 dark:hover:bg-slate-800/50"
                >
                  <div className="min-w-0 flex-1">
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="font-mono text-sm font-bold text-slate-900 dark:text-slate-100">
                        {rule.id}
                      </span>
                      <span className="font-mono text-xs font-semibold text-teal-700 dark:text-teal-300">
                        {rule.name}
                      </span>
                      <span
                        className={`rounded px-2 py-0.5 text-[11px] font-semibold ${
                          rule.severity === 'ERROR'
                            ? 'bg-rose-100 text-rose-800 dark:bg-rose-950/80 dark:text-rose-300'
                            : 'bg-amber-100 text-amber-800 dark:bg-amber-950/80 dark:text-amber-300'
                        }`}
                      >
                        {rule.severity}
                      </span>
                      {rule.optIn && (
                        <span className="rounded bg-slate-200 px-2 py-0.5 text-[11px] font-semibold text-slate-700 dark:bg-slate-800 dark:text-slate-300">
                          OPT-IN
                        </span>
                      )}
                    </div>
                    <p className="mt-1 text-sm text-slate-600 dark:text-slate-300">{rule.summary}</p>
                  </div>
                  {isOpen ? (
                    <ChevronDown className="mt-1 h-4 w-4 shrink-0 text-slate-400" />
                  ) : (
                    <ChevronRight className="mt-1 h-4 w-4 shrink-0 text-slate-400" />
                  )}
                </button>

                {isOpen && (
                  <div className="space-y-4 border-t border-slate-200 px-4 py-4 text-sm dark:border-slate-800">
                    <div>
                      <div className="text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                        Applies When
                      </div>
                      <p className="mt-1 font-mono text-xs text-slate-800 dark:text-slate-200">
                        {rule.appliesWhen}
                      </p>
                    </div>

                    <div>
                      <div className="text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                        What Breaks in Hibernate
                      </div>
                      <p className="mt-1 leading-relaxed text-slate-600 dark:text-slate-300">
                        {rule.whatBreaks}
                      </p>
                    </div>

                    <CodeBlock language="java" title={`Minimal example (${rule.failingData})`} code={rule.javaExample} />

                    <div className="grid grid-cols-1 gap-3 md:grid-cols-2">
                      <div className="rounded-lg border border-slate-200 bg-slate-50 p-3 dark:border-slate-800 dark:bg-slate-950/50">
                        <div className="text-xs font-semibold text-slate-900 dark:text-slate-100">
                          Data Fix
                        </div>
                        <p className="mt-1 text-xs leading-relaxed text-slate-600 dark:text-slate-400">
                          {rule.dataFix}
                        </p>
                      </div>
                      <div className="rounded-lg border border-slate-200 bg-slate-50 p-3 dark:border-slate-800 dark:bg-slate-950/50">
                        <div className="text-xs font-semibold text-slate-900 dark:text-slate-100">
                          Mapping Fix
                        </div>
                        <p className="mt-1 text-xs leading-relaxed text-slate-600 dark:text-slate-400">
                          {rule.mappingFix}
                        </p>
                      </div>
                    </div>

                    <div className="rounded-lg border border-slate-200 p-3 text-xs dark:border-slate-800">
                      <div className="mb-1.5 font-semibold text-slate-900 dark:text-slate-100">
                        SQL Probe Semantics by Dialect
                      </div>
                      <ul className="space-y-1 font-mono text-[11px] text-slate-600 dark:text-slate-300">
                        <li>
                          <span className="font-semibold text-slate-800 dark:text-slate-100">PostgreSQL:</span>{' '}
                          {rule.dialectBehavior.postgres}
                        </li>
                        <li>
                          <span className="font-semibold text-slate-800 dark:text-slate-100">MySQL 8.x:</span>{' '}
                          {rule.dialectBehavior.mysql}
                        </li>
                        <li>
                          <span className="font-semibold text-slate-800 dark:text-slate-100">MariaDB 11.x:</span>{' '}
                          {rule.dialectBehavior.mariadb}
                        </li>
                      </ul>
                    </div>

                    <div>
                      <div className="text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                        False-Positive Protections &amp; Skips
                      </div>
                      <ul className="mt-1 list-disc space-y-1 pl-5 text-xs text-slate-600 dark:text-slate-300">
                        {rule.falsePositives.map((fp) => (
                          <li key={fp}>{fp}</li>
                        ))}
                      </ul>
                    </div>
                  </div>
                )}
              </article>
            )
          })}
        </div>
      </section>

      <section id="rule-severity-matrix" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          Rule Selection Options
        </h2>
        <CodeBlock
          language="bash"
          title="CLI / Maven rule selection syntax"
          code={`# Default set (RG001..RG009, excludes opt-in RG010)
--rules default

# Default set + all opt-in rules (RG001..RG010)
--rules all
# Or explicitly add opt-in rules alongside a list:
--rules RG001,RG003 --include-opt-in

# Run specific rules only (for focused audits)
--rules RG007,RG008,RG009`}
        />
      </section>
    </div>
  )
}
