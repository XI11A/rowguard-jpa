---
name: New rule proposal
about: Propose a new data-vs-JPA-mapping check rule
labels: rule-proposal
---

## Rule idea
- Proposed ID / Title:
- Severity (`ERROR` or `WARNING`):

## What breaks at runtime?
Exact Hibernate exception or failure mode when loading the bad row.

## SQL pushdown predicate
How can PostgreSQL count and sample bad rows with bind parameters and no full-table load?

## False-positive boundaries
When should this rule skip a column cleanly?
