import type { SectionId } from './navigation'

export interface RuleDoc {
  id: string
  name: string
  severity: 'ERROR' | 'WARNING'
  optIn: boolean
  appliesWhen: string
  summary: string
  whatBreaks: string
  javaExample: string
  failingData: string
  dialectBehavior: {
    postgres: string
    mysql: string
    mariadb: string
  }
  dataFix: string
  mappingFix: string
  falsePositives: string[]
}

export const RULES: RuleDoc[] = [
  {
    id: 'RG001',
    name: 'UNKNOWN_ENUM_STRING',
    severity: 'ERROR',
    optIn: false,
    appliesWhen: '@Enumerated(EnumType.STRING) or String-mapped enum attribute',
    summary: 'Non-null database string does not match any declared Java enum constant (exact, case-sensitive).',
    whatBreaks:
      'Hibernate resolves string-mapped enums via Enum.valueOf(...) using exact, case-sensitive matching. Any row containing a removed constant, legacy status, trailing typo, or mismatched case (e.g. "active" vs "ACTIVE") throws IllegalArgumentException when loading the entity.',
    javaExample: `public enum EmploymentStatus { ACTIVE, ON_LEAVE, TERMINATED }

@Entity @Table(name = "employees")
public class Employee {
  @Enumerated(EnumType.STRING)
  private EmploymentStatus status;
}`,
    failingData: "status = 'ON_SABBATICAL' or status = 'active'",
    dialectBehavior: {
      postgres: 'Casts column to text and checks col::text NOT IN (?, ...)',
      mysql: 'Forces binary comparison: CONVERT(CAST(col AS CHAR) USING utf8mb4) COLLATE utf8mb4_bin NOT IN (?, ...)',
      mariadb: 'Forces binary comparison: CONVERT(CAST(col AS CHAR) USING utf8mb4) COLLATE utf8mb4_bin NOT IN (?, ...)',
    },
    dataFix: 'Update legacy or differently cased rows to a valid constant name in your enum.',
    mappingFix: 'Restore the missing constant to the Java enum if it still represents a valid domain state.',
    falsePositives: [
      'Columns annotated with @Convert or matched by @Converter(autoApply = true) are skipped with CUSTOM_CONVERTER.',
      'Numeric DB columns mapped as EnumType.STRING are skipped with TYPE_MISMATCH.',
    ],
  },
  {
    id: 'RG002',
    name: 'ENUM_ORDINAL_OUT_OF_RANGE',
    severity: 'ERROR',
    optIn: false,
    appliesWhen: '@Enumerated(EnumType.ORDINAL) (also JPA default when @Enumerated is omitted)',
    summary: 'Non-null integer ordinal is negative (< 0) or >= Enum.values().length.',
    whatBreaks:
      'Hibernate indexes directly into Enum.values()[ordinal]. Any negative integer or index >= number of constants throws ArrayIndexOutOfBoundsException or Hibernate mapping errors at load time.',
    javaExample: `public enum LeaveType { ANNUAL, SICK, UNPAID } // valid: 0, 1, 2

@Entity @Table(name = "leave_requests")
public class LeaveRequest {
  @Enumerated(EnumType.ORDINAL)
  private LeaveType type;
}`,
    failingData: 'type = 7 or type = -1',
    dialectBehavior: {
      postgres: 'Checks col IS NOT NULL AND (col < 0 OR col >= ?)',
      mysql: 'Checks col IS NOT NULL AND (col < 0 OR col >= ?)',
      mariadb: 'Checks col IS NOT NULL AND (col < 0 OR col >= ?)',
    },
    dataFix: 'Remap invalid ordinals to valid enum indices before application queries touch those rows.',
    mappingFix: 'Migrate new columns to @Enumerated(EnumType.STRING) so reordering constants cannot silently corrupt meaning.',
    falsePositives: [
      'Reordered enum constants inside [0, length - 1] cannot be detected purely from schema metadata.',
      'Columns using @Convert are skipped with CUSTOM_CONVERTER; text columns emit TYPE_MISMATCH.',
    ],
  },
  {
    id: 'RG003',
    name: 'NULL_IN_PRIMITIVE',
    severity: 'ERROR',
    optIn: false,
    appliesWhen: 'Java primitive field (boolean, byte, short, int, long, float, double, char)',
    summary: 'Database column contains NULL while the entity attribute is a Java primitive.',
    whatBreaks:
      'Java primitives cannot represent null. When a nullable column (often added in an older migration without NOT NULL) contains NULL, Hibernate throws PropertyAccessException while hydrating the entity.',
    javaExample: `@Entity @Table(name = "employees")
public class Employee {
  private int grade; // primitive int cannot hold NULL
}`,
    failingData: 'grade IS NULL',
    dialectBehavior: {
      postgres: 'Checks col IS NULL',
      mysql: 'Checks col IS NULL',
      mariadb: 'Checks col IS NULL',
    },
    dataFix: 'Backfill NULL values to the domain default and apply a NOT NULL database constraint.',
    mappingFix: 'Change the field to a boxed wrapper (Integer, Boolean, etc.) if NULL is valid for legacy rows.',
    falsePositives: [
      'Subclass columns inside @Inheritance(InheritanceType.SINGLE_TABLE) are automatically exempted because sibling rows validly leave them NULL.',
      'RG004 is automatically suppressed when RG003 applies to the same column to prevent duplicate findings.',
    ],
  },
  {
    id: 'RG004',
    name: 'NULL_IN_NON_NULLABLE',
    severity: 'WARNING',
    optIn: false,
    appliesWhen: 'Non-primitive attribute marked @Column(nullable = false), @Basic(optional = false), or @ManyToOne(optional = false)',
    summary: 'Database column contains NULL while JPA mapping declares it non-nullable.',
    whatBreaks:
      'Reading a NULL row into a boxed Java field may succeed initially, then fail Bean Validation, subsequent merges/updates, GraphQL non-null resolvers, or Kotlin non-null callers.',
    javaExample: `@Entity @Table(name = "leave_requests")
public class LeaveRequest {
  @Column(nullable = false)
  private String reason;
}`,
    failingData: 'reason IS NULL',
    dialectBehavior: {
      postgres: 'Checks col IS NULL',
      mysql: 'Checks col IS NULL',
      mariadb: 'Checks col IS NULL',
    },
    dataFix: 'Backfill NULL rows and add a database NOT NULL constraint so schema and entity stay aligned.',
    mappingFix: 'Remove nullable = false (or optional = false) if NULL is legitimately allowed.',
    falsePositives: [
      'Primitive fields are reported solely as RG003 (ERROR) instead of RG004.',
      '@Inheritance(InheritanceType.SINGLE_TABLE) subclass columns are excluded.',
    ],
  },
  {
    id: 'RG005',
    name: 'STRING_EXCEEDS_LENGTH',
    severity: 'WARNING',
    optIn: false,
    appliesWhen: 'String attribute with explicit @Column(length = N) in bytecode (or any String with --assume-default-length using 255)',
    summary: 'Stored character length exceeds the mapped @Column(length = N) constraint.',
    whatBreaks:
      'When DDL permits longer strings (e.g. text, longtext, or a widened varchar) than JPA metadata expects, re-saving loaded entities, Bean Validation, or downstream systems enforcing @Column(length) fail or truncate unexpectedly.',
    javaExample: `@Entity @Table(name = "employees")
public class Employee {
  @Column(length = 200)
  private String bio; // DB column is TEXT
}`,
    failingData: 'char_length(bio) > 200',
    dialectBehavior: {
      postgres: 'Checks col IS NOT NULL AND char_length(col) > ?',
      mysql: 'Checks col IS NOT NULL AND CHAR_LENGTH(col) > ?',
      mariadb: 'Checks col IS NOT NULL AND CHAR_LENGTH(col) > ?',
    },
    dataFix: 'Trim, normalize, or archive oversized strings if the shorter limit is authoritative.',
    mappingFix: 'Update @Column(length = ...), remove explicit length, or set columnDefinition = "text".',
    falsePositives: [
      'ClassGraph inspects bytecode AnnotationInfo.getParameterValues(false) so fields without an explicit length = ... written in source are NOT checked against JPA’s implicit 255 default unless --assume-default-length is enabled.',
      '@Lob, @JdbcTypeCode LONG/LOB types, and columnDefinition containing "text" also disable length checking by default.',
    ],
  },
  {
    id: 'RG006',
    name: 'NUMERIC_OVERFLOW',
    severity: 'ERROR',
    optIn: false,
    appliesWhen: 'Narrow Java numeric field (byte, short, int, long, float or boxed wrappers) backed by a wider DB numeric column',
    summary: 'Database numeric value falls outside the representable range of the mapped Java numeric type.',
    whatBreaks:
      'When PostgreSQL BIGINT/NUMERIC or MySQL/MariaDB BIGINT/DECIMAL holds a value outside Byte, Short, Integer, Long, or Float bounds, JDBC throws numeric overflow errors or Hibernate silently truncates/loses precision.',
    javaExample: `@Entity @Table(name = "metrics")
public class Metric {
  @Id private long id;
  private int counter; // DB column is BIGINT
}`,
    failingData: 'counter = 3000000000 (> Integer.MAX_VALUE)',
    dialectBehavior: {
      postgres: 'Checks col IS NOT NULL AND (col < ? OR col > ?) with bound BigDecimal min/max',
      mysql: 'Checks col IS NOT NULL AND (col < ? OR col > ?) with bound BigDecimal min/max',
      mariadb: 'Checks col IS NOT NULL AND (col < ? OR col > ?) with bound BigDecimal min/max',
    },
    dataFix: 'Clamp, repair, or archive out-of-range rows.',
    mappingFix: 'Widen the entity field (int → long, short → int, float → double, or BigDecimal).',
    falsePositives: [
      'Columns with @Convert are skipped with CUSTOM_CONVERTER.',
      'Non-numeric DB columns (like varchar) are skipped with TYPE_MISMATCH.',
    ],
  },
  {
    id: 'RG007',
    name: 'INVALID_UUID',
    severity: 'ERROR',
    optIn: false,
    appliesWhen: 'Attribute typed as java.util.UUID',
    summary: 'Non-null text value does not match canonical 8-4-4-4-12 UUID format.',
    whatBreaks:
      'When a java.util.UUID field maps onto a text/varchar column (common in legacy migrations or MySQL/MariaDB schemas without native UUID), malformed strings throw IllegalArgumentException: Invalid UUID string inside UUID.fromString(...).',
    javaExample: `@Entity @Table(name = "accounts")
public class Account {
  @Id private long id;
  private UUID externalRef; // DB column is VARCHAR(64)
}`,
    failingData: "external_ref = 'not-a-uuid'",
    dialectBehavior: {
      postgres: "Checks col IS NOT NULL AND col::text !~* '^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$'",
      mysql: 'Checks col IS NOT NULL AND NOT (CAST(col AS CHAR) REGEXP ?)',
      mariadb: 'Checks col IS NOT NULL AND NOT (CAST(col AS CHAR) REGEXP ?)',
    },
    dataFix: 'Fix or archive malformed strings so every row conforms to canonical 36-char UUID syntax.',
    mappingFix: 'Migrate the column to native UUID (PostgreSQL/MariaDB 10.7+) or map legacy free-text identifiers as String.',
    falsePositives: [
      'Native PostgreSQL/MariaDB uuid columns run cleanly and report 0 findings.',
      'Numeric DB columns emit TYPE_MISMATCH; @Convert emits CUSTOM_CONVERTER.',
    ],
  },
  {
    id: 'RG008',
    name: 'INVALID_TEMPORAL_FORMAT',
    severity: 'ERROR',
    optIn: false,
    appliesWhen: 'LocalDate, LocalDateTime, LocalTime, Instant, OffsetDateTime, ZonedDateTime, java.util.Date, java.sql.Date/Time/Timestamp',
    summary: 'Value cannot be parsed as the mapped Java date/time type (e.g. "TBD" or "2026-02-30").',
    whatBreaks:
      'Legacy text-backed date columns often hide free-text placeholders ("TBD", "N/A") or impossible calendar dates ("2026-02-30"). When JPA/JDBC parses those rows, deserialization throws DateTimeParseException or SQLException.',
    javaExample: `@Entity @Table(name = "events")
public class Event {
  @Id private long id;
  private LocalDate scheduledOn; // DB column is VARCHAR(32)
}`,
    failingData: "scheduled_on = '2026-02-30' or 'TBD'",
    dialectBehavior: {
      postgres: 'Uses PostgreSQL 16+ pg_input_is_valid(col::text, ?::text) for exact native parser validation without aborting the query.',
      mysql: 'Combines ISO REGEXP + DATE_ADD(STR_TO_DATE(...), INTERVAL 0 DAY/SECOND) IS NOT NULL.',
      mariadb: 'Combines ISO REGEXP + DATE_ADD(STR_TO_DATE(...), INTERVAL 0 DAY/SECOND) IS NOT NULL (catches Feb 30 even when ALLOW_INVALID_DATES is permissive).',
    },
    dataFix: 'Cleanse or null out unparseable dates/times before switching queries or schema types.',
    mappingFix: 'Convert text columns to native DATE/DATETIME/TIMESTAMP once clean, or map free-text dates as String.',
    falsePositives: [
      'Native temporal columns validate cleanly with zero false positives.',
      'Numeric columns (such as epoch millis stored in BIGINT) emit TYPE_MISMATCH.',
    ],
  },
  {
    id: 'RG009',
    name: 'INVALID_JSON_SHAPE',
    severity: 'ERROR',
    optIn: false,
    appliesWhen: 'Attribute annotated with @JdbcTypeCode(SqlTypes.JSON)',
    summary: 'Value is malformed JSON or has a mismatched top-level type (JSON array vs object).',
    whatBreaks:
      'When Hibernate maps @JdbcTypeCode(SqlTypes.JSON) to a Map/POJO (expects JSON object) or List/array (expects JSON array) over a text/json column, malformed JSON syntax or top-level shape mismatches crash Jackson/JSON deserialization.',
    javaExample: `@Entity @Table(name = "webhooks")
public class Webhook {
  @Id private long id;
  @JdbcTypeCode(SqlTypes.JSON)
  private Map<String, Object> payload; // expects OBJECT
}`,
    failingData: "payload = '{broken' or payload = '[1, 2, 3]'",
    dialectBehavior: {
      postgres: 'Guards with pg_input_is_valid(col::text, \'jsonb\') before inspecting jsonb_typeof(col::jsonb).',
      mysql: 'Guards with JSON_VALID(col) = 1 before inspecting JSON_TYPE(col) <> ? (OBJECT or ARRAY).',
      mariadb: 'Guards with JSON_VALID(col) = 1 before inspecting JSON_TYPE(col) <> ? (works on LONGTEXT JSON aliases).',
    },
    dataFix: 'Repair invalid JSON payloads or normalize top-level object vs array documents.',
    mappingFix: 'Match Java field type to data (Map/POJO -> OBJECT, List/array -> ARRAY, JsonNode/String -> ANY).',
    falsePositives: [
      'JsonNode and String JSON attributes use JsonShape.ANY (syntax checked, any valid JSON accepted).',
      'Numeric columns emit TYPE_MISMATCH.',
    ],
  },
  {
    id: 'RG010',
    name: 'ORPHAN_FOREIGN_KEY',
    severity: 'ERROR',
    optIn: true,
    appliesWhen: 'Single-column @ManyToOne or @OneToOne association (enabled via --include-opt-in, --rules all, or --rules RG010)',
    summary: 'Non-null foreign key value has no matching row in the referenced parent table.',
    whatBreaks:
      'When FK constraints were omitted, dropped, or bypassed during bulk imports, non-null child FK columns point to non-existent parent IDs. Hibernate throws EntityNotFoundException (Unable to find ... with id ...) on fetch or lazy proxy initialization.',
    javaExample: `@Entity @Table(name = "leave_requests")
public class LeaveRequest {
  @Id private long id;
  @ManyToOne(optional = false)
  @JoinColumn(name = "employee_id")
  private Employee employee;
}`,
    failingData: 'employee_id = 99999 while employees has no id = 99999',
    dialectBehavior: {
      postgres: 'Runs SELECT NOT EXISTS (SELECT 1 FROM parent WHERE parent_pk = child_fk) safely inside the read-only scan.',
      mysql: 'Runs NOT EXISTS subquery with compatible-type validation across numeric, UUID, or text FK columns.',
      mariadb: 'Runs NOT EXISTS subquery with compatible-type validation across numeric, UUID, or text FK columns.',
    },
    dataFix: 'Restore missing parent rows, reassign dangling foreign keys, or NULL/delete orphaned children.',
    mappingFix: 'Add a DB FOREIGN KEY constraint; use @NotFound(action = NotFoundAction.IGNORE) only if intentional.',
    falsePositives: [
      'Opt-in by default to avoid unexpected cross-table scans against split schemas or archived tables.',
      'Composite FKs and TABLE_PER_CLASS targets are safely skipped; missing parent tables/columns emit SKIPPED notices.',
    ],
  },
]

