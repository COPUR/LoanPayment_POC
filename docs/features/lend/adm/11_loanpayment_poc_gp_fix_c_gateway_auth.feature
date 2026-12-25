@UC-ELMS-04 @ELMS-FS-GP-01 @ELMS-F-GP-04 @ELMS-111 @mvp-1
Feature: LoanPayment_POC Fix Area C — Bounded Outbound HTTP Connect & Read Timeouts (ELMS-111)
  As a Platform Reliability and Banking Architecture team
  I want explicit, externalized 12-Factor connect and read timeouts on Payment-Execution-Service RestDomainPorts and Gateway WebClient beans
  So that slow or stalled downstream dependencies never exhaust worker threads or connection pools

  # WorkflowIdPattern: /lend/loanpayment-poc-gp/golden-principles-conformance/mvp-1/lp-gp-fix-c-auth/v01/fix-http-timeouts

  Background:
    Given the ELMS-108 audit scorecard recorded [CRITICAL][GP-22] missing HTTP connect/read timeouts in RestDomainPorts, JWTAuthServiceClient, and WebClientConfig
    And the locked test Elms111FixAreaCLockedTest is committed read-only (chmod 444) before any production changes

  Scenario: Payment-Execution-Service RestDomainPorts configures explicit connect and read timeouts
    When RestDomainPorts builds its RestClient instances
    Then it attaches a ClientHttpRequestFactory with bounded externalized connect and read timeouts

  Scenario: Gateway JWTAuthServiceClient and WebClientConfig configure explicit Reactor Netty timeouts
    When Gateway constructs WebClient instances
    Then both JWTAuthServiceClient and WebClientConfig configure ChannelOption.CONNECT_TIMEOUT_MILLIS and responseTimeout from externalized properties
