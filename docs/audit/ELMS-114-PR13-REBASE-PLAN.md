# ELMS-114 — PR #13 Conflict Assessment & Rebase Plan (Fix Area F)

- **Card**: `ELMS-114` (Dispatch 7 — Fix Area F)
- **Repository**: `COPUR/LoanPayment_POC` | **Baseline `main`**: `1944d9d`
- **PR #13**: `feat/elms-80-security-hardening` (`9574127`, 28 files) — **left untouched** (no force-push, no self-merge).

## Overlap Matrix: PR #13 (`9574127`) vs Fix Areas A..F

| File | PR #13 (`9574127`) | Fix Area Overlap | Resolution Strategy |
| --- | --- | --- | --- |
| `Gateway/src/main/java/com/alico/gateway/auth/JwtTokenService.java` | Hardens secret fallback (+3/-1) | **Fix Area D** (`ELMS-112`, PR #28): adds `aud`/`iss` enforcement | Merge PR #13 first (or Fix Area D first), then rebase the other keeping both secret hardening and `aud`/`iss` verification. |
| `Gateway/src/main/resources/application.yml` | Security config (+5/-1) | **Fix Area D** (`ELMS-112`, PR #28): tightens CORS origins & headers | Rebase cleanly; merge both YAML hunks (distinct keys). |
| `Bank-Wide-Services/Dockerfile` | Adds non-root `USER` (+2/-0) | **Fix Area F** (`ELMS-114`): adds non-root `USER app` | Keep single non-root `USER app` directive; resolve identical hunk during rebase. |
| `Gateway/Dockerfile` | Adds non-root `USER` (+3/-0) | **Fix Area F** (`ELMS-114`): adds non-root `USER app` | Keep single non-root `USER app` directive. |
| `General-Transaction-Services/Dockerfile` | Adds non-root `USER` (+2/-0) | **Fix Area F** (`ELMS-114`): adds non-root `USER app` | Keep single non-root `USER app` directive. |
| `Loan-Payment-Service/Dockerfile` | Adds non-root `USER` (+2/-0) | **Fix Area F** (`ELMS-114`): adds non-root `USER app` | Keep single non-root `USER app` directive. |
| `Loan-Service/Dockerfile` | Adds non-root `USER` (+2/-0) | **Fix Area F** (`ELMS-114`): adds non-root `USER app` | Keep single non-root `USER app` directive. |
| `Current-Account-Service/src/main/resources/application.yml` | OAuth2 resource-server (+6/-0) | **Fix Area A** (`ELMS-109`, PR #26): `open-in-view: false` | Disjoint YAML sections; clean rebase. |
| `Payment-Execution-Service/src/main/resources/application.yml` | OAuth2 resource-server (+6/-0) | **Fix Area A** (`ELMS-109`, PR #26): `open-in-view: false` | Disjoint YAML sections; clean rebase. |
| `.github/badges/coverage.svg` | Updated badge | All Fix Area PRs | Regenerate via `python3 scripts/ci/generate_coverage_badge.py --minimum 0.85 --write` after each merge. |

## Recommended Merge & Rebase Order (Owned by `owner`)
1. Merge **Fix Area A** (PR #26), **Fix Area B** (PR #27), **Fix Area C** (PR #29) — minimal/zero overlap with PR #13.
2. Merge **PR #13** (`owner` review + approval; never force-push or self-merge).
3. Rebase **Fix Area D** (PR #28) and **Fix Area F** (`ELMS-114`) onto updated `main`, regenerate `.github/badges/coverage.svg`, and merge.
4. Execute **Dispatch 8** (`ELMS-115` Spring Boot 4.2.1) + **Dispatch 6** (`ELMS-113` CVE burn-down) on top of the hardened `main`.
