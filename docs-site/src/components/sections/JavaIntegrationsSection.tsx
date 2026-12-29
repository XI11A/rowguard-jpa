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
          or ClassGraph <code className="font-mono">scanPaths(...)</code> (with optional{' '}
          <code className="font-mono">extraClasspath(...)</code>) plus any <code className="font-mono">DataSource</code>.
          Dialect is auto-detected from JDBC metadata if <code className="font-mono">.dialect(...)</code> is omitted.
        </p>
        <CodeBlock
          language="java"
          title="Programmatic scan + JSON/HTML reporting"
          code={`RowGuard guard = RowGuard.builder()
    .entityClasses(List.of(Employee.class, LeaveRequest.class)) // or .scanPaths(List.of(Path.of("target/classes")))
    .extraClasspath(List.of(Path.of("libs/shared-enums.jar")))
    .dataSource(readOnlyDataSource)
    // .dialect(PostgresDialect.INSTANCE) // optional: auto-detected from DataSource when omitted
    .schema(null) // auto-resolves "public" on Postgres or JDBC catalog on MySQL/MariaDB
    .namingStrategy(NamingStrategyOption.spring())
    .hibernateProperty("hibernate.implicit_naming_strategy", "org.hibernate.boot.model.naming.ImplicitNamingStrategyComponentPathImpl")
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
          classpath automatically (defaulting <code className="font-mono">classesDirectories</code> to{' '}
          <code className="font-mono">{'${project.build.outputDirectory}'}</code>), bundles Postgres/MySQL/MariaDB
          drivers, and supports <code className="font-mono">-Drowguard.*</code> system properties (such as{' '}
          <code className="font-mono">-Drowguard.skip=true</code>,{' '}
          <code className="font-mono">-Drowguard.failOn=warning</code>,{' '}
          <code className="font-mono">-Drowguard.redactValues=true</code>).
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
    <!-- Optional: override default \${project.build.outputDirectory} -->
    <classesDirectories>
      <classesDirectory>\${project.build.outputDirectory}</classesDirectory>
    </classesDirectories>
    <jdbcUrl>\${env.ROWGUARD_JDBC_URL}</jdbcUrl>
    <user>rowguard_ro</user>
    <passwordEnv>ROWGUARD_DB_PASSWORD</passwordEnv>
    <!-- or <passwordFile>/run/secrets/db_pw</passwordFile> -->
    <!-- omit <schema> to auto-resolve Postgres "public" or MySQL/MariaDB catalog -->
    <namingStrategy>spring</namingStrategy>
    <hibernateProperties>
      <hibernate.implicit_naming_strategy>org.hibernate.boot.model.naming.ImplicitNamingStrategyComponentPathImpl</hibernate.implicit_naming_strategy>
    </hibernateProperties>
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

      <section id="int-spring" className="scroll-mt-20 space-y-4">
        <h2 className="text-2xl font-bold text-slate-900 dark:text-slate-100">
          4. <code className="font-mono">rowguard-spring-boot-starter</code> &amp; Actuator
        </h2>
        <p className="text-sm text-slate-600 dark:text-slate-300">
          Auto-configures a read-only <code className="font-mono">GET /actuator/rowguard</code> endpoint
          bound to your Spring <code className="font-mono">EntityManagerFactory</code> and{' '}
          <code className="font-mono">DataSource</code>. Observed values are redacted by default (
          <code className="font-mono">redact-values: true</code>) and results are cached in memory for{' '}
          <code className="font-mono">5m</code> (<code className="font-mono">PT0S</code> disables caching).{' '}
          <code className="font-mono">rowguard.rules</code> accepts <code className="font-mono">[]</code>{' '}
          (default <code className="font-mono">RG001–RG009</code>), <code className="font-mono">[default]</code>,{' '}
          <code className="font-mono">[all]</code>, or explicit rule IDs.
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
  rules: [] # empty or [default] = RG001..RG009; [all] = RG001..RG010; or [RG001, RG003]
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
  #   audit_events: created_at
  # hibernate-properties:
  #   hibernate.implicit_naming_strategy: org.hibernate.boot.model.naming.ImplicitNamingStrategyComponentPathImpl`}
        />

        <div className="space-y-2">
          <h3 className="text-lg font-semibold text-slate-900 dark:text-slate-100">
            <code className="font-mono">GET /actuator/rowguard</code> Response (<code className="font-mono">RowGuardSnapshot</code>)
          </h3>
          <p className="text-sm text-slate-600 dark:text-slate-300">
            Implemented via Actuator <code className="font-mono">@Endpoint(id = &quot;rowguard&quot;)</code>{' '}
            <code className="font-mono">@ReadOperation</code>. It always returns{' '}
            <strong>HTTP 200 OK</strong> JSON (even when findings exist)—alerting/monitoring should
            inspect the top-level <code className="font-mono">status</code> field (<code className="font-mono">PASS</code>,{' '}
            <code className="font-mono">WARNING</code>, or <code className="font-mono">ERROR</code>) and{' '}
            <code className="font-mono">totalBadRows</code>.
          </p>
        </div>

        <div className="overflow-x-auto rounded-lg border border-slate-200 dark:border-slate-800">
          <table className="w-full text-left text-xs">
            <thead className="border-b border-slate-200 bg-slate-50 uppercase text-slate-500 dark:border-slate-800 dark:bg-slate-900 dark:text-slate-400">
              <tr>
                <th className="px-3.5 py-2.5 font-semibold">Field</th>
                <th className="px-3.5 py-2.5 font-semibold">Type</th>
                <th className="px-3.5 py-2.5 font-semibold">Contents</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-200 bg-white text-slate-700 dark:divide-slate-800 dark:bg-slate-950/60 dark:text-slate-300">
              <tr>
                <td className="px-3.5 py-2 font-mono font-semibold text-teal-700 dark:text-teal-300">status</td>
                <td className="px-3.5 py-2 font-mono">String</td>
                <td className="px-3.5 py-2"><code className="font-mono">&quot;PASS&quot;</code>, <code className="font-mono">&quot;WARNING&quot;</code>, or <code className="font-mono">&quot;ERROR&quot;</code> based on highest finding severity.</td>
              </tr>
              <tr>
                <td className="px-3.5 py-2 font-mono font-semibold text-teal-700 dark:text-teal-300">totalBadRows</td>
                <td className="px-3.5 py-2 font-mono">long</td>
                <td className="px-3.5 py-2">Exact sum of <code className="font-mono">COUNT(*)</code> bad rows across all <code className="font-mono">summaries</code>.</td>
              </tr>
              <tr>
                <td className="px-3.5 py-2 font-mono font-semibold text-teal-700 dark:text-teal-300">meta</td>
                <td className="px-3.5 py-2 font-mono">Meta</td>
                <td className="px-3.5 py-2"><code className="font-mono">toolVersion</code>, <code className="font-mono">startedAt</code>, <code className="font-mono">finishedAt</code>, <code className="font-mono">durationMs</code>, <code className="font-mono">databaseProduct</code>, <code className="font-mono">databaseVersion</code>, <code className="font-mono">schema</code>, <code className="font-mono">entitiesScanned</code>, <code className="font-mono">columnsScanned</code>, <code className="font-mono">rulesEnabled</code>, <code className="font-mono">valuesRedacted</code> (never credentials).</td>
              </tr>
              <tr>
                <td className="px-3.5 py-2 font-mono font-semibold text-teal-700 dark:text-teal-300">summaries[]</td>
                <td className="px-3.5 py-2 font-mono">ColumnSummary[]</td>
                <td className="px-3.5 py-2">Each entry: <code className="font-mono">entity</code>, <code className="font-mono">table</code>, <code className="font-mono">column</code>, <code className="font-mono">ruleId</code>, <code className="font-mono">totalBadRows</code>, <code className="font-mono">sampledRows</code>.</td>
              </tr>
              <tr>
                <td className="px-3.5 py-2 font-mono font-semibold text-teal-700 dark:text-teal-300">findings[]</td>
                <td className="px-3.5 py-2 font-mono">Finding[]</td>
                <td className="px-3.5 py-2">Sampled rows: <code className="font-mono">ruleId</code>, <code className="font-mono">severity</code>, <code className="font-mono">entity</code>, <code className="font-mono">schema</code>, <code className="font-mono">table</code>, <code className="font-mono">column</code>, <code className="font-mono">attribute</code>, <code className="font-mono">rowId</code>, <code className="font-mono">observedValue</code>, <code className="font-mono">message</code>, <code className="font-mono">suggestedSql</code>, <code className="font-mono">hint</code>.</td>
              </tr>
              <tr>
                <td className="px-3.5 py-2 font-mono font-semibold text-teal-700 dark:text-teal-300">notices[]</td>
                <td className="px-3.5 py-2 font-mono">Notice[]</td>
                <td className="px-3.5 py-2">Skip/info notices: <code className="font-mono">level</code> (<code className="font-mono">INFO|SKIPPED|WARN</code>), <code className="font-mono">entity</code>, <code className="font-mono">code</code>, <code className="font-mono">message</code>.</td>
              </tr>
            </tbody>
          </table>
        </div>

        <CodeBlock
          language="json"
          title="Example GET /actuator/rowguard response (HTTP 200 OK)"
          code={`{
  "status": "ERROR",
  "totalBadRows": 3,
  "meta": {
    "toolVersion": "2.0.0",
    "startedAt": "2026-12-29T09:40:00.000Z",
    "finishedAt": "2026-12-29T09:40:00.120Z",
    "durationMs": 120,
    "databaseProduct": "PostgreSQL",
    "databaseVersion": "16.4",
    "schema": "public",
    "entitiesScanned": 1,
    "columnsScanned": 3,
    "rulesEnabled": ["RG001", "RG002", "RG003", "RG004", "RG005", "RG006", "RG007", "RG008", "RG009"],
    "valuesRedacted": true
  },
  "summaries": [
    { "entity": "Member", "table": "sb_members", "column": "status", "ruleId": "RG001", "totalBadRows": 1, "sampledRows": 1 },
    { "entity": "Member", "table": "sb_members", "column": "points", "ruleId": "RG003", "totalBadRows": 1, "sampledRows": 1 },
    { "entity": "Member", "table": "sb_members", "column": "code", "ruleId": "RG005", "totalBadRows": 1, "sampledRows": 1 }
  ],
  "findings": [
    {
      "ruleId": "RG001",
      "severity": "ERROR",
      "entity": "Member",
      "schema": "public",
      "table": "sb_members",
      "column": "status",
      "attribute": "status",
      "rowId": { "id": 2 },
      "observedValue": "«redacted»",
      "message": "Value «redacted» in sb_members.status is not a valid MemberStatus enum constant",
      "suggestedSql": "-- Inspect or repair row before mapping",
      "hint": "Update unknown enum string or restore constant on MemberStatus"
    }
  ],
  "notices": []
}`}
        />

        <Callout kind="note" title="PII protection &amp; cache behavior">
          By default <code className="font-mono">redact-values: true</code> masks sampled column values as{' '}
          <code className="font-mono">&laquo;redacted&raquo;</code> (or <code className="font-mono">null</code> for{' '}
          <code className="font-mono">NULL</code> checks) while keeping row IDs and exact counts. Set{' '}
          <code className="font-mono">rowguard.cache-ttl: PT0S</code> to run a fresh scan on every request.
        </Callout>
      </section>
    </div>
  )
}
