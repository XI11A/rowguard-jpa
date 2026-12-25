import fs from 'node:fs';
import path from 'node:path';
import { describe, expect, it } from 'vitest';
import { ScanResultSchema } from '../schema';

describe('Java <-> UI JSON contract', () => {
  it('parses the golden Java integration test output docs/assets/sample-result.json', () => {
    const samplePath = path.resolve(process.cwd(), '../docs/assets/sample-result.json');
    const raw = JSON.parse(fs.readFileSync(samplePath, 'utf-8')) as unknown;

    const parsed = ScanResultSchema.parse(raw);

    expect(parsed.meta.entitiesScanned).toBe(3);
    expect(parsed.summaries).toHaveLength(6);
    expect(parsed.summaries.reduce((acc, s) => acc + s.totalBadRows, 0)).toBe(18);
    expect(parsed.findings).toHaveLength(18);
  });

  it('parses fixtures/demo-result.json used by ?demo mode', () => {
    const fixturePath = path.resolve(process.cwd(), 'fixtures/demo-result.json');
    const raw = JSON.parse(fs.readFileSync(fixturePath, 'utf-8')) as unknown;

    const parsed = ScanResultSchema.parse(raw);
    expect(parsed.meta.schema).toBe('public');
    expect(parsed.findings).toHaveLength(18);
  });

  it('rejects drift in required ScanResult fields', () => {
    const malformed = { meta: { schema: 'public' }, summaries: [] };
    expect(ScanResultSchema.safeParse(malformed).success).toBe(false);
  });
});
