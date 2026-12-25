import { CheckCircle2, Database, FileCode2, FileOutput, Filter, ShieldCheck } from 'lucide-react'
import { useState } from 'react'

const STAGES = [
  {
    id: 'scan',
    step: '01',
    label: 'Bytecode & ClassGraph Scan',
    title: 'EntityScanner & BytecodeAnnotationIndex',
    icon: FileCode2,
    detail:
      'Scans --classes directories/JARs and --classpath via ClassGraph without running JDBC queries. Inspects AnnotationInfo.getParameterValues(false) so @Column(length) is treated as explicit only when actually written in source code.',
  },
  {
    id: 'metadata',
    step: '02',
    label: 'Neutral Mapping Model',
    title: 'HibernateMappingExtractor (Isolated)',
    icon: Filter,
    detail:
      'Builds Hibernate 7.4 boot-time Metadata offline with an explicit Dialect class, converting entities into neutral immutable Java records (EntityMapping, ColumnMapping). All org.hibernate.* types stop at this boundary.',
  },
  {
    id: 'guard',
    step: '03',
    label: 'Exclusions & SqlGuard',
    title: 'Glob Filtering + AST Select Enforcement',
    icon: ShieldCheck,
    detail:
      'Applies entity/table/column glob exclusions, then checks every SQL probe through SqlGuard (must start with SELECT, zero DML/DDL, zero multi-statement semicolons) and validates identifiers against information_schema.columns.',
  },
  {
    id: 'probes',
    step: '04',
    label: 'Read-Only Dialect Probes',
    title: 'PostgreSQL / MySQL / MariaDB Pushdown',
    icon: Database,
    detail:
      'Opens connection with readOnly=true, autoCommit=false, SET TRANSACTION READ ONLY, and dialect statement timeouts. Runs bounded COUNT(*) + ORDER BY ... LIMIT queries (+ optional --changed-since watermark) and always rolls back.',
  },
  {
    id: 'reports',
    step: '05',
    label: 'Reporters & Exit Gates',
    title: 'Console, JSON & Single-File HTML',
    icon: FileOutput,
    detail:
      'Builds ScanResult (Meta, ColumnSummary, Finding, Notice), masking secrets with JdbcUrlSanitizer and values with --redact-values. Emits Console, isolated Jackson JSON, and self-contained React HTML with exit code 0 or 1.',
  },
]

export function PipelineDiagram() {
  const [selected, setSelected] = useState(STAGES[0].id)
  const activeStage = STAGES.find((s) => s.id === selected) ?? STAGES[0]

  return (
    <div className="my-6 rounded-xl border border-slate-200 bg-white p-4 shadow-xs dark:border-slate-800 dark:bg-slate-900/70">
      <div className="mb-3 flex items-center justify-between">
        <span className="text-xs font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
          Interactive Architecture Flow (click a stage)
        </span>
        <span className="inline-flex items-center gap-1 text-xs font-medium text-teal-700 dark:text-teal-300">
          <CheckCircle2 className="h-3.5 w-3.5" /> Zero DB writes
        </span>
      </div>

      <div className="grid grid-cols-1 gap-2 sm:grid-cols-5">
        {STAGES.map((stage) => {
          const Icon = stage.icon
          const isActive = stage.id === selected
          return (
            <button
              key={stage.id}
              type="button"
              onClick={() => setSelected(stage.id)}
              className={`flex flex-col items-start rounded-lg border p-3 text-left transition ${
                isActive
                  ? 'border-teal-600 bg-teal-50/70 dark:border-teal-400 dark:bg-teal-950/40'
                  : 'border-slate-200 bg-slate-50/60 hover:border-slate-300 dark:border-slate-800 dark:bg-slate-950/40 dark:hover:border-slate-700'
              }`}
            >
              <div className="mb-1.5 flex w-full items-center justify-between">
                <span className="font-mono text-[11px] font-semibold text-teal-700 dark:text-teal-300">
                  {stage.step}
                </span>
                <Icon
                  className={`h-4 w-4 ${
                    isActive ? 'text-teal-700 dark:text-teal-300' : 'text-slate-400'
                  }`}
                />
              </div>
              <span className="text-xs font-semibold leading-snug text-slate-900 dark:text-slate-100">
                {stage.label}
              </span>
            </button>
          )
        })}
      </div>

      <div className="mt-3 rounded-lg border border-slate-200 bg-slate-50 px-4 py-3 text-sm dark:border-slate-800 dark:bg-slate-950/60">
        <div className="font-semibold text-slate-900 dark:text-slate-100">{activeStage.title}</div>
        <p className="mt-1 leading-relaxed text-slate-600 dark:text-slate-300">
          {activeStage.detail}
        </p>
      </div>
    </div>
  )
}
