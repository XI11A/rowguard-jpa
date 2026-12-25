import { Callout } from '../Callout'
import { CodeBlock } from '../CodeBlock'

export function JavaIntegrationsSection() {
  return (
    <div className="space-y-10">
      <header className="border-b border-slate-200 pb-6 dark:border-slate-800">
        <p className="mb-1 text-xs font-semibold uppercase tracking-widest text-teal-700 dark:text-teal-400">
          Java &amp; Build Integrations
        </p>
        <h1 className="text-3xl font-bold tracking-tight text-slate-900 dark:text-slate-50">
          Library API, JUnit 5, Maven Plugin &amp; Spring Boot
        </h1>
        <p className="mt-2 text-base text-slate-600 dark:text-slate-300">
          Embed <code className="font-mono">rowguard-jpa</code> directly inside integration tests,
          Maven <code className="font-mono">verify</code> phases, Spring Boot Actuator endpoints, or
          custom Java migration tooling.
        </p>
      </header>

      <section id="int-core" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          1. <code className="font-mono">rowguard-core</code> Builder API
        </h2>
        <p className="text-sm text-slate-600 dark:text-slate-300">
          Zero Spring dependencies. Supply explicit <code className="font-mono">entityClasses(...)</code>{' '}
          or ClassGraph <code className="font-mono">scanPaths(...)</code> plus any <code className="font-mono">DataSource</code>.
          Dialect is auto-detected from JDBC metadata if <code className="font-mono">.dialect(...)</code> is omitted.
        </p>
        <CodeBlock
          language="java"
          title="Programmatic scan + JSON/HTML reporting"
          code={`RowGuard guard = RowGuard.builder()
    .entityClasses(List.of(Employee.class, LeaveRequest.class)) // or .scanPaths(List.of(Path.of("target/classes")))
    .dataSource(readOnlyDataSource)
    .schema(null) // auto-resolves "public" on Postgres or JDBC catalog on MySQL/MariaDB
    .namingStrategy(NamingStrategyOption.spring())
    .rules(Rules.defaults())
    .includeOptInRules(true)
    .excludeEntity("*Audit*")
    .excludeTable("legacy_*")
    .excludeColumn("Employee.internalToken")
    .maxFindingsPerRule(100)
    .statementTimeoutSeconds(30)
    .assumeDefaultLength(false)
    .redactValues(true)
    .changedSince(Instant.parse("2026-12-01T00:00:00Z"))
    .watermarkColumn("updated_at")
    .watermarkColumn("audit_events", "created_at")
    .build();

ScanResult result = guard.scan();
if (result.hasFindingsAtOrAbove(Severity.ERROR)) {
  new HtmlReporter().write(result, Path.of("target/rowguard-report.html"));
  new JsonReporter().write(result, Path.of("target/rowguard-report.json"));
}`}
        />
      </section>

      <section id="int-junit" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          2. <code className="font-mono">rowguard-junit</code> Assertions
        </h2>
        <p className="text-sm text-slate-600 dark:text-slate-300">
          <code className="font-mono">RowGuardAssertions</code> inspects managed JPA types,{' '}
          <code className="font-mono">hibernate.default_schema</code>, and{' '}
          <code className="font-mono">hibernate.physical_naming_strategy</code> directly from your
          initialized <code className="font-mono">EntityManagerFactory</code>:
        </p>
        <CodeBlock
          language="java"
          title="All RowGuardAssertions.assertNoBadRows overloads"
          code={`// 1. Default: fails on WARNING or ERROR
RowGuardAssertions.assertNoBadRows(entityManagerFactory, dataSource);

// 2. Fail only on ERROR (ignore WARNINGs)
RowGuardAssertions.assertNoBadRows(entityManagerFactory, dataSource, Severity.ERROR);

// 3. Include opt-in RG010 orphan foreign key checks
RowGuardAssertions.assertNoBadRows(entityManagerFactory, dataSource, true);
RowGuardAssertions.assertNoBadRows(entityManagerFactory, dataSource, Severity.ERROR, true);

// 4. Incremental scan using watermark column
RowGuardAssertions.assertNoBadRows(
    entityManagerFactory, dataSource, Instant.parse("2026-12-01T00:00:00Z"), "updated_at");
RowGuardAssertions.assertNoBadRows(
    entityManagerFactory, dataSource, Severity.ERROR, cutoffInstant, "updated_at");

// 5. Full RowGuard.Builder customization
RowGuardAssertions.assertNoBadRows(
    entityManagerFactory,
    dataSource,
    Severity.ERROR,
    b -> b.excludeColumn("Legacy.rawNotes").redactValues(true));

// 6. Execute a pre-built RowGuard instance
RowGuardAssertions.assertNoBadRows(guard);
RowGuardAssertions.assertNoBadRows(guard, Severity.ERROR);`}
        />
      </section>

      <section id="int-maven" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          3. <code className="font-mono">rowguard-maven-plugin</code> (<code className="font-mono">rowguard:scan</code>)
        </h2>
        <p className="text-sm text-slate-600 dark:text-slate-300">
          Binds to Maven&apos;s <code className="font-mono">verify</code> phase, resolves project runtime
          classpath automatically, bundles Postgres/MySQL/MariaDB drivers, and supports{' '}
          <code className="font-mono">-Drowguard.*</code> system properties (including{' '}
          <code className="font-mono">-Drowguard.skip=true</code>).
        </p>
        <CodeBlock
          language="xml"
          title="pom.xml full configuration reference"
          code={`<plugin>
  <groupId>io.github.xi11a</groupId>
  <artifactId>rowguard-maven-plugin</artifactId>
  <version>2.0.0</version>
  <configuration>
    <skip>\${rowguard.skip}</skip> <!-- default: false -->
    <jdbcUrl>\${env.ROWGUARD_JDBC_URL}</jdbcUrl>
    <user>rowguard_ro</user>
    <passwordEnv>ROWGUARD_DB_PASSWORD</passwordEnv>
    <!-- or <passwordFile>/run/secrets/db_pw</passwordFile> -->
    <!-- omit <schema> to auto-resolve Postgres "public" or MySQL/MariaDB catalog -->
    <namingStrategy>spring</namingStrategy>
    <rules>default</rules>
    <includeOptIn>false</includeOptIn>
    <assumeDefaultLength>false</assumeDefaultLength>
    <redactValues>true</redactValues>
    <maxFindingsPerRule>100</maxFindingsPerRule>
    <statementTimeoutSeconds>30</statementTimeoutSeconds>
    <excludeEntities><excludeEntity>*Audit*</excludeEntity></excludeEntities>
    <excludeTables><excludeTable>flyway_*</excludeTable></excludeTables>
    <excludeColumns><excludeColumn>Employee.legacyNotes</excludeColumn></excludeColumns>
    <changedSince>2026-12-01T00:00:00Z</changedSince>
    <watermarkColumn>updated_at</watermarkColumn>
    <tableWatermarkColumns>
      <audit_events>created_at</audit_events>
    </tableWatermarkColumns>
    <htmlReport>\${project.build.directory}/rowguard-report.html</htmlReport>
    <jsonReport>\${project.build.directory}/rowguard-report.json</jsonReport>
    <failOn>error</failOn>
  </configuration>
  <executions>
    <execution>
      <goals><goal>scan</goal></goals>
    </execution>
  </executions>
</plugin>`}
        />
      </section>

      <section id="int-spring" className="scroll-mt-20 space-y-3">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          4. <code className="font-mono">rowguard-spring-boot-starter</code> &amp; Actuator
        </h2>
        <p className="text-sm text-slate-600 dark:text-slate-300">
          Auto-configures a read-only <code className="font-mono">/actuator/rowguard</code> endpoint
          bound to your <code className="font-mono">EntityManagerFactory</code> and{' '}
          <code className="font-mono">DataSource</code>. Observed values are redacted by default (
          <code className="font-mono">redact-values: true</code>) and results are cached for{' '}
          <code className="font-mono">5m</code> (<code className="font-mono">PT0S</code> disables caching).
        </p>
        <CodeBlock
          language="yaml"
          title="application.yml properties"
          code={`management:
  endpoints:
    web:
      exposure:
        include: health,rowguard

rowguard:
  enabled: true
  # schema: omit to auto-detect dialect default
  naming-strategy: spring
  rules: [] # empty = default rules (RG001..RG009)
  include-opt-in: false
  exclude-entities: []
  exclude-tables: []
  exclude-columns:
    - "Employee.legacyNotes"
  assume-default-length: false
  redact-values: true
  max-findings-per-rule: 100
  statement-timeout-seconds: 30
  cache-ttl: 5m
  # changed-since: "2026-12-01T00:00:00Z"
  # watermark-column: updated_at
  # table-watermark-columns:
  #   audit_events: created_at`}
        />
        <Callout kind="note" title="Actuator JSON payload (RowGuardSnapshot)">
          <code className="font-mono">GET /actuator/rowguard</code> returns{' '}
          <code className="font-mono">{'{ status, totalBadRows, meta, summaries, findings, notices }'}</code>{' '}
          where <code className="font-mono">status</code> is <code className="font-mono">PASS</code>,{' '}
          <code className="font-mono">WARNING</code>, or <code className="font-mono">ERROR</code>.
        </Callout>
      </section>
    </div>
  )
}
