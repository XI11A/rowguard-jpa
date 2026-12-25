import { useEffect, useMemo, useState } from 'react';
import type { ColumnSummary, Finding, ScanResult, Severity } from './types';

interface AppProps {
  data: ScanResult;
}

interface ColumnGroup {
  key: string;
  summary: ColumnSummary;
  severity: Severity;
  samples: Finding[];
  hint: string;
  suggestedSql: string;
}

type SortField = 'severity' | 'ruleId' | 'entityColumn' | 'totalBadRows' | 'sampledRows';
type SortDirection = 'asc' | 'desc';
type ActiveTab = 'findings' | 'notices';
type ThemePreference = 'system' | 'light' | 'dark';

const SEVERITY_BY_RULE_FALLBACK: Record<string, Severity> = {
  RG001: 'ERROR',
  RG002: 'ERROR',
  RG003: 'ERROR',
  RG004: 'WARNING',
  RG005: 'WARNING',
  RG006: 'ERROR',
  RG007: 'ERROR',
  RG008: 'ERROR',
  RG009: 'ERROR',
  RG010: 'ERROR',
};

function groupKey(entity: string, column: string, ruleId: string): string {
  return `${ruleId}::${entity}::${column}`;
}

function formatRowId(rowId: Record<string, unknown>): string {
  return JSON.stringify(rowId);
}

function copyText(text: string): void {
  if (typeof navigator !== 'undefined' && navigator.clipboard?.writeText) {
    void navigator.clipboard.writeText(text);
  }
}

function resolveInitialDark(): boolean {
  if (typeof window !== 'undefined' && typeof window.matchMedia === 'function') {
    return window.matchMedia('(prefers-color-scheme: dark)').matches;
  }
  return false;
}

