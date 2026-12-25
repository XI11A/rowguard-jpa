import { useMemo, useState } from 'react'
import { CodeBlock } from './CodeBlock'

type DbEngine = 'postgresql' | 'mysql' | 'mariadb'
type OutputTarget = 'cli' | 'properties' | 'maven' | 'spring'
type RulePreset = 'default' | 'all' | 'custom'

const ALL_RULE_IDS = [
  'RG001',
  'RG002',
  'RG003',
  'RG004',
  'RG005',
  'RG006',
  'RG007',
  'RG008',
  'RG009',
  'RG010',
]

export function ConfigBuilder() {
  const [db, setDb] = useState<DbEngine>('postgresql')
  const [target, setTarget] = useState<OutputTarget>('cli')
  const [classesPath, setClassesPath] = useState('target/classes')
  const [user, setUser] = useState('rowguard_ro')
  const [passwordEnv, setPasswordEnv] = useState('ROWGUARD_DB_PASSWORD')
  const [schema, setSchema] = useState('')
  const [naming, setNaming] = useState<'spring' | 'jpa'>('spring')
  const [rulePreset, setRulePreset] = useState<RulePreset>('default')
  const [customRules, setCustomRules] = useState<string[]>(['RG001', 'RG003', 'RG010'])
  const [includeOptIn, setIncludeOptIn] = useState(false)
  const [assumeDefaultLength, setAssumeDefaultLength] = useState(false)
  const [redactValues, setRedactValues] = useState(true)
  const [failOn, setFailOn] = useState<'error' | 'warning' | 'none'>('error')
  const [incremental, setIncremental] = useState(false)
  const [changedSince, setChangedSince] = useState('2026-12-01T00:00:00Z')
  const [watermarkCol, setWatermarkCol] = useState('updated_at')
  const [excludeCol, setExcludeCol] = useState('')

  const jdbcUrl =
    db === 'postgresql'
      ? 'jdbc:postgresql://localhost:5432/app_db'
      : db === 'mysql'
        ? 'jdbc:mysql://localhost:3306/app_db'
        : 'jdbc:mariadb://localhost:3307/app_db'

  const rulesExpr =
    rulePreset === 'default'
      ? 'default'
      : rulePreset === 'all'
        ? 'all'
        : customRules.length > 0
          ? customRules.join(',')
          : 'default'

  const toggleRule = (id: string) => {
    setCustomRules((prev) =>
      prev.includes(id) ? prev.filter((item) => item !== id) : [...prev, id],
    )
  }

  const generated = useMemo(() => {
    if (target === 'cli') {
      const parts = [
        'java -jar rowguard-cli-2.0.0-all.jar scan',
        `  --classes ${classesPath || 'target/classes'}`,
        `  --jdbc-url "${jdbcUrl}"`,
        `  --user ${user || 'rowguard_ro'}`,
        `  --password-env ${passwordEnv || 'ROWGUARD_DB_PASSWORD'}`,
      ]
      if (schema.trim()) parts.push(`  --schema ${schema.trim()}`)
      if (naming !== 'spring') parts.push(`  --naming-strategy ${naming}`)
      if (rulesExpr !== 'default') parts.push(`  --rules ${rulesExpr}`)
      if (includeOptIn && rulePreset !== 'all') parts.push('  --include-opt-in')
      if (assumeDefaultLength) parts.push('  --assume-default-length')
      if (redactValues) parts.push('  --redact-values')
      if (excludeCol.trim()) parts.push(`  --exclude-column "${excludeCol.trim()}"`)
      if (incremental) {
        parts.push(`  --changed-since ${changedSince || '2026-12-01T00:00:00Z'}`)
        parts.push(`  --watermark-column ${watermarkCol || 'updated_at'}`)
      }
      parts.push(`  --fail-on ${failOn}`)
      parts.push('  --report target/rowguard-report.html')
      parts.push('  --json target/rowguard-report.json')
      return { lang: 'bash', title: 'CLI invocation', code: parts.join(' \\\n') }
    }

    if (target === 'properties') {
      const lines = [
        `classes=${classesPath || 'target/classes'}`,
        `jdbcUrl=${jdbcUrl}`,
        `user=${user || 'rowguard_ro'}`,
        `passwordEnv=${passwordEnv || 'ROWGUARD_DB_PASSWORD'}`,
        `namingStrategy=${naming}`,
        `rules=${rulesExpr}`,
      ]
      if (schema.trim()) lines.push(`schema=${schema.trim()}`)
      if (includeOptIn && rulePreset !== 'all') lines.push('includeOptIn=true')
      if (assumeDefaultLength) lines.push('assumeDefaultLength=true')
      if (redactValues) lines.push('redactValues=true')
      if (excludeCol.trim()) lines.push(`excludeColumns=${excludeCol.trim()}`)
      if (incremental) {
        lines.push(`changedSince=${changedSince || '2026-12-01T00:00:00Z'}`)
        lines.push(`watermarkColumns=${watermarkCol || 'updated_at'}`)
      }
      lines.push(`failOn=${failOn}`)
      lines.push('report=target/rowguard-report.html')
      lines.push('json=target/rowguard-report.json')
      return { lang: 'properties', title: 'rowguard.properties (--config rowguard.properties)', code: lines.join('\n') }
    }

    if (target === 'maven') {
      const xmlLines = [
        '<plugin>',
        '  <groupId>io.github.xi11a</groupId>',
        '  <artifactId>rowguard-maven-plugin</artifactId>',
        '  <version>2.0.0</version>',
        '  <configuration>',
        `    <jdbcUrl>${jdbcUrl}</jdbcUrl>`,
        `    <user>${user || 'rowguard_ro'}</user>`,
        `    <passwordEnv>${passwordEnv || 'ROWGUARD_DB_PASSWORD'}</passwordEnv>`,
      ]
      if (schema.trim()) xmlLines.push(`    <schema>${schema.trim()}</schema>`)
      if (naming !== 'spring') xmlLines.push(`    <namingStrategy>${naming}</namingStrategy>`)
      if (rulesExpr !== 'default') xmlLines.push(`    <rules>${rulesExpr}</rules>`)
      if (includeOptIn && rulePreset !== 'all') xmlLines.push('    <includeOptIn>true</includeOptIn>')
      if (assumeDefaultLength) xmlLines.push('    <assumeDefaultLength>true</assumeDefaultLength>')
      if (redactValues) xmlLines.push('    <redactValues>true</redactValues>')
      if (excludeCol.trim()) {
        xmlLines.push(`    <excludeColumns><excludeColumn>${excludeCol.trim()}</excludeColumn></excludeColumns>`)
      }
      if (incremental) {
        xmlLines.push(`    <changedSince>${changedSince || '2026-12-01T00:00:00Z'}</changedSince>`)
        xmlLines.push(`    <watermarkColumn>${watermarkCol || 'updated_at'}</watermarkColumn>`)
      }
      xmlLines.push(`    <failOn>${failOn}</failOn>`)
      xmlLines.push('    <htmlReport>${project.build.directory}/rowguard-report.html</htmlReport>')
      xmlLines.push('  </configuration>')
      xmlLines.push('  <executions><execution><goals><goal>scan</goal></goals></execution></executions>')
      xmlLines.push('</plugin>')
      return { lang: 'xml', title: 'pom.xml (rowguard-maven-plugin)', code: xmlLines.join('\n') }
    }

    const yamlLines = [
      'rowguard:',
      '  enabled: true',
      `  naming-strategy: ${naming}`,
      `  redact-values: ${redactValues}`,
      `  assume-default-length: ${assumeDefaultLength}`,
    ]
    if (schema.trim()) yamlLines.push(`  schema: ${schema.trim()}`)
    if (rulePreset === 'custom' && customRules.length > 0) {
      yamlLines.push('  rules:')
      customRules.forEach((r) => yamlLines.push(`    - ${r}`))
    }
    if (includeOptIn || rulePreset === 'all') yamlLines.push('  include-opt-in: true')
    if (excludeCol.trim()) {
      yamlLines.push('  exclude-columns:')
      yamlLines.push(`    - "${excludeCol.trim()}"`)
    }
    if (incremental) {
      yamlLines.push(`  changed-since: "${changedSince || '2026-12-01T00:00:00Z'}"`)
      yamlLines.push(`  watermark-column: ${watermarkCol || 'updated_at'}`)
    }
    yamlLines.push('  cache-ttl: 5m')
    return { lang: 'yaml', title: 'application.yml (rowguard-spring-boot-starter)', code: yamlLines.join('\n') }
  }, [
    target,
    classesPath,
    jdbcUrl,
    user,
    passwordEnv,
    schema,
    naming,
    rulesExpr,
    rulePreset,
    includeOptIn,
    assumeDefaultLength,
    redactValues,
    excludeCol,
    incremental,
    changedSince,
    watermarkCol,
    failOn,
    customRules,
  ])

  return (
    <div className="my-5 rounded-xl border border-slate-200 bg-white p-5 shadow-xs dark:border-slate-800 dark:bg-slate-900/70">
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3 border-b border-slate-200 pb-3 dark:border-slate-800">
        <div>
          <h3 className="text-base font-semibold text-slate-900 dark:text-slate-100">
            Configuration Generator
          </h3>
          <p className="text-xs text-slate-500 dark:text-slate-400">
            Pick your database engine, integration mode, and safety options.
          </p>
        </div>

        <div className="flex flex-wrap gap-1.5">
          {(['cli', 'properties', 'maven', 'spring'] as OutputTarget[]).map((mode) => (
            <button
              key={mode}
              type="button"
              onClick={() => setTarget(mode)}
              className={`rounded-md px-3 py-1.5 text-xs font-medium transition ${
                target === mode
                  ? 'bg-teal-700 text-white dark:bg-teal-500 dark:text-slate-950'
                  : 'bg-slate-100 text-slate-700 hover:bg-slate-200 dark:bg-slate-800 dark:text-slate-300 dark:hover:bg-slate-700'
              }`}
            >
              {mode === 'cli'
                ? 'CLI'
                : mode === 'properties'
                  ? '.properties'
                  : mode === 'maven'
                    ? 'Maven XML'
                    : 'Spring YAML'}
            </button>
          ))}
        </div>
      </div>

      <div className="grid grid-cols-1 gap-4 md:grid-cols-2 lg:grid-cols-3">
        <label className="block text-xs">
          <span className="font-medium text-slate-700 dark:text-slate-300">Database Engine</span>
          <select
            value={db}
            onChange={(e) => setDb(e.target.value as DbEngine)}
            className="mt-1 w-full rounded-md border border-slate-300 bg-white px-2.5 py-1.5 text-sm text-slate-900 dark:border-slate-700 dark:bg-slate-950 dark:text-slate-100"
          >
            <option value="postgresql">PostgreSQL 16+</option>
            <option value="mysql">MySQL 8.x+</option>
            <option value="mariadb">MariaDB 11.x+</option>
          </select>
        </label>

        <label className="block text-xs">
          <span className="font-medium text-slate-700 dark:text-slate-300">Naming Strategy</span>
          <select
            value={naming}
            onChange={(e) => setNaming(e.target.value as 'spring' | 'jpa')}
            className="mt-1 w-full rounded-md border border-slate-300 bg-white px-2.5 py-1.5 text-sm text-slate-900 dark:border-slate-700 dark:bg-slate-950 dark:text-slate-100"
          >
            <option value="spring">spring (CamelCase → snake_case)</option>
            <option value="jpa">jpa (PhysicalNamingStrategyStandardImpl)</option>
          </select>
        </label>

        <label className="block text-xs">
          <span className="font-medium text-slate-700 dark:text-slate-300">Fail On Severity</span>
          <select
            value={failOn}
            onChange={(e) => setFailOn(e.target.value as 'error' | 'warning' | 'none')}
            className="mt-1 w-full rounded-md border border-slate-300 bg-white px-2.5 py-1.5 text-sm text-slate-900 dark:border-slate-700 dark:bg-slate-950 dark:text-slate-100"
          >
            <option value="error">error (default)</option>
            <option value="warning">warning (strict)</option>
            <option value="none">none (report-only baseline)</option>
          </select>
        </label>

        <label className="block text-xs">
          <span className="font-medium text-slate-700 dark:text-slate-300">Classes Path</span>
          <input
            type="text"
            value={classesPath}
            onChange={(e) => setClassesPath(e.target.value)}
            className="mt-1 w-full rounded-md border border-slate-300 bg-white px-2.5 py-1.5 font-mono text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-950 dark:text-slate-100"
          />
        </label>

        <label className="block text-xs">
          <span className="font-medium text-slate-700 dark:text-slate-300">DB User / Password Env</span>
          <div className="mt-1 flex gap-1.5">
            <input
              type="text"
              value={user}
              onChange={(e) => setUser(e.target.value)}
              placeholder="rowguard_ro"
              className="w-1/2 rounded-md border border-slate-300 bg-white px-2 py-1.5 font-mono text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-950 dark:text-slate-100"
            />
            <input
              type="text"
              value={passwordEnv}
              onChange={(e) => setPasswordEnv(e.target.value)}
              placeholder="ROWGUARD_DB_PASSWORD"
              className="w-1/2 rounded-md border border-slate-300 bg-white px-2 py-1.5 font-mono text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-950 dark:text-slate-100"
            />
          </div>
        </label>

        <label className="block text-xs">
          <span className="font-medium text-slate-700 dark:text-slate-300">
            Schema / Catalog (optional)
          </span>
          <input
            type="text"
            value={schema}
            onChange={(e) => setSchema(e.target.value)}
            placeholder="Auto-detected when blank"
            className="mt-1 w-full rounded-md border border-slate-300 bg-white px-2.5 py-1.5 font-mono text-xs text-slate-900 dark:border-slate-700 dark:bg-slate-950 dark:text-slate-100"
          />
        </label>
      </div>

      <div className="mt-4 grid grid-cols-1 gap-4 md:grid-cols-2">
        <div className="rounded-lg border border-slate-200 p-3 dark:border-slate-800">
          <div className="mb-2 text-xs font-medium text-slate-700 dark:text-slate-300">
            Rule Selection
          </div>
          <div className="flex flex-wrap gap-2 text-xs">
            {(['default', 'all', 'custom'] as RulePreset[]).map((p) => (
              <button
                key={p}
                type="button"
                onClick={() => setRulePreset(p)}
                className={`rounded px-2.5 py-1 font-medium ${
                  rulePreset === p
                    ? 'bg-teal-700 text-white dark:bg-teal-500 dark:text-slate-950'
                    : 'bg-slate-100 text-slate-700 dark:bg-slate-800 dark:text-slate-300'
                }`}
              >
                {p === 'default' ? 'default (RG001–RG009)' : p === 'all' ? 'all (incl. RG010)' : 'Custom IDs'}
              </button>
            ))}
          </div>

          {rulePreset === 'custom' && (
            <div className="mt-2.5 flex flex-wrap gap-1.5">
              {ALL_RULE_IDS.map((id) => {
                const on = customRules.includes(id)
                return (
                  <button
                    key={id}
                    type="button"
                    onClick={() => toggleRule(id)}
                    className={`rounded border px-2 py-0.5 font-mono text-[11px] ${
                      on
                        ? 'border-teal-600 bg-teal-50 text-teal-800 dark:border-teal-400 dark:bg-teal-950/60 dark:text-teal-200'
                        : 'border-slate-200 text-slate-500 dark:border-slate-700 dark:text-slate-400'
                    }`}
                  >
                    {id}
                  </button>
                )
              })}
            </div>
          )}
        </div>

        <div className="rounded-lg border border-slate-200 p-3 dark:border-slate-800">
          <div className="mb-2 text-xs font-medium text-slate-700 dark:text-slate-300">
            Options &amp; Incremental Mode
          </div>
          <div className="grid grid-cols-1 gap-1.5 text-xs text-slate-700 sm:grid-cols-2 dark:text-slate-300">
            <label className="inline-flex items-center gap-2">
              <input
                type="checkbox"
                checked={redactValues}
                onChange={(e) => setRedactValues(e.target.checked)}
                className="accent-teal-600"
              />
              <span>Redact PII values</span>
            </label>
            <label className="inline-flex items-center gap-2">
              <input
                type="checkbox"
                checked={assumeDefaultLength}
                onChange={(e) => setAssumeDefaultLength(e.target.checked)}
                className="accent-teal-600"
              />
              <span>Assume length 255</span>
            </label>
            <label className="inline-flex items-center gap-2">
              <input
                type="checkbox"
                checked={includeOptIn}
                onChange={(e) => setIncludeOptIn(e.target.checked)}
                className="accent-teal-600"
              />
              <span>Include opt-in (RG010)</span>
            </label>
            <label className="inline-flex items-center gap-2">
              <input
                type="checkbox"
                checked={incremental}
                onChange={(e) => setIncremental(e.target.checked)}
                className="accent-teal-600"
              />
              <span>Incremental scan</span>
            </label>
          </div>

          <div className="mt-2.5 flex flex-wrap gap-2">
            <input
              type="text"
              value={excludeCol}
              onChange={(e) => setExcludeCol(e.target.value)}
              placeholder="Exclude column glob (e.g. legacy_*)"
              className="min-w-0 flex-1 rounded border border-slate-300 bg-white px-2 py-1 font-mono text-xs dark:border-slate-700 dark:bg-slate-950"
            />
            {incremental && (
              <>
                <input
                  type="text"
                  value={changedSince}
                  onChange={(e) => setChangedSince(e.target.value)}
                  placeholder="2026-12-01T00:00:00Z"
                  className="min-w-0 flex-1 rounded border border-slate-300 bg-white px-2 py-1 font-mono text-xs dark:border-slate-700 dark:bg-slate-950"
                />
                <input
                  type="text"
                  value={watermarkCol}
                  onChange={(e) => setWatermarkCol(e.target.value)}
                  placeholder="updated_at"
                  className="w-28 rounded border border-slate-300 bg-white px-2 py-1 font-mono text-xs dark:border-slate-700 dark:bg-slate-950"
                />
              </>
            )}
          </div>
        </div>
      </div>

      <CodeBlock code={generated.code} language={generated.lang} title={generated.title} />
    </div>
  )
}
