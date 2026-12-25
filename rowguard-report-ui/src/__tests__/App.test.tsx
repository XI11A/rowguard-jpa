import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it } from 'vitest';
import { App } from '../App';
import type { ScanResult } from '../types';

const sampleData: ScanResult = {
  meta: {
    toolVersion: '0.1.0-SNAPSHOT',
    startedAt: '2026-12-22T10:00:00Z',
    finishedAt: '2026-12-22T10:00:02Z',
    durationMs: 2000,
    databaseProduct: 'PostgreSQL',
    databaseVersion: '16.6',
    schema: 'public',
    entitiesScanned: 3,
    columnsScanned: 15,
    rulesEnabled: ['RG001', 'RG003', 'RG005'],
    valuesRedacted: false,
  },
  summaries: [
    {
      entity: 'demo.hr.Employee',
      table: 'employees',
      column: 'status',
      ruleId: 'RG001',
      totalBadRows: 4,
      sampledRows: 1,
    },
    {
      entity: 'demo.hr.Employee',
      table: 'employees',
      column: 'bio',
      ruleId: 'RG005',
      totalBadRows: 2,
      sampledRows: 1,
    },
  ],
  findings: [
    {
      ruleId: 'RG001',
      severity: 'ERROR',
      entity: 'demo.hr.Employee',
      schema: 'public',
      table: 'employees',
      column: 'status',
      attribute: 'status',
      rowId: { id: 10 },
      observedValue: 'ON_SABBATICAL',
      message: "Value 'ON_SABBATICAL' is not a valid EmploymentStatus",
      suggestedSql: 'UPDATE "public"."employees" SET "status" = \'ACTIVE\' WHERE "id" = 10;',
      hint: 'Update invalid enum string values.',
    },
    {
      ruleId: 'RG005',
      severity: 'WARNING',
      entity: 'demo.hr.Employee',
      schema: 'public',
      table: 'employees',
      column: 'bio',
      attribute: 'bio',
      rowId: { id: 25 },
      observedValue: 'Long bio preview',
      message: 'Exceeds mapped length 200',
      suggestedSql: 'ALTER TABLE "public"."employees" ALTER COLUMN "bio" TYPE varchar(500);',
      hint: 'Increase @Column(length = ...) or trim values.',
    },
  ],
  notices: [
    {
      level: 'SKIPPED',
      entity: 'demo.hr.Employee',
      code: 'CUSTOM_CONVERTER',
      message: 'Skipped column secret because it uses a custom AttributeConverter.',
    },
  ],
};

describe('App report UI', () => {
  it('renders sensitivity banner, summary cards, filters, sortable table, and expandable rows', async () => {
    const user = userEvent.setup();
    render(<App data={sampleData} />);

    expect(
      screen.getByText('This report may contain production data. Treat it as sensitive.'),
    ).toBeInTheDocument();

    const cards = screen.getByLabelText('Scan summary');
    expect(within(cards).getByText('6')).toBeInTheDocument();
    expect(within(cards).getByText('4 / 2')).toBeInTheDocument();

    expect(screen.getByText('demo.hr.Employee.status')).toBeInTheDocument();
    expect(screen.getByText('demo.hr.Employee.bio')).toBeInTheDocument();

    await user.selectOptions(screen.getByLabelText('Filter by severity'), 'ERROR');
    expect(screen.getByText('demo.hr.Employee.status')).toBeInTheDocument();
    expect(screen.queryByText('demo.hr.Employee.bio')).not.toBeInTheDocument();

    await user.selectOptions(screen.getByLabelText('Filter by severity'), 'ALL');
    const searchInput = screen.getByPlaceholderText(/Filter by entity/i);
    await user.type(searchInput, 'bio');
    expect(screen.queryByText('demo.hr.Employee.status')).not.toBeInTheDocument();
    expect(screen.getByText('demo.hr.Employee.bio')).toBeInTheDocument();
    await user.clear(searchInput);

    const expandButton = screen.getByRole('button', {
      name: /Expand demo\.hr\.Employee\.status/i,
    });
    expect(expandButton).toHaveAttribute('aria-expanded', 'false');
    expandButton.focus();
    await user.keyboard('{Enter}');
    expect(expandButton).toHaveAttribute('aria-expanded', 'true');
    expect(screen.getByText('ON_SABBATICAL')).toBeInTheDocument();
    expect(
      screen.getByText('Review before running — rowguard-jpa never executes SQL'),
    ).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Copy row id' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Copy SQL' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Bad rows' }));
    expect(screen.getByText('Bad rows').closest('th')).toHaveAttribute('aria-sort', 'descending');
  });

  it('switches to Notices tab and toggles dark mode', async () => {
    const user = userEvent.setup();
    render(<App data={sampleData} />);

    await user.click(screen.getByRole('tab', { name: /Notices \(1\)/i }));
    expect(screen.getByText('CUSTOM_CONVERTER')).toBeInTheDocument();

    const themeBtn = screen.getByRole('button', { name: /Switch to dark mode/i });
    await user.click(themeBtn);
    expect(document.documentElement).toHaveAttribute('data-theme', 'dark');
  });

  it('renders friendly empty state when zero findings exist', () => {
    const emptyData: ScanResult = {
      ...sampleData,
      summaries: [],
      findings: [],
      notices: [],
    };
    render(<App data={emptyData} />);

    expect(screen.getByText('No bad rows found')).toBeInTheDocument();
    expect(screen.getByText('PASS')).toBeInTheDocument();
  });
});
