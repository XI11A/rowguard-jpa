import { z } from 'zod';
import type { ScanResult } from './types';

export const SeveritySchema = z.enum(['ERROR', 'WARNING']);

export const MetaSchema = z.object({
  toolVersion: z.string().min(1),
  startedAt: z.iso.datetime(),
  finishedAt: z.iso.datetime(),
  durationMs: z.number().int().nonnegative(),
  databaseProduct: z.string().min(1),
  databaseVersion: z.string().min(1),
  schema: z.string().min(1),
  entitiesScanned: z.number().int().nonnegative(),
  columnsScanned: z.number().int().nonnegative(),
  rulesEnabled: z.array(z.string()),
  valuesRedacted: z.boolean(),
});

export const ColumnSummarySchema = z.object({
  entity: z.string(),
  table: z.string(),
  column: z.string(),
  ruleId: z.string(),
  totalBadRows: z.number().int().nonnegative(),
  sampledRows: z.number().int().nonnegative(),
});

export const FindingSchema = z.object({
  ruleId: z.string(),
  severity: SeveritySchema,
  entity: z.string(),
  schema: z.string(),
  table: z.string(),
  column: z.string(),
  attribute: z.string(),
  rowId: z.record(z.string(), z.unknown()),
  observedValue: z.string().nullable(),
  message: z.string(),
  suggestedSql: z.string(),
  hint: z.string(),
});

export const NoticeSchema = z.object({
  level: z.string(),
  entity: z.string(),
  code: z.string(),
  message: z.string(),
});

export const ScanResultSchema: z.ZodType<ScanResult> = z.object({
  meta: MetaSchema,
  summaries: z.array(ColumnSummarySchema),
  findings: z.array(FindingSchema),
  notices: z.array(NoticeSchema),
});