export interface CliFlagDoc {
  flag: string
  arg: string
  defaultVal: string
  repeatable: boolean
  configKey: string
  description: string
}

export const CLI_FLAGS: CliFlagDoc[] = [
  {
    flag: '--config',
    arg: '<path>',
    defaultVal: '—',
    repeatable: false,
    configKey: '—',
    description: 'Load reusable options from a .properties file. Explicit CLI flags always override file entries.',
  },
  {
    flag: '--classes',
    arg: '<path>',
    defaultVal: 'Required',
    repeatable: true,
    configKey: 'classes',
    description: 'Directories or JARs containing compiled JPA entity classes (scanned via ClassGraph).',
  },
  {
    flag: '--classpath',
    arg: '<path>',
    defaultVal: '—',
    repeatable: true,
    configKey: 'classpath',
    description: 'Extra JARs or directories needed on the entity classloader (e.g. enums, shared modules, custom naming strategy).',
  },
  {
    flag: '--jdbc-url',
    arg: '<url>',
    defaultVal: 'Required',
    repeatable: false,
    configKey: 'jdbcUrl',
    description: 'Target JDBC URL (jdbc:postgresql://..., jdbc:mysql://..., or jdbc:mariadb://...).',
  },
  {
    flag: '--user',
    arg: '<name>',
    defaultVal: 'Required',
    repeatable: false,
    configKey: 'user',
    description: 'Database username (strictly read-only SELECT role recommended).',
  },
  {
    flag: '--password-env',
    arg: '<VAR>',
    defaultVal: '—',
    repeatable: false,
    configKey: 'passwordEnv',
    description: 'Recommended. Read database password from the named environment variable.',
  },
  {
    flag: '--password-file',
    arg: '<path>',
    defaultVal: '—',
    repeatable: false,
    configKey: 'passwordFile',
    description: 'Read database password from a file (trailing CR/LF newlines stripped automatically).',
  },
  {
    flag: '--password',
    arg: '<value>',
    defaultVal: '—',
    repeatable: false,
    configKey: '—',
    description: 'Inline password (discouraged; logs a security warning and cannot be stored in --config files).',
  },
  {
    flag: '--schema',
    arg: '<name>',
    defaultVal: 'Auto-detected',
    repeatable: false,
    configKey: 'schema',
    description: 'Default schema or catalog when @Table(schema) is omitted ("public" for Postgres; JDBC catalog for MySQL/MariaDB).',
  },
  {
    flag: '--naming-strategy',
    arg: '<spring|jpa|fqcn>',
    defaultVal: 'spring',
    repeatable: false,
    configKey: 'namingStrategy',
    description: 'Hibernate PhysicalNamingStrategy: spring (CamelCase -> snake_case), jpa (identity), or custom class FQCN.',
  },
  {
    flag: '--hibernate-property',
    arg: '<k=v>',
    defaultVal: '—',
    repeatable: true,
    configKey: 'hibernate.<key>',
    description: 'Additional Hibernate bootstrap property passed to MetadataBuilder.',
  },
  {
    flag: '--rules',
    arg: '<default|all|RG001,...>',
    defaultVal: 'default',
    repeatable: false,
    configKey: 'rules',
    description: 'Select "default" (RG001–RG009), "all" (includes opt-in RG010), or comma-separated IDs.',
  },
  {
    flag: '--include-opt-in',
    arg: 'boolean',
    defaultVal: 'false',
    repeatable: false,
    configKey: 'includeOptIn',
    description: 'Include opt-in rules such as RG010 alongside default or explicitly listed rules.',
  },
  {
    flag: '--exclude-entity',
    arg: '<glob>',
    defaultVal: '—',
    repeatable: true,
    configKey: 'excludeEntities',
    description: 'Glob pattern excluding matching Hibernate entity names (e.g. "*Audit*").',
  },
  {
    flag: '--exclude-table',
    arg: '<glob>',
    defaultVal: '—',
    repeatable: true,
    configKey: 'excludeTables',
    description: 'Glob pattern excluding matching database table names (e.g. "legacy_*").',
  },
  {
    flag: '--exclude-column',
    arg: '<glob>',
    defaultVal: '—',
    repeatable: true,
    configKey: 'excludeColumns',
    description: 'Glob matching col, Entity.col, table.col, or Entity.attributePath.',
  },
  {
    flag: '--max-findings-per-rule',
    arg: '<n>',
    defaultVal: '100',
    repeatable: false,
    configKey: 'maxFindingsPerRule',
    description: 'Maximum bad-row IDs & samples fetched per rule per column (must be > 0).',
  },
  {
    flag: '--statement-timeout',
    arg: '<seconds>',
    defaultVal: '30',
    repeatable: false,
    configKey: 'statementTimeout',
    description: 'Per-session query timeout applied inside the read-only transaction.',
  },
  {
    flag: '--assume-default-length',
    arg: 'boolean',
    defaultVal: 'false',
    repeatable: false,
    configKey: 'assumeDefaultLength',
    description: 'Check String attributes without explicit @Column(length) against JPA’s 255-char default.',
  },
  {
    flag: '--redact-values',
    arg: 'boolean',
    defaultVal: 'false',
    repeatable: false,
    configKey: 'redactValues',
    description: 'Mask observed database values as «redacted» while preserving row IDs and counts.',
  },
  {
    flag: '--changed-since',
    arg: '<iso-instant>',
    defaultVal: '—',
    repeatable: false,
    configKey: 'changedSince',
    description: 'Only scan rows where watermark column >= ISO-8601 UTC timestamp (e.g. 2026-12-01T00:00:00Z).',
  },
  {
    flag: '--watermark-column',
    arg: '<col|table=col>',
    defaultVal: '—',
    repeatable: true,
    configKey: 'watermarkColumns',
    description: 'Default temporal watermark column, or entity/table=column override (required with --changed-since).',
  },
  {
    flag: '--report',
    arg: '<path>',
    defaultVal: '—',
    repeatable: false,
    configKey: 'report',
    description: 'Write the self-contained single-file React HTML report.',
  },
  {
    flag: '--json',
    arg: '<path>',
    defaultVal: '—',
    repeatable: false,
    configKey: 'json',
    description: 'Write the machine-readable JSON scan report.',
  },
  {
    flag: '--fail-on',
    arg: '<error|warning|none>',
    defaultVal: 'error',
    repeatable: false,
    configKey: 'failOn',
    description: 'Minimum severity causing CLI exit code 1 (ERROR=errors only, WARNING=errors+warnings, NONE=always 0).',
  },
  {
    flag: '--quiet',
    arg: 'boolean',
    defaultVal: 'false',
    repeatable: false,
    configKey: 'quiet',
    description: 'Suppress header, notices, and clean-scan prose (cannot be combined with --verbose).',
  },
  {
    flag: '--verbose',
    arg: 'boolean',
    defaultVal: 'false',
    repeatable: false,
    configKey: 'verbose',
    description: 'Print full scan metadata and suggested SQL fixes in console output.',
  },
]

