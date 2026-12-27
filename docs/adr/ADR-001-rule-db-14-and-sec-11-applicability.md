# ADR-001: RULE-DB-14 and RULE-SEC-11 Applicability for LoanPayment_POC

## Status
Accepted (ELMS-133 — Golden Principles Additions rollout)

## Context
`LoanPayment_POC` operates as a single-tenant retail lending and payment execution reference implementation. Under Golden Principles v4.0 additions (`RULE-DB-14` and `RULE-SEC-11`):
- Multi-tenant deployments MUST separate DDL migration owner roles and DML runtime roles with `NOSUPERUSER` and `NOBYPASSRLS`, and enforce `ENABLE ROW LEVEL SECURITY` and `FORCE ROW LEVEL SECURITY` with fail-closed `NULLIF(current_setting('app.current_tenant', true), '')::uuid` policies.
- `RULE-SEC-11` requires fail-closed tenant resolution and rejecting unsolicited `X-Tenant-Id` headers with HTTP `403`.

## Decision
1. **Single-Tenant Scope**: `LoanPayment_POC` is single-tenant; PostgreSQL runtime roles are nonetheless provisioned with `NOSUPERUSER` and `NOBYPASSRLS` so any future tenant-scoped tables immediately inherit `FORCE ROW LEVEL SECURITY` without privilege bypass.
2. **Gateway Guard**: Unsolicited `X-Tenant-Id` headers without verified membership are rejected with HTTP `403`.
3. **Connection Pooling & TLS (`RULE-DB-07` addendum)**: All 6 JPA services connect through PgBouncer (`pool_mode = transaction`, `max_prepared_statements = 100`) with `sslmode=verify-full` and `prepareThreshold=0`.
