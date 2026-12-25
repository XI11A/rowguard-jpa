import { Callout } from '../Callout'
import { CodeBlock } from '../CodeBlock'

export function QuickStartSection() {
  return (
    <div className="space-y-10">
      <header className="border-b border-slate-200 pb-6 dark:border-slate-800">
        <p className="mb-1 text-xs font-semibold uppercase tracking-widest text-teal-700 dark:text-teal-400">
          Getting Started
        </p>
        <h1 className="text-3xl font-bold tracking-tight text-slate-900 dark:text-slate-50">
          Quick Start &amp; Seeded HR Demo
        </h1>
        <p className="mt-2 text-base text-slate-600 dark:text-slate-300">
          Test <code className="font-mono">rowguard-jpa</code> end-to-end in under two minutes against
          a deterministic seeded HR database running in Docker Compose (PostgreSQL, MySQL, or MariaDB).
        </p>
      </header>

      <section id="demo-automated" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          Automated Runner (<code className="font-mono">run-demo.sh</code> / <code className="font-mono">run-demo.ps1</code>)
        </h2>
        <p className="text-sm leading-relaxed text-slate-600 dark:text-slate-300">
          The helper script starts the chosen Docker Compose database, waits until healthy, packages the
          project, runs a read-only scan as <code className="font-mono">rowguard_ro</code>, and generates{' '}
          <code className="font-mono">target/demo-report.html</code> and{' '}
          <code className="font-mono">target/demo-report.json</code>.
        </p>
        <CodeBlock
          language="bash"
          title="Linux / macOS (POSIX shell)"
          code={`git clone https://github.com/xi11a/rowguard-jpa.git && cd rowguard-jpa

# Default: PostgreSQL 16
./run-demo.sh

# Or run against MySQL 8.4 / MariaDB 11.4
./run-demo.sh --db mysql
./run-demo.sh --db mariadb

# Headless / CI mode (skips xdg-open / open)
CI=true ./run-demo.sh`}
        />
        <CodeBlock
          language="powershell"
          title="Windows PowerShell"
          code={`.\\run-demo.ps1
# Tear down demo containers when finished:
docker compose -f rowguard-demo\\docker-compose.yml down -v`}
        />
      </section>

      <section id="demo-manual" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          4-Command Manual Run
        </h2>
        <CodeBlock
          language="bash"
          title="PostgreSQL Compose profile (or add --profile mysql / --profile mariadb)"
          code={`git clone https://github.com/xi11a/rowguard-jpa.git && cd rowguard-jpa
docker compose -f rowguard-demo/docker-compose.yml up -d
./mvnw -B -DskipTests package
ROWGUARD_DEMO_PASSWORD=rowguard_ro ./bin/rowguard scan \\
  --classes rowguard-demo/target/classes \\
  --jdbc-url jdbc:postgresql://localhost:5432/rowguard_demo \\
  --user rowguard_ro --password-env ROWGUARD_DEMO_PASSWORD \\
  --report target/demo-report.html --json target/demo-report.json`}
        />
      </section>

      <section id="demo-expected" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          Expected 18 Findings Output
        </h2>
        <p className="text-sm text-slate-600 dark:text-slate-300">
          All three demo engines (<code className="font-mono">postgres</code>, <code className="font-mono">mysql</code>,{' '}
          <code className="font-mono">mariadb</code>) are seeded identically to report{' '}
          <strong>18 bad rows across 6 column checks</strong> and exit with code <code className="font-mono">1</code>:
        </p>
        <CodeBlock
          language="text"
          title="Expected console table"
          code={`rowguard-jpa scan | schema=public | entities=3 | columns=15 | duration=462ms

RULE   ENTITY.COLUMN                  BAD ROWS  EXAMPLE ROW ID
--------------------------------------------------------------
RG005  demo.hr.Employee.bio                  2  id=25
RG003  demo.hr.Employee.grade                2  id=15
RG001  demo.hr.Employee.status               4  id=10
RG003  demo.hr.LeaveRequest.approved         4  id=8
RG004  demo.hr.LeaveRequest.reason           3  id=11
RG002  demo.hr.LeaveRequest.type             3  id=5

FAIL: 18 bad row(s) across 6 column check(s)`}
        />

        <Callout kind="tip" title="Try --assume-default-length and --rules all on the demo">
          The demo also seeds a 300-character <code className="font-mono">Employee.notes</code> value (where{' '}
          <code className="font-mono">@Column</code> omits an explicit length). By default it is{' '}
          <strong>not</strong> flagged, keeping the total at 18. Pass{' '}
          <code className="font-mono">--assume-default-length</code> to see 1 extra <code className="font-mono">RG005</code>{' '}
          finding (19 total). Pass <code className="font-mono">--include-opt-in</code> or{' '}
          <code className="font-mono">--rules all</code> to also evaluate <code className="font-mono">RG010</code>{' '}
          orphan foreign keys.
        </Callout>
      </section>
    </div>
  )
}