export interface WorkaroundItem {
  id: string
  category: 'Mapping' | 'Database Dialect' | 'CI & Performance' | 'Inheritance & Filters'
  title: string
  symptom: string
  whyItHappens: string
  workaround: string
  codeOrCommand?: string
}

export const WORKAROUNDS: WorkaroundItem[] = [
  {
    id: 'wk-length-bytecode',
    category: 'Mapping',
    title: 'String TEXT columns not flagged by RG005 (or flagged when unintended)',
    symptom: 'You expect String fields without explicit @Column(length = ...) to fail > 255 chars, or you want RG005 to skip a legacy String column.',
    whyItHappens:
      'JPA’s @Column annotation defaults length() to 255 in compiled class files, making @Column(nullable = false) on a PostgreSQL TEXT column indistinguishable from @Column(length = 255) in Hibernate metadata. rowguard-jpa uses ClassGraph bytecode analysis (AnnotationInfo.getParameterValues(false)) to check RG005 ONLY when length = ... was explicitly written.',
    workaround:
      'To opt into checking unannotated String columns against 255, pass --assume-default-length (or builder.assumeDefaultLength(true)). To prevent RG005 on long text fields even with an annotation, add @Lob, @JdbcTypeCode(SqlTypes.LONGVARCHAR / CLOB), or columnDefinition = "text".',
    codeOrCommand: `rowguard scan --assume-default-length --classes target/classes ...`,
  },
  {
    id: 'wk-custom-converter',
    category: 'Mapping',
    title: 'Attributes with @Convert or @Converter(autoApply = true) are skipped',
    symptom: 'Report shows a SKIPPED notice with code CUSTOM_CONVERTER for an enum, JSON, or temporal field.',
    whyItHappens:
      'An AttributeConverter<X, Y> can transform values arbitrarily (for example storing enum codes like "A" / "L" instead of "ACTIVE" / "ON_LEAVE", encrypted text, or custom date formats). Guessing raw DB compatibility would produce false positives.',
    workaround:
      'Nullability checks (RG003 / RG004) are still safe to reason about at the column level or verify separately via JUnit integration tests that round-trip the AttributeConverter against a seeded container. Use --exclude-column if you want to suppress notices for intentionally custom-encoded columns.',
  },
  {
    id: 'wk-table-per-class',
    category: 'Inheritance & Filters',
    title: 'InheritanceType.TABLE_PER_CLASS entities emit UNSUPPORTED_INHERITANCE',
    symptom: 'Entity hierarchy is skipped with notice UNSUPPORTED_INHERITANCE ("InheritanceType.TABLE_PER_CLASS is unsupported").',
    whyItHappens:
      'UnionSubclass hierarchies span separate physical tables per concrete class without a shared root table representation in HibernateMappingExtractor.',
    workaround:
      'Either migrate inheritance to SINGLE_TABLE or JOINED, or scan the concrete table mappings via standalone non-union entity classes (or JUnit @Entity test mirrors) pointed at each concrete table.',
  },
  {
    id: 'wk-single-table-nulls',
    category: 'Inheritance & Filters',
    title: 'Nullable columns on SINGLE_TABLE subclasses',
    symptom: 'A @Column(nullable = false) or primitive field on a subclass inside @Inheritance(SINGLE_TABLE) is NOT flagged by RG003 or RG004.',
    whyItHappens:
      'In single-table inheritance, rows belonging to sibling discriminator types legitimately store NULL in another subclass’s columns. Flagging them would flood reports with false positives.',
    workaround:
      'Intended behavior (partOfSubclassInSingleTable = true). If you require strict non-null enforcement per discriminator type, add PostgreSQL/MySQL CHECK constraints gated by the discriminator column or switch to JOINED inheritance.',
  },
  {
    id: 'wk-soft-delete',
    category: 'Inheritance & Filters',
    title: 'Soft-deleted rows (@SQLRestriction / @Where / @Filter) are still scanned',
    symptom: 'Archived or soft-deleted rows trigger RG001/RG003/RG008 even though Hibernate normally hides them in normal repository queries.',
    whyItHappens:
      'rowguard-jpa intentionally ignores soft-delete filters because native queries, admin endpoints, batch jobs, and audit loaders still read soft-deleted rows and crash when hydrating them.',
    workaround:
      'Fix or archive historical soft-deleted rows, isolate archival tables with --exclude-table "archive_*", or use incremental scanning (--changed-since + --watermark-column updated_at) to focus CI gates on newly mutated records.',
    codeOrCommand: `rowguard scan --changed-since 2026-12-01T00:00:00Z --watermark-column updated_at ...`,
  },
  {
    id: 'wk-mysql-schema',
    category: 'Database Dialect',
    title: 'MySQL / MariaDB "Unknown table" or schema vs catalog mismatch',
    symptom: 'Entities with @Table(schema = "public") fail with MISSING_TABLE on MySQL/MariaDB, or you aren’t sure what --schema to pass.',
    whyItHappens:
      'PostgreSQL defaults unqualified tables to the "public" schema, whereas MySQL and MariaDB treat schemas as databases/catalogs (resolved from Connection.getCatalog()). Hardcoding schema = "public" breaks cross-database scans.',
    workaround:
      'Omit --schema in CLI, Maven, and Spring Boot (v2.0.0 defaults to null -> DialectRegistry auto-resolves "public" on Postgres and the JDBC catalog on MySQL/MariaDB). For entities using @Table(schema = ...), keep schema portable or pass --schema <database_name>.',
  },
  {
    id: 'wk-mysql-enum-case',
    category: 'Database Dialect',
    title: 'MySQL/MariaDB case-insensitive collation hiding "active" vs "ACTIVE" enum bugs',
    symptom: 'Standard MySQL SQL queries treat "active" = "ACTIVE" as equal under utf8mb4_0900_ai_ci / utf8mb4_general_ci, yet Java Enum.valueOf("active") crashes.',
    whyItHappens:
      'MySQL and MariaDB default collations are case-insensitive, masking exact-case mismatches in naive NOT IN (...) checks.',
    workaround:
      'Built in automatically: AbstractMySqlFamilyDialect wraps RG001 enum probes in CONVERT(CAST(col AS CHAR) USING utf8mb4) COLLATE utf8mb4_bin NOT IN (...), catching casing drift like "active" reliably.',
  },
  {
    id: 'wk-mariadb-dates',
    category: 'Database Dialect',
    title: 'MariaDB permissive STR_TO_DATE accepting invalid calendar dates like 2026-02-30',
    symptom: 'On MariaDB 11.x, STR_TO_DATE(\'2026-02-30\', \'%Y-%m-%d\') can return a non-null zero/invalid date unless forced through date arithmetic.',
    whyItHappens:
      'Depending on SQL_MODE (ALLOW_INVALID_DATES vs STRICT_ALL_TABLES), STR_TO_DATE alone may not reject impossible calendar dates like February 30.',
    workaround:
      'Handled automatically in AbstractMySqlFamilyDialect: RG008 wraps STR_TO_DATE(...) inside DATE_ADD(..., INTERVAL 0 DAY/SECOND) IS NOT NULL so impossible dates fail consistently across both MySQL 8.4 and MariaDB 11.4.',
  },
  {
    id: 'wk-rg010-cross-schema',
    category: 'CI & Performance',
    title: 'RG010 ORPHAN_FOREIGN_KEY across split schemas or large parent tables',
    symptom: 'Enabling --rules all scans huge parent tables or reports MISSING_TARGET_TABLE for an association pointing to another database/schema.',
    whyItHappens:
      'RG010 runs NOT EXISTS subqueries across target parent tables and assumes target tables exist in information_schema of the configured schema/catalog.',
    workaround:
      'Keep RG010 opt-in for nightly/staging runs, exclude cross-schema FK columns via --exclude-column "Order.tenantId", or run RG010 selectively with --rules RG010 --changed-since <recent_utc>.',
  },
  {
    id: 'wk-baseline-rollout',
    category: 'CI & Performance',
    title: 'Onboarding onto a noisy legacy database without breaking CI on day one',
    symptom: 'Existing legacy tables already have hundreds of bad historical rows, blocking every pull request if --fail-on error is active.',
    whyItHappens:
      'Legacy databases accumulate bad rows long before rowguard-jpa is introduced.',
    workaround:
      'Phase the rollout in 3 steps: (1) Run with --fail-on none and --redact-values to publish an HTML artifact baseline, (2) Gate only recent rows with --changed-since <cutover_date> --watermark-column updated_at --fail-on error, (3) Backfill old tables and progressively tighten --exclude-table lists to zero.',
    codeOrCommand: `rowguard scan --fail-on none --redact-values --report target/baseline.html ...`,
  },
  {
    id: 'wk-mvnw-mirror',
    category: 'CI & Performance',
    title: 'Maven Wrapper (./mvnw) hitting HTTP 429 or timeout downloading Maven',
    symptom: 'Building from source in CI or restricted environments fails with wget/curl 429 from repo.maven.apache.org.',
    whyItHappens:
      'Maven Central occasionally rate-limits shared CI runner IPs fetching the Maven distribution zip.',
    workaround:
      'Set MVNW_REPOURL to Google’s Maven Central mirror before running ./mvnw.',
    codeOrCommand: `MVNW_REPOURL=https://maven-central.storage-download.googleapis.com/maven2 ./mvnw -B verify`,
  },
]