export function App({ data }: AppProps) {
  const [activeTab, setActiveTab] = useState<ActiveTab>('findings');
  const [severityFilter, setSeverityFilter] = useState<'ALL' | Severity>('ALL');
  const [ruleFilter, setRuleFilter] = useState<string>('ALL');
  const [searchQuery, setSearchQuery] = useState<string>('');
  const [sortField, setSortField] = useState<SortField>('severity');
  const [sortDirection, setSortDirection] = useState<SortDirection>('asc');
  const [expandedKeys, setExpandedKeys] = useState<Record<string, boolean>>({});
  const [copiedId, setCopiedId] = useState<string | null>(null);
  const [themePref, setThemePref] = useState<ThemePreference>('system');

  const isDark = themePref === 'dark' || (themePref === 'system' && resolveInitialDark());

  useEffect(() => {
    const root = document.documentElement;
    if (themePref === 'system') {
      root.removeAttribute('data-theme');
    } else {
      root.setAttribute('data-theme', themePref);
    }
  }, [themePref]);

  const groups = useMemo<ColumnGroup[]>(() => {
    const findingsMap = new Map<string, Finding[]>();
    for (const finding of data.findings) {
      const key = groupKey(finding.entity, finding.column, finding.ruleId);
      const list = findingsMap.get(key) ?? [];
      list.push(finding);
      findingsMap.set(key, list);
    }

    return data.summaries.map((summary) => {
      const key = groupKey(summary.entity, summary.column, summary.ruleId);
      const samples = findingsMap.get(key) ?? [];
      const first = samples[0];
      const severity: Severity =
        first?.severity ?? SEVERITY_BY_RULE_FALLBACK[summary.ruleId] ?? 'WARNING';
      return {
        key,
        summary,
        severity,
        samples,
        hint: first?.hint ?? 'Inspect affected rows and align database values or JPA mapping.',
        suggestedSql: first?.suggestedSql ?? '',
      };
    });
  }, [data.findings, data.summaries]);

  const distinctRules = useMemo(() => {
    const set = new Set<string>(data.meta.rulesEnabled);
    for (const group of groups) {
      set.add(group.summary.ruleId);
    }
    return Array.from(set).sort();
  }, [data.meta.rulesEnabled, groups]);

  const stats = useMemo(() => {
    let totalBadRows = 0;
    let errorRows = 0;
    let warningRows = 0;
    const affectedTables = new Set<string>();

    for (const group of groups) {
      totalBadRows += group.summary.totalBadRows;
      affectedTables.add(group.summary.table);
      if (group.severity === 'ERROR') {
        errorRows += group.summary.totalBadRows;
      } else {
        warningRows += group.summary.totalBadRows;
      }
    }

    const columnsSkipped = data.notices.filter(
      (n) =>
        n.level === 'SKIPPED' ||
        n.code.includes('SKIPPED') ||
        n.code.startsWith('MISSING_'),
    ).length;

    return {
      totalBadRows,
      affectedTablesCount: affectedTables.size,
      errorRows,
      warningRows,
      columnsSkipped,
    };
  }, [data.notices, groups]);

  const filteredAndSortedGroups = useMemo(() => {
    const needle = searchQuery.trim().toLowerCase();
    const filtered = groups.filter((group) => {
      if (severityFilter !== 'ALL' && group.severity !== severityFilter) {
        return false;
      }
      if (ruleFilter !== 'ALL' && group.summary.ruleId !== ruleFilter) {
        return false;
      }
      if (needle.length > 0) {
        const haystack =
          `${group.summary.entity} ${group.summary.table} ${group.summary.column} ${group.summary.ruleId}`.toLowerCase();
        if (!haystack.includes(needle)) {
          return false;
        }
      }
      return true;
    });

    const sorted = [...filtered].sort((a, b) => {
      let cmp = 0;
      switch (sortField) {
        case 'severity':
          cmp = a.severity.localeCompare(b.severity);
          break;
        case 'ruleId':
          cmp = a.summary.ruleId.localeCompare(b.summary.ruleId);
          break;
        case 'entityColumn':
          cmp = `${a.summary.entity}.${a.summary.column}`.localeCompare(
            `${b.summary.entity}.${b.summary.column}`,
          );
          break;
        case 'totalBadRows':
          cmp = a.summary.totalBadRows - b.summary.totalBadRows;
          break;
        case 'sampledRows':
          cmp = a.summary.sampledRows - b.summary.sampledRows;
          break;
      }
      if (cmp === 0) {
        cmp = a.key.localeCompare(b.key);
      }
      return sortDirection === 'asc' ? cmp : -cmp;
    });

    return sorted;
  }, [groups, ruleFilter, searchQuery, severityFilter, sortDirection, sortField]);

  function toggleSort(field: SortField): void {
    if (sortField === field) {
      setSortDirection((prev) => (prev === 'asc' ? 'desc' : 'asc'));
    } else {
      setSortField(field);
      setSortDirection(field === 'totalBadRows' || field === 'sampledRows' ? 'desc' : 'asc');
    }
  }

  function ariaSortFor(field: SortField): 'ascending' | 'descending' | 'none' {
    if (sortField !== field) {
      return 'none';
    }
    return sortDirection === 'asc' ? 'ascending' : 'descending';
  }

  function toggleRow(key: string): void {
    setExpandedKeys((prev) => ({ ...prev, [key]: !prev[key] }));
  }

  function handleCopy(id: string, value: string): void {
    copyText(value);
    setCopiedId(id);
  }

  function toggleTheme(): void {
    setThemePref((prev) => {
      if (prev === 'dark') {
        return 'light';
      }
      if (prev === 'light') {
        return 'dark';
      }
      return isDark ? 'light' : 'dark';
    });
  }

  return (
    <div className="rg-page">
      <header className="rg-header">
        <div>
          <h1 className="rg-title">rowguard-jpa Scan Report</h1>
          <p className="rg-meta-line">
            <span>Version: {data.meta.toolVersion}</span>
            <span>Scan time: {data.meta.startedAt}</span>
            <span>
              Database: {data.meta.databaseProduct} {data.meta.databaseVersion}
            </span>
            <span>Schema: {data.meta.schema}</span>
            <span>Duration: {data.meta.durationMs} ms</span>
            {data.meta.valuesRedacted && <span className="rg-badge rg-badge-ok">Values Redacted</span>}
          </p>
        </div>
        <button
          type="button"
          className="rg-btn"
          onClick={toggleTheme}
          aria-pressed={isDark}
        >
          {isDark ? 'Switch to light mode' : 'Switch to dark mode'}
        </button>
      </header>

      <div className="rg-banner" role="note">
        This report may contain production data. Treat it as sensitive.
      </div>

      <section className="rg-cards" aria-label="Scan summary">
        <div className="rg-card">
          <div className="rg-card-label">Total bad rows</div>
          <div className="rg-card-value">{stats.totalBadRows}</div>
        </div>
        <div className="rg-card">
          <div className="rg-card-label">Affected tables</div>
          <div className="rg-card-value">{stats.affectedTablesCount}</div>
        </div>
        <div className="rg-card">
          <div className="rg-card-label">Errors vs warnings</div>
          <div className="rg-card-value">
            {stats.errorRows} / {stats.warningRows}
          </div>
          <div className="rg-card-sub">errors / warnings</div>
        </div>
        <div className="rg-card">
          <div className="rg-card-label">Entities scanned</div>
          <div className="rg-card-value">{data.meta.entitiesScanned}</div>
          <div className="rg-card-sub">{data.meta.columnsScanned} columns</div>
        </div>
        <div className="rg-card">
          <div className="rg-card-label">Columns skipped</div>
          <div className="rg-card-value">{stats.columnsSkipped}</div>
        </div>
      </section>

      <div className="rg-tabs" role="tablist" aria-label="Report sections">
        <button
          type="button"
          role="tab"
          id="tab-findings"
          aria-selected={activeTab === 'findings'}
          aria-controls="panel-findings"
          className="rg-tab"
          onClick={() => setActiveTab('findings')}
        >
          Findings ({groups.length})
        </button>
        <button
          type="button"
          role="tab"
          id="tab-notices"
          aria-selected={activeTab === 'notices'}
          aria-controls="panel-notices"
          className="rg-tab"
          onClick={() => setActiveTab('notices')}
        >
          Notices ({data.notices.length})
        </button>
      </div>

      {activeTab === 'findings' && (
        <section id="panel-findings" role="tabpanel" aria-labelledby="tab-findings">
          {groups.length === 0 ? (
            <div className="rg-empty">
              <span className="rg-badge rg-badge-ok">PASS</span>
              <h2>No bad rows found</h2>
              <p>
                Scanned {data.meta.entitiesScanned} entities ({data.meta.columnsScanned} columns) in
                schema <span className="rg-mono">{data.meta.schema}</span> with zero rule violations.
              </p>
            </div>
          ) : (
            <>
              <div className="rg-filters" aria-label="Finding filters">
                <label className="rg-field">
                  Severity
                  <select
                    className="rg-select"
                    aria-label="Filter by severity"
                    value={severityFilter}
                    onChange={(e) => setSeverityFilter(e.target.value as 'ALL' | Severity)}
                  >
                    <option value="ALL">All severities</option>
                    <option value="ERROR">ERROR</option>
                    <option value="WARNING">WARNING</option>
                  </select>
                </label>
                <label className="rg-field">
                  Rule
                  <select
                    className="rg-select"
                    aria-label="Filter by rule"
                    value={ruleFilter}
                    onChange={(e) => setRuleFilter(e.target.value)}
                  >
                    <option value="ALL">All rules</option>
                    {distinctRules.map((rule) => (
                      <option key={rule} value={rule}>
                        {rule}
                      </option>
                    ))}
                  </select>
                </label>
                <label className="rg-field">
                  Search entity or table
                  <input
                    type="search"
                    className="rg-input"
                    placeholder="Filter by entity, table, or column..."
                    value={searchQuery}
                    onChange={(e) => setSearchQuery(e.target.value)}
                  />
                </label>
              </div>

              <div className="rg-table-wrap">
                <table className="rg-table">
                  <thead>
                    <tr>
                      <th scope="col" aria-sort={ariaSortFor('severity')}>
                        <button
                          type="button"
                          className="rg-sort-btn"
                          onClick={() => toggleSort('severity')}
                        >
                          Severity
                        </button>
                      </th>
                      <th scope="col" aria-sort={ariaSortFor('ruleId')}>
                        <button
                          type="button"
                          className="rg-sort-btn"
                          onClick={() => toggleSort('ruleId')}
                        >
                          Rule
                        </button>
                      </th>
                      <th scope="col" aria-sort={ariaSortFor('entityColumn')}>
                        <button
                          type="button"
                          className="rg-sort-btn"
                          onClick={() => toggleSort('entityColumn')}
                        >
                          Entity.column
                        </button>
                      </th>
                      <th scope="col" aria-sort={ariaSortFor('totalBadRows')}>
                        <button
                          type="button"
                          className="rg-sort-btn"
                          onClick={() => toggleSort('totalBadRows')}
                        >
                          Bad rows
                        </button>
                      </th>
                      <th scope="col" aria-sort={ariaSortFor('sampledRows')}>
                        <button
                          type="button"
                          className="rg-sort-btn"
                          onClick={() => toggleSort('sampledRows')}
                        >
                          Sampled
                        </button>
                      </th>
                      <th scope="col">Hint</th>
                    </tr>
                  </thead>
                  <tbody>
                    {filteredAndSortedGroups.length === 0 ? (
                      <tr>
                        <td colSpan={6}>No findings match the current filters.</td>
                      </tr>
                    ) : (
                      filteredAndSortedGroups.map((group) => {
                        const expanded = Boolean(expandedKeys[group.key]);
                        const targetLabel = `${group.summary.entity}.${group.summary.column}`;
                        return (
                          <GroupRows
                            key={group.key}
                            group={group}
                            targetLabel={targetLabel}
                            expanded={expanded}
                            copiedId={copiedId}
                            onToggle={() => toggleRow(group.key)}
                            onCopy={handleCopy}
                          />
                        );
                      })
                    )}
                  </tbody>
                </table>
              </div>
            </>
          )}
        </section>
      )}

      {activeTab === 'notices' && (
        <section id="panel-notices" role="tabpanel" aria-labelledby="tab-notices">
          {data.notices.length === 0 ? (
            <div className="rg-empty">
              <h2>No notices recorded</h2>
              <p>All mapped entities and columns were scanned without skips or warnings.</p>
            </div>
          ) : (
            <div className="rg-table-wrap">
              <table className="rg-table">
                <thead>
                  <tr>
                    <th scope="col">Level</th>
                    <th scope="col">Entity</th>
                    <th scope="col">Code</th>
                    <th scope="col">Message</th>
                  </tr>
                </thead>
                <tbody>
                  {data.notices.map((notice, index) => (
                    <tr key={`${notice.code}-${notice.entity}-${index}`}>
                      <td>
                        <span className="rg-badge rg-badge-warning">{notice.level}</span>
                      </td>
                      <td>{notice.entity}</td>
                      <td className="rg-mono">{notice.code}</td>
                      <td>{notice.message}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      )}
    </div>
  );
}

interface GroupRowsProps {
  group: ColumnGroup;
  targetLabel: string;
  expanded: boolean;
  copiedId: string | null;
  onToggle: () => void;
  onCopy: (id: string, value: string) => void;
}

function GroupRows({
  group,
  targetLabel,
  expanded,
  copiedId,
  onToggle,
  onCopy,
}: GroupRowsProps) {
  const sqlCopyId = `sql:${group.key}`;
  return (
    <>
      <tr>
        <td>
          <span
            className={`rg-badge ${group.severity === 'ERROR' ? 'rg-badge-error' : 'rg-badge-warning'}`}
          >
            {group.severity}
          </span>
        </td>
        <td className="rg-mono">{group.summary.ruleId}</td>
        <td>
          <button
            type="button"
            className="rg-expand-btn"
            aria-expanded={expanded}
            aria-label={`${expanded ? 'Collapse' : 'Expand'} ${targetLabel} (${group.summary.ruleId})`}
            onClick={onToggle}
          >
            {expanded ? 'Hide' : 'Inspect'}
          </button>
          <span className="rg-mono">{targetLabel}</span>
          <div className="rg-card-sub">table: {group.summary.table}</div>
        </td>
        <td>{group.summary.totalBadRows}</td>
        <td>{group.summary.sampledRows}</td>
        <td>{group.hint}</td>
      </tr>
      {expanded && (
        <tr className="rg-detail-row">
          <td colSpan={6}>
            <div className="rg-detail-box">
              {group.suggestedSql && (
                <div className="rg-sql-panel">
                  <div className="rg-sql-header">
                    <span className="rg-sql-warning">
                      Review before running — rowguard-jpa never executes SQL
                    </span>
                    <button
                      type="button"
                      className="rg-btn"
                      onClick={() => onCopy(sqlCopyId, group.suggestedSql)}
                    >
                      {copiedId === sqlCopyId ? 'Copied SQL' : 'Copy SQL'}
                    </button>
                  </div>
                  <pre className="rg-code">
                    <code>{group.suggestedSql}</code>
                  </pre>
                </div>
              )}

              <div className="rg-sample-list" aria-label={`Sampled rows for ${targetLabel}`}>
                {group.samples.map((finding, index) => {
                  const rowIdText = formatRowId(finding.rowId);
                  const rowCopyId = `row:${group.key}:${index}`;
                  return (
                    <div key={rowCopyId} className="rg-sample-item">
                      <div className="rg-sample-top">
                        <div>
                          <strong>Row ID: </strong>
                          <span className="rg-mono">{rowIdText}</span>
                        </div>
                        <button
                          type="button"
                          className="rg-btn"
                          onClick={() => onCopy(rowCopyId, rowIdText)}
                        >
                          {copiedId === rowCopyId ? 'Copied row id' : 'Copy row id'}
                        </button>
                      </div>
                      <div>
                        <strong>Observed value: </strong>
                        <span className="rg-mono">
                          {finding.observedValue === null ? 'NULL' : finding.observedValue}
                        </span>
                      </div>
                      <div>{finding.message}</div>
                    </div>
                  );
                })}
              </div>
            </div>
          </td>
        </tr>
      )}
    </>
  );
}

export default App;
