export type Severity = 'ERROR' | 'WARNING';

export interface Meta {
  toolVersion: string;
  startedAt: string;
  finishedAt: string;
  durationMs: number;
  databaseProduct: string;
  databaseVersion: string;
  schema: string;
  entitiesScanned: number;
  columnsScanned: number;
  rulesEnabled: string[];
  valuesRedacted: boolean;
}

export interface ColumnSummary {
  entity: string;
  table: string;
  column: string;
  ruleId: string;
  totalBadRows: number;
  sampledRows: number;
}

export interface Finding {
  ruleId: string;
  severity: Severity;
  entity: string;
  schema: string;
  table: string;
  column: string;
  attribute: string;
  rowId: Record<string, unknown>;
  observedValue: string | null;
  message: string;
  suggestedSql: string;
  hint: string;
}

export interface Notice {
  level: string;
  entity: string;
  code: string;
  message: string;
}

export interface ScanResult {
  meta: Meta;
  summaries: ColumnSummary[];
  findings: Finding[];
  notices: Notice[];
}