export const NOTICE_CODES = [
  {
    code: 'CUSTOM_CONVERTER',
    level: 'SKIPPED',
    meaning: 'Column uses @Convert or @Converter(autoApply = true); value-semantic rules (RG001, RG002, RG005–RG009) are skipped safely.',
  },
  {
    code: 'UNSUPPORTED_INHERITANCE',
    level: 'SKIPPED',
    meaning: 'Entity uses @Inheritance(InheritanceType.TABLE_PER_CLASS), which is skipped instead of mis-scanning union subclasses.',
  },
  {
    code: 'MISSING_ID_COLUMN',
    level: 'SKIPPED',
    meaning: 'Entity has no @Id / primary key column in metadata, so deterministic row ID sampling cannot run.',
  },
  {
    code: 'MISSING_TABLE',
    level: 'SKIPPED',
    meaning: 'Mapped table was not found in information_schema.columns for the resolved schema/catalog (check --schema or --naming-strategy).',
  },
  {
    code: 'MISSING_COLUMN',
    level: 'SKIPPED',
    meaning: 'Mapped column was not found in information_schema.columns (check @Column(name) or --naming-strategy spring|jpa).',
  },
  {
    code: 'TYPE_MISMATCH',
    level: 'SKIPPED',
    meaning: 'Physical column type is incompatible with the rule (e.g. text column mapped as primitive numeric RG006 or numeric mapped as UUID RG007).',
  },
  {
    code: 'MISSING_TARGET_TABLE',
    level: 'SKIPPED',
    meaning: 'RG010 target parent table was not found in information_schema for the configured schema.',
  },
  {
    code: 'MISSING_TARGET_COLUMN',
    level: 'SKIPPED',
    meaning: 'RG010 referenced parent key column was not found on the target table.',
  },
  {
    code: 'MISSING_WATERMARK_COLUMN',
    level: 'SKIPPED',
    meaning: 'Incremental --changed-since was requested, but no watermark column was configured or found on the table.',
  },
  {
    code: 'INVALID_WATERMARK_COLUMN',
    level: 'SKIPPED',
    meaning: 'Configured watermark column under --changed-since has a non-temporal DB type (expected timestamp, timestamptz, datetime, or date).',
  },
]

