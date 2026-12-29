import { ArrowRight, Database, Lock, Terminal, Zap } from 'lucide-react'
import { BASE_PATH, type SectionId } from '../../data/navigation'
import { Callout } from '../Callout'
import { PipelineDiagram } from '../PipelineDiagram'

interface SectionProps {
  onNavigate: (section: SectionId, anchor?: string) => void
}

export function OverviewSection({ onNavigate }: SectionProps) {
  return (
    <div className="space-y-10">
      <section className="border-b border-slate-200 pb-8 dark:border-slate-800">
        <div className="mb-4 flex items-center gap-3">
          <img
            src={`${BASE_PATH}/logo-mark.svg`}
            alt="RowGuard JPA logo"
            width={40}
            height={40}
            className="h-10 w-10 shrink-0 drop-shadow-xs"
          />
          <div>
            <div className="flex items-center gap-2">
              <span className="text-lg font-bold tracking-tight text-slate-900 dark:text-slate-50">
                Row<span className="text-teal-600 dark:text-teal-400">Guard</span>
              </span>
              <span className="rounded border border-teal-700/25 bg-teal-50 px-1.5 py-0.5 font-mono text-[10px] font-bold text-teal-800 dark:border-teal-400/30 dark:bg-teal-950/60 dark:text-teal-300">
                JPA
              </span>
            </div>
            <p className="text-xs font-semibold uppercase tracking-widest text-teal-700 dark:text-teal-400">
              v2.0.0 Documentation
            </p>
          </div>
        </div>
        <h1 className="text-3xl font-bold tracking-tight text-slate-900 sm:text-4xl dark:text-slate-50">
          Catch broken database rows before Hibernate fails in production
        </h1>
        <p className="mt-4 max-w-3xl text-base leading-relaxed text-slate-600 dark:text-slate-300">
          A strictly read-only Java library, CLI, JUnit assertion toolkit, Maven plugin, and Spring Boot
          Actuator integration that validates real rows in <strong>PostgreSQL 16+</strong>,{' '}
          <strong>MySQL 8.x+</strong>, and <strong>MariaDB 11.x+</strong> directly against your
          compiled JPA/Hibernate entity mappings.
        </p>

        <div className="mt-4 flex flex-wrap items-center gap-2.5">
          <a
            href="https://central.sonatype.com/artifact/io.github.xi11a/rowguard-core"
            target="_blank"
            rel="noreferrer"
            className="inline-flex items-center transition hover:opacity-90"
          >
            <img
              src="https://img.shields.io/maven-central/v/io.github.xi11a/rowguard-core"
              alt="Maven Central version"
              height={20}
            />
          </a>
          <a
            href="https://github.com/xi11a/rowguard-jpa/releases"
            target="_blank"
            rel="noreferrer"
            className="inline-flex items-center transition hover:opacity-90"
          >
            <img
              src="https://img.shields.io/github/downloads/xi11a/rowguard-jpa/total?label=GitHub%20downloads"
              alt="GitHub Release downloads"
              height={20}
            />
          </a>
        </div>

        <div className="mt-6 flex flex-wrap gap-3">
          <button
            type="button"
            onClick={() => onNavigate('quickstart')}
            className="inline-flex items-center gap-2 rounded-lg bg-teal-700 px-4 py-2.5 text-sm font-medium text-white shadow-xs transition hover:bg-teal-800 dark:bg-teal-500 dark:text-slate-950 dark:hover:bg-teal-400"
          >
            <span>Quick Start Demo</span>
            <ArrowRight className="h-4 w-4" />
          </button>
          <button
            type="button"
            onClick={() => onNavigate('installation')}
            className="inline-flex items-center gap-2 rounded-lg border border-slate-300 bg-white px-4 py-2.5 text-sm font-medium text-slate-800 transition hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200 dark:hover:bg-slate-800"
          >
            <span>Install Options</span>
          </button>
          <button
            type="button"
            onClick={() => onNavigate('workarounds')}
            className="inline-flex items-center gap-2 rounded-lg border border-slate-300 bg-white px-4 py-2.5 text-sm font-medium text-slate-800 transition hover:bg-slate-50 dark:border-slate-700 dark:bg-slate-900 dark:text-slate-200 dark:hover:bg-slate-800"
          >
            <span>Workarounds &amp; Edge Cases</span>
          </button>
        </div>

        <div className="mt-8 grid grid-cols-1 gap-4 sm:grid-cols-3">
          <div className="rounded-lg border border-slate-200 bg-white p-4 dark:border-slate-800 dark:bg-slate-900/60">
            <Lock className="mb-2 h-5 w-5 text-teal-700 dark:text-teal-400" />
            <h2 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
              Read-Only by Construction
            </h2>
            <p className="mt-1 text-xs leading-relaxed text-slate-600 dark:text-slate-400">
              Every query passes through <code className="font-mono">SqlGuard</code> (SELECT-only),
              binds values as parameters, runs in read-only transactions, and always rolls back.
            </p>
          </div>
          <div className="rounded-lg border border-slate-200 bg-white p-4 dark:border-slate-800 dark:bg-slate-900/60">
            <Database className="mb-2 h-5 w-5 text-teal-700 dark:text-teal-400" />
            <h2 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
              Pushdown SQL Probes
            </h2>
            <p className="mt-1 text-xs leading-relaxed text-slate-600 dark:text-slate-400">
              Computes <code className="font-mono">COUNT(*)</code> and bounded sample IDs inside the
              database—never hydrating entire tables into JVM memory.
            </p>
          </div>
          <div className="rounded-lg border border-slate-200 bg-white p-4 dark:border-slate-800 dark:bg-slate-900/60">
            <Zap className="mb-2 h-5 w-5 text-teal-700 dark:text-teal-400" />
            <h2 className="text-sm font-semibold text-slate-900 dark:text-slate-100">
              Zero Runtime Telemetry
            </h2>
            <p className="mt-1 text-xs leading-relaxed text-slate-600 dark:text-slate-400">
              Self-contained React HTML reports run completely offline with zero CDN fetches, zero
              external beacons, and optional <code className="font-mono">--redact-values</code>.
            </p>
          </div>
        </div>
      </section>

      <section id="why-rowguard" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">Why rowguard-jpa</h2>
        <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          Schema-drift linters compare table DDL definitions against entity annotations, but production
          databases routinely accumulate rows that pass DDL yet break JPA hydration:
        </p>
        <ul className="list-disc space-y-1.5 pl-5 text-sm text-slate-600 dark:text-slate-300">
          <li>
            Legacy scripts or manual hotfixes inserting removed enum constants or lowercased strings into{' '}
            <code className="font-mono">@Enumerated(EnumType.STRING)</code> columns (<code className="font-mono">RG001</code>).
          </li>
          <li>
            Integer ordinals out of bounds after enum edits (<code className="font-mono">RG002</code>).
          </li>
          <li>
            Nullable columns added years ago holding <code className="font-mono">NULL</code> behind Java
            primitives (<code className="font-mono">RG003</code>) or <code className="font-mono">@Column(nullable = false)</code> (<code className="font-mono">RG004</code>).
          </li>
          <li>
            Unconstrained <code className="font-mono">TEXT</code> columns overflowing explicit{' '}
            <code className="font-mono">@Column(length = N)</code> limits (<code className="font-mono">RG005</code>),
            numeric overflow (<code className="font-mono">RG006</code>), malformed UUID strings (<code className="font-mono">RG007</code>),
            unparseable dates such as <code className="font-mono">&apos;2026-02-30&apos;</code> (<code className="font-mono">RG008</code>),
            broken JSON shape (<code className="font-mono">RG009</code>), or dangling foreign keys (<code className="font-mono">RG010</code>).
          </li>
        </ul>

        <Callout kind="tip" title="ORM row loading fails on the first bad row; pushdown SQL finds all of them">
          Scanning tables via Hibernate would abort on the first <code className="font-mono">IllegalArgumentException</code>{' '}
          or exhaust heap memory. <code className="font-mono">rowguard-jpa</code> evaluates each mapped
          column with guarded <code className="font-mono">SELECT</code> probes so one run surfaces every
          broken column and counts every affected row.
        </Callout>
      </section>

      <section id="live-demo-preview" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          Interactive Single-File Report Preview
        </h2>
        <p className="text-sm text-slate-600 dark:text-slate-300">
          Every scan can output a zero-dependency <code className="font-mono">.html</code> report with
          severity/rule/table filtering, expandable sample row IDs, copyable SQL remediation snippets,
          notices inspection, and dark mode.
        </p>
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-slate-100 shadow-sm dark:border-slate-800 dark:bg-slate-900">
          <img
            src={`${BASE_PATH}/demo.gif`}
            alt="Interactive walkthrough of rowguard-jpa single-file HTML report"
            className="w-full"
            loading="lazy"
          />
        </div>
      </section>

      <section id="pipeline-flow" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">Scan Pipeline</h2>
        <p className="text-sm text-slate-600 dark:text-slate-300">
          Hibernate ORM types are strictly isolated inside <code className="font-mono">MappingExtractor</code>.
          Rules, dialect SQL builders, and reporters operate exclusively on immutable neutral Java records.
        </p>
        <PipelineDiagram />
      </section>

      <section id="module-matrix" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">Project Modules</h2>
        <div className="overflow-x-auto rounded-lg border border-slate-200 dark:border-slate-800">
          <table className="w-full text-left text-sm">
            <thead className="border-b border-slate-200 bg-slate-50 text-xs uppercase text-slate-500 dark:border-slate-800 dark:bg-slate-900 dark:text-slate-400">
              <tr>
                <th className="px-4 py-3 font-semibold">Module</th>
                <th className="px-4 py-3 font-semibold">Role</th>
                <th className="px-4 py-3 font-semibold">Spring Dep</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200 bg-white text-slate-700 dark:divide-slate-800 dark:bg-slate-950/60 dark:text-slate-300">
              <tr>
                <td className="px-4 py-2.5 font-mono text-xs font-medium text-teal-700 dark:text-teal-300">rowguard-core</td>
                <td className="px-4 py-2.5">Neutral mapping extractor, dialects, rules RG001–RG010, SqlGuard, JSON/HTML reporters</td>
                <td className="px-4 py-2.5">None</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-mono text-xs font-medium text-teal-700 dark:text-teal-300">rowguard-cli</td>
                <td className="px-4 py-2.5">Picocli CLI (<code className="font-mono">scan</code>, <code className="font-mono">rules</code>, <code className="font-mono">explain</code>), <code className="font-mono">--config</code>, shaded uber-JAR</td>
                <td className="px-4 py-2.5">None</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-mono text-xs font-medium text-teal-700 dark:text-teal-300">rowguard-junit</td>
                <td className="px-4 py-2.5">JUnit 5 <code className="font-mono">RowGuardAssertions</code> with <code className="font-mono">EntityManagerFactory</code> integration</td>
                <td className="px-4 py-2.5">None</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-mono text-xs font-medium text-teal-700 dark:text-teal-300">rowguard-maven-plugin</td>
                <td className="px-4 py-2.5"><code className="font-mono">rowguard:scan</code> Maven <code className="font-mono">verify</code> Mojo with Postgres, MySQL &amp; MariaDB drivers</td>
                <td className="px-4 py-2.5">None</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-mono text-xs font-medium text-teal-700 dark:text-teal-300">rowguard-spring-boot-starter</td>
                <td className="px-4 py-2.5">Spring Boot 4.2 auto-configuration &amp; read-only <code className="font-mono">/actuator/rowguard</code></td>
                <td className="px-4 py-2.5">Boot 4.2.1</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-mono text-xs font-medium text-teal-700 dark:text-teal-300">rowguard-report-ui</td>
                <td className="px-4 py-2.5">Single-file React HTML report template bundled into <code className="font-mono">rowguard-core</code></td>
                <td className="px-4 py-2.5">Frontend only</td>
              </tr>
              <tr>
                <td className="px-4 py-2.5 font-mono text-xs font-medium text-teal-700 dark:text-teal-300">rowguard-demo</td>
                <td className="px-4 py-2.5">Seeded HR demo (Postgres 16, MySQL 8.4, MariaDB 11.4) yielding 18 known bad rows</td>
                <td className="px-4 py-2.5">Isolated demo</td>
              </tr>
            </tbody>
          </table>
        </div>

        <div className="pt-2">
          <button
            type="button"
            onClick={() => onNavigate('cli')}
            className="inline-flex items-center gap-1.5 text-sm font-medium text-teal-700 hover:underline dark:text-teal-300"
          >
            <Terminal className="h-4 w-4" />
            <span>Explore all CLI options and exit codes</span>
          </button>
        </div>
      </section>
    </div>
  )
}
