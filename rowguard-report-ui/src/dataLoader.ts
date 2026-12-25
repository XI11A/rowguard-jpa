import { ScanResultSchema } from './schema';
import type { ScanResult } from './types';

export function parseScanResult(raw: unknown): ScanResult {
  return ScanResultSchema.parse(raw);
}

export async function loadReportData(): Promise<ScanResult> {
  if (import.meta.env.DEV) {
    const params = new URLSearchParams(window.location.search);
    if (params.has('demo')) {
      const fixture = await import('../fixtures/demo-result.json');
      return parseScanResult(fixture.default);
    }
  }

  const dataEl = document.getElementById('rowguard-data');
  if (!dataEl || !dataEl.textContent) {
    throw new Error('Missing embedded #rowguard-data JSON payload.');
  }
  const parsed: unknown = JSON.parse(dataEl.textContent);
  return parseScanResult(parsed);
}
