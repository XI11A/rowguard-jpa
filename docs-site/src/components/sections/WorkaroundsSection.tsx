import { Search } from 'lucide-react'
import { useMemo, useState } from 'react'
import { NOTICE_CODES, WORKAROUNDS } from '../../data/docsData'
import { CodeBlock } from '../CodeBlock'

type CategoryFilter =
  | 'ALL'
  | 'Mapping'
  | 'Database Dialect'
  | 'CI & Performance'
  | 'Inheritance & Filters'

export function WorkaroundsSection() {
  const [cat, setCat] = useState<CategoryFilter>('ALL')
  const [query, setQuery] = useState('')

  const items = useMemo(() => {
    const q = query.trim().toLowerCase()
    return WORKAROUNDS.filter((item) => {
      if (cat !== 'ALL' && item.category !== cat) return false
      if (!q) return true
      return (
        item.title.toLowerCase().includes(q) ||
        item.symptom.toLowerCase().includes(q) ||
        item.whyItHappens.toLowerCase().includes(q) ||
        item.workaround.toLowerCase().includes(q)
      )
    })
  }, [cat, query])

  return (
    <div className="space-y-10">
      <header className="border-b border-slate-200 pb-6 dark:border-slate-800">
        <p className="mb-1 text-xs font-semibold uppercase tracking-widest text-teal-700 dark:text-teal-400">
          Operations &amp; Workarounds
        </p>
        <h1 className="text-3xl font-bold tracking-tight text-slate-900 dark:text-slate-50">
          Workarounds, Edge Cases &amp; Notices
        </h1>
        <p className="mt-2 text-base text-slate-600 dark:text-slate-300">
          Real-world JPA mapping quirks, MySQL/MariaDB dialect behaviors, skipped-entity workarounds,
          and safe incremental rollout patterns.
        </p>
      </header>

      <section id="wk-catalog" className="scroll-mt-20 space-y-4">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="relative flex-1">
            <Search className="pointer-events-none absolute left-3 top-2.5 h-4 w-4 text-slate-400" />
            <input
              type="text"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search workarounds (e.g. length, converter, MariaDB, soft delete, 429)..."
              className="w-full rounded-lg border border-slate-300 bg-white py-2 pl-9 pr-3 text-sm text-slate-900 placeholder-slate-400 focus:border-teal-600 focus:outline-none dark:border-slate-700 dark:bg-slate-900 dark:text-slate-100"
            />
          </div>
          <div className="flex flex-wrap gap-1.5">
            {(
              ['ALL', 'Mapping', 'Database Dialect', 'Inheritance & Filters', 'CI & Performance'] as const
            ).map((c) => (
              <button
                key={c}
                type="button"
                onClick={() => setCat(c)}
                className={`rounded-md px-2.5 py-1.5 text-xs font-semibold transition ${
                  cat === c
                    ? 'bg-teal-700 text-white dark:bg-teal-500 dark:text-slate-950'
                    : 'bg-slate-100 text-slate-700 hover:bg-slate-200 dark:bg-slate-800 dark:text-slate-300'
                }`}
              >
                {c}
              </button>
            ))}
          </div>
        </div>

        <div className="space-y-4">
          {items.map((w) => (
            <article
              key={w.id}
              id={w.id}
              className="scroll-mt-24 rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900/60"
            >
              <div className="flex flex-wrap items-center gap-2">
                <span className="rounded bg-slate-100 px-2 py-0.5 text-[11px] font-semibold text-slate-700 dark:bg-slate-800 dark:text-slate-300">
                  {w.category}
                </span>
                <h3 className="text-base font-bold text-slate-900 dark:text-slate-100">{w.title}</h3>
              </div>

              <div className="mt-3 space-y-2.5 text-sm">
                <p className="text-slate-600 dark:text-slate-300">
                  <strong className="text-slate-900 dark:text-slate-100">Symptom:</strong> {w.symptom}
                </p>
                <p className="text-slate-600 dark:text-slate-300">
                  <strong className="text-slate-900 dark:text-slate-100">Why it happens:</strong>{' '}
                  {w.whyItHappens}
                </p>
                <div className="rounded-lg border border-teal-200/80 bg-teal-50/60 p-3 dark:border-teal-900/60 dark:bg-teal-950/30">
                  <strong className="text-teal-900 dark:text-teal-200">Workaround / Fix:</strong>{' '}
                  <span className="text-slate-700 dark:text-slate-300">{w.workaround}</span>
                </div>
              </div>

              {w.codeOrCommand && <CodeBlock language="bash" code={w.codeOrCommand} />}
            </article>
          ))}
        </div>
      </section>

      <section id="wk-notices" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          Notice Codes Reference
        </h2>
        <p className="text-sm text-slate-600 dark:text-slate-300">
          When <code className="font-mono">rowguard-jpa</code> encounters unsupported constructs or
          incompatible columns, it emits structured notices rather than failing silently or guessing.
        </p>
        <div className="overflow-x-auto rounded-lg border border-slate-200 dark:border-slate-800">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-slate-200 bg-slate-50 uppercase text-slate-500 dark:border-slate-800 dark:bg-slate-900 dark:text-slate-400">
              <tr>
                <th className="px-3.5 py-2.5 font-semibold">Code</th>
                <th className="px-3.5 py-2.5 font-semibold">Level</th>
                <th className="px-3.5 py-2.5 font-semibold">Meaning</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200 bg-white text-slate-700 dark:divide-slate-800 dark:bg-slate-950/60 dark:text-slate-300">
              {NOTICE_CODES.map((n) => (
                <tr key={n.code}>
                  <td className="whitespace-nowrap px-3.5 py-2.5 font-mono font-semibold text-teal-700 dark:text-teal-300">
                    {n.code}
                  </td>
                  <td className="whitespace-nowrap px-3.5 py-2.5 font-mono">{n.level}</td>
                  <td className="px-3.5 py-2.5 leading-relaxed">{n.meaning}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </section>
    </div>
  )
}
