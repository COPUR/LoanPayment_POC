# Repository Hygiene & Secrets Baseline (`ELMS-74` / `LP-REPO`)

- **Repository**: `COPUR/LoanPayment_POC` (`main @ f67a066`)
- **Governance Basis**: `ADR-029` + **`ADR-029 Amendment 1`** (2026-12-23, Gate A: continue in existing `COPUR/LoanPayment_POC`, preserve git history, keep repository active, apply evaluation-only `LICENSE`)
- **License**: Root [`LICENSE`](../LICENSE) — **Evaluation Only — All Rights Reserved**

## 1. Full-History Secrets Scan & Manual Audit

- **Tool**: `gitleaks detect --source=. --log-opts="--all" --no-banner --redact`
- **Scope**: Full git history (`37 commits`, `~1.41 MB`, all branches: `main`, `archive/orange-poc-local-20261203`, `chore/kai-33-untrack-idea-gitignore`, `feat/orange-poc-local-work-clean`)
- **Result**: **0 leaked secrets** (`FINDINGS_COUNT=0`). No history rewrite required.
- **Manual Dev-Placeholder Inventory** (non-production defaults tracked for removal/externalization under **`ELMS-80`** `LP-SEC` & **`ELMS-81`** `LP-12F-CFG`):
  - `Loan-Payment-Service/src/main/java/com/alico/loanpaymentservice/security/SecurityConfig.java:119`: default JWT secret literal fallback
  - `Bank-Wide-Services/src/main/resources/application.yml:41,68` & `OidcProperties.java:19`: default OIDC signing key and dev password literal
  - `Gateway/src/main/resources/application.yml:76`: placeholder `JWT_SECRET` default string

## 2. Open PR #4 Assessment (`feat/orange-poc-local-work-clean` @ `d528b59`)

- **Decision**: PR #4 is **not merged as-is** (`ADR-029 Amendment 1`).
- **Reusable Patterns (via cards)**: Hexagonal port/adapter separation and exception handler structure in `Bank-Wide-Services` are referenced as design input under `ELMS-77` (`LP-BIAN`) and `ELMS-76` (`LP-P0-FIX`), while PR #4's parallel `LoanManagementSystem/` scaffold and `hex_codegen.py` remain excluded.

## 3. Approved Hygiene Removal Baseline (Deferred to `ELMS-93` / `LP-HYG`)

Per Gate A and `ADR-029 Amendment 1`, **no files are deleted in `ELMS-74`**. Only the following owner-named items are queued for removal in normal PRs under **`ELMS-93`**:

1. `logs/*.log`
2. `Orange_POC.iml`
3. `orange-umbrealla/`
4. `inFlightMongoDBConnectivityActionPlan.md`
5. `deploy-helm.sh`
6. Unused MongoDB configuration
7. Legacy unversioned controllers
