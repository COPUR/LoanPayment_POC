@UC-ELMS-04 @ELMS-FS-GP-01 @ELMS-F-GP-07 @ELMS-114 @mvp-1
Feature: LoanPayment_POC Fix Area F — Container Hardening, Repo Hygiene & PR #13 Rebase Plan (ELMS-114)
  As a Platform Security and Release Engineering team
  I want all 7 modules to have non-root Java 25 LTS digest-pinned Dockerfiles, stale root artifacts removed, and a documented PR #13 rebase plan
  So that container workloads run least-privilege, workspace hygiene is clean, and PR #13 can be safely rebased without force-push or self-merge

  # WorkflowIdPattern: /lend/loanpayment-poc-gp/golden-principles-conformance/mvp-1/lp-gp-fix-f-pr13/v01/harden-containers-and-plan-pr13

  Background:
    Given the ELMS-108 audit scorecard recorded [CRITICAL][GP-12] missing non-root USER / Dockerfiles and [STANDARD][GP-18] stale root artifacts
    And the locked test Elms114FixAreaFLockedTest is committed read-only (chmod 444) before any changes

  Scenario: All 7 modules have digest-pinned Java 25 LTS non-root Dockerfiles
    When inspecting Dockerfile in all 7 LoanPayment_POC modules
    Then every Dockerfile uses eclipse-temurin:25.0.5.1_2-jre-alpine-3.24@sha256: and defines a non-root USER

  Scenario: Stale root artifacts are removed and PR #13 rebase plan is documented
    When inspecting the repository root and docs/audit/ELMS-114-PR13-REBASE-PLAN.md
    Then Orange_POC.iml, .gitpod.yml, and inFlightMongoDBConnectivityActionPlan.md are absent
    And docs/audit/ELMS-114-PR13-REBASE-PLAN.md records Fix Area D/F overlap files while leaving PR #13 untouched
