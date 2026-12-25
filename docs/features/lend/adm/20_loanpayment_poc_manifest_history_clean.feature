@lend @adm @mvp @p0 @regression @UC-ELMS-04 @ELMS-128
Feature: LoanPayment_POC Fix Area B/D regression manifest registration and clean git history
  As the lending product owner
  I want Fix Area B and Fix Area D locked tests registered in the cumulative regression manifest and PR #28 replaced with a clean single-commit branch free of historical secret findings
  So that ci/security (gitleaks) and cumulative regression gates pass without suppressions or history rewrites

  Scenario: Clean Fix Area D branch has zero gitleaks findings and registers Elms112FixAreaDLockedTest
    Given Fix Area D changes are applied from main in a single clean commit
    When gitleaks scans the branch history and regression/LP-elms84.manifest is verified
    Then zero secret leaks are detected
    And Elms112FixAreaDLockedTest is registered in regression/LP-elms84.manifest