export interface SearchEntry {
  title: string
  subtitle: string
  section: SectionId
  anchor?: string
  keywords: string
}

export const SEARCH_INDEX: SearchEntry[] = [
  {
    title: 'Overview & Scan Pipeline',
    subtitle: 'How rowguard-jpa discovers entities, compiles pushdown SQL, and stays read-only',
    section: 'overview',
    keywords: 'overview architecture classgraph hibernate neutral model pipeline',
  },
  {
    title: 'Installation (CLI, Docker, Maven, Gradle, Source)',
    subtitle: 'GitHub Releases uber-jar, GHCR image, Maven dependencies, SHA-256 verification',
    section: 'installation',
    keywords: 'install download jar docker ghcr maven gradle spring boot junit build source',
  },
  {
    title: 'Quick Start & 18-Row HR Demo',
    subtitle: 'Run ./run-demo.sh for PostgreSQL, MySQL, or MariaDB in seconds',
    section: 'quickstart',
    keywords: 'quick start demo run-demo.sh docker compose 18 bad rows seed',
  },
  {
    title: 'Databases & Dialects (PostgreSQL, MySQL, MariaDB)',
    subtitle: 'Auto-detection, read-only user GRANT SQL, schema vs catalog resolution',
    section: 'databases',
    keywords: 'postgresql mysql mariadb dialect jdbc grant schema catalog timeout collation',
  },
  ...RULES.map((r) => ({
    title: `${r.id} — ${r.name} (${r.severity})`,
    subtitle: r.summary,
    section: 'rules' as SectionId,
    anchor: r.id,
    keywords: `${r.id} ${r.name} ${r.appliesWhen} ${r.severity} ${r.optIn ? 'opt-in' : ''}`,
  })),
  ...CLI_FLAGS.map((f) => ({
    title: `CLI ${f.flag} ${f.arg}`,
    subtitle: f.description,
    section: 'cli' as SectionId,
    keywords: `cli flag ${f.flag} ${f.configKey} ${f.description}`,
  })),
  {
    title: 'Exit Codes (0, 1, 2, 3) & --fail-on',
    subtitle: 'Clean (0), findings at threshold (1), usage error (2), runtime failure (3)',
    section: 'cli',
    anchor: 'cli-exits',
    keywords: 'exit code 0 1 2 3 fail-on error warning none',
  },
  {
    title: 'Config Files (--config rowguard.properties)',
    subtitle: 'Normalized keys, CLI overrides, and hibernate.* pass-through',
    section: 'configuration',
    keywords: 'config properties file hibernate.* precedence CliConfigFile',
  },
  {
    title: 'Java API, JUnit 5, Maven Plugin & Spring Boot Starter',
    subtitle: 'RowGuard.builder(), RowGuardAssertions, rowguard:scan, /actuator/rowguard',
    section: 'integrations',
    keywords: 'java api builder junit assertNoBadRows maven plugin mojo verify spring boot actuator endpoint',
  },
  {
    title: 'Incremental Scanning & Watermark Precedence',
    subtitle: '--changed-since ISO instant and table=column override resolution',
    section: 'workflows',
    anchor: 'wf-incremental',
    keywords: 'incremental changed-since watermark-column tableWatermarkColumns',
  },
  {
    title: 'Glob Exclusions (--exclude-entity / table / column)',
    subtitle: 'Filter entities, tables, or Entity.attributePath patterns',
    section: 'workflows',
    anchor: 'wf-exclusions',
    keywords: 'exclude entity table column glob filter',
  },
  ...WORKAROUNDS.map((w) => ({
    title: `Workaround: ${w.title}`,
    subtitle: w.symptom,
    section: 'workarounds' as SectionId,
    anchor: w.id,
    keywords: `workaround ${w.category} ${w.title} ${w.symptom} ${w.workaround}`,
  })),
  ...NOTICE_CODES.map((n) => ({
    title: `Notice Code: ${n.code}`,
    subtitle: n.meaning,
    section: 'workarounds' as SectionId,
    anchor: 'wk-notices',
    keywords: `notice skipped ${n.code} ${n.meaning}`,
  })),
  {
    title: 'Read-Only Safety & SqlGuard Architecture',
    subtitle: 'SELECT-only AST check, bind parameters, information_schema quoting, URL sanitization',
    section: 'security',
    keywords: 'security read-only sqlguard injection sanitize password rollback zero telemetry',
  },
  {
    title: 'Interactive CLI & Config Generator',
    subtitle: 'Build ready-to-copy CLI commands, .properties, Maven XML, or Spring YAML',
    section: 'generator',
    keywords: 'generator builder interactive cli yaml xml properties',
  },
]
