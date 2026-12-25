export type SectionId =
  | 'overview'
  | 'installation'
  | 'quickstart'
  | 'databases'
  | 'rules'
  | 'cli'
  | 'configuration'
  | 'integrations'
  | 'workflows'
  | 'workarounds'
  | 'security'
  | 'generator'

export interface NavItem {
  id: SectionId
  slug: string
  title: string
  shortDesc: string
  group: string
  headings: { id: string; label: string }[]
}

export const BASE_PATH = '/rowguard-jpa'

export const NAV_GROUPS: { label: string; items: NavItem[] }[] = [
  {
    label: 'Getting Started',
    items: [
      {
        id: 'overview',
        slug: '',
        title: 'Overview & Architecture',
        shortDesc: 'Why rowguard-jpa exists, pipeline stages, and module layout.',
        group: 'Getting Started',
        headings: [
          { id: 'why-rowguard', label: 'Why rowguard-jpa' },
          { id: 'live-demo-preview', label: 'Interactive Report Preview' },
          { id: 'pipeline-flow', label: 'Scan Pipeline' },
          { id: 'module-matrix', label: 'Project Modules' },
        ],
      },
      {
        id: 'installation',
        slug: 'installation',
        title: 'Installation',
        shortDesc: 'Uber-JAR, Docker / GHCR, Maven, Gradle, JUnit, and building from source.',
        group: 'Getting Started',
        headings: [
          { id: 'install-cli', label: 'CLI Uber-JAR & Wrapper' },
          { id: 'install-docker', label: 'Docker & GHCR' },
          { id: 'install-maven', label: 'Java / Maven / JUnit / Starter' },
          { id: 'install-source', label: 'Building from Source' },
        ],
      },
      {
        id: 'quickstart',
        slug: 'quickstart',
        title: 'Quick Start & Demo',
        shortDesc: 'Run the deterministic 18-bad-row HR demo across Postgres, MySQL, and MariaDB.',
        group: 'Getting Started',
        headings: [
          { id: 'demo-automated', label: 'Automated Script (run-demo)' },
          { id: 'demo-manual', label: '4-Command Manual Run' },
          { id: 'demo-expected', label: 'Expected 18 Findings' },
        ],
      },
    ],
  },
  {
    label: 'Core Reference',
    items: [
      {
        id: 'databases',
        slug: 'databases',
        title: 'Databases & Dialects',
        shortDesc: 'PostgreSQL 16+, MySQL 8.x+, and MariaDB 11.x+ setup, grants, and SQL differences.',
        group: 'Core Reference',
        headings: [
          { id: 'db-matrix', label: 'Dialect Capability Matrix' },
          { id: 'db-grants', label: 'Read-Only User Grants' },
          { id: 'db-schema-resolution', label: 'Schema & Catalog Auto-Detection' },
        ],
      },
      {
        id: 'rules',
        slug: 'rules',
        title: 'Rules Reference (RG001–RG010)',
        shortDesc: 'Every built-in check, severity, opt-in behavior, SQL probe, and fix guide.',
        group: 'Core Reference',
        headings: [
          { id: 'rule-explorer', label: 'Interactive Rule Explorer' },
          { id: 'rule-severity-matrix', label: 'Severity & Selection' },
        ],
      },
      {
        id: 'cli',
        slug: 'cli',
        title: 'CLI & Exit Codes',
        shortDesc: 'scan, rules, explain subcommands, every flag, password safety, and exit codes 0–3.',
        group: 'Core Reference',
        headings: [
          { id: 'cli-subcommands', label: 'Subcommands' },
          { id: 'cli-flags', label: 'All scan Flags' },
          { id: 'cli-passwords', label: 'Password Resolution' },
          { id: 'cli-exits', label: 'Exit Codes & Fail Thresholds' },
        ],
      },
      {
        id: 'configuration',
        slug: 'configuration',
        title: 'Config Files & Properties',
        shortDesc: 'Reusable .properties files (--config), key normalization, and hibernate.* pass-through.',
        group: 'Core Reference',
        headings: [
          { id: 'config-precedence', label: 'Precedence & Normalization' },
          { id: 'config-keys', label: 'Supported Config Keys' },
          { id: 'config-example', label: 'Annotated rowguard.properties' },
        ],
      },
    ],
  },
  {
    label: 'Java & Build Integrations',
    items: [
      {
        id: 'integrations',
        slug: 'integrations',
        title: 'Library, JUnit, Maven & Spring',
        shortDesc: 'RowGuard.builder(), RowGuardAssertions, rowguard:scan Mojo, and Actuator endpoint.',
        group: 'Java & Build Integrations',
        headings: [
          { id: 'int-core', label: 'rowguard-core Builder API' },
          { id: 'int-junit', label: 'rowguard-junit Assertions' },
          { id: 'int-maven', label: 'rowguard-maven-plugin' },
          { id: 'int-spring', label: 'rowguard-spring-boot-starter' },
        ],
      },
    ],
  },
  {
    label: 'Operations & Workarounds',
    items: [
      {
        id: 'workflows',
        slug: 'workflows',
        title: 'CI, Incremental & Filtering',
        shortDesc: 'Watermark scans, glob exclusions, naming strategies, JSON/HTML reports, and Actions.',
        group: 'Operations & Workarounds',
        headings: [
          { id: 'wf-incremental', label: 'Incremental Scanning' },
          { id: 'wf-exclusions', label: 'Entity, Table & Column Globs' },
          { id: 'wf-naming', label: 'Naming Strategies & Classpath' },
          { id: 'wf-ci', label: 'GitHub Actions & Reports' },
        ],
      },
      {
        id: 'workarounds',
        slug: 'workarounds',
        title: 'Workarounds, Quirks & Notices',
        shortDesc: 'Bytecode length, converters, TABLE_PER_CLASS, soft deletes, collations, and rollouts.',
        group: 'Operations & Workarounds',
        headings: [
          { id: 'wk-catalog', label: 'All Workarounds & Edge Cases' },
          { id: 'wk-notices', label: 'Notice Codes Reference' },
        ],
      },
      {
        id: 'security',
        slug: 'security',
        title: 'Read-Only Safety & Architecture',
        shortDesc: 'SqlGuard, information_schema quoting, rollback guarantees, and URL scrubbing.',
        group: 'Operations & Workarounds',
        headings: [
          { id: 'sec-guarantees', label: 'Zero-Write Guarantees' },
          { id: 'sec-sqlguard', label: 'SqlGuard & Identifier Validation' },
          { id: 'sec-credentials', label: 'Credential & PII Protection' },
        ],
      },
      {
        id: 'generator',
        slug: 'generator',
        title: 'Interactive Config Builder',
        shortDesc: 'Compose CLI commands, .properties, Maven XML, or Spring YAML live.',
        group: 'Operations & Workarounds',
        headings: [
          { id: 'gen-tool', label: 'Interactive Generator' },
        ],
      },
    ],
  },
]

export const ALL_NAV_ITEMS: NavItem[] = NAV_GROUPS.flatMap((g) => g.items)

export function sectionToUrl(id: SectionId, anchor?: string): string {
  const item = ALL_NAV_ITEMS.find((n) => n.id === id)
  const slugPart = item && item.slug ? `${item.slug}/` : ''
  const base = `${BASE_PATH}/${slugPart}`
  return anchor ? `${base}#${anchor}` : base
}

export function pathToSection(pathname: string): SectionId {
  let clean = pathname
  if (clean.startsWith(BASE_PATH)) {
    clean = clean.slice(BASE_PATH.length)
  }
  clean = clean.replace(/^\/+|\/+$/g, '').replace(/\.html$/i, '')
  if (!clean || clean === 'index') {
    return 'overview'
  }
  const match = ALL_NAV_ITEMS.find((n) => n.slug === clean || n.id === clean)
  return match ? match.id : 'overview'
}
