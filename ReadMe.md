# Orange LoanPayment POC

A proof‐of‐concept (PoC) microservice architecture for a **Loan and Payment** system, built around **Spring Boot**, **Spring Cloud Gateway**, **Bank‐Wide Services**, and separate domain microservices (Loan, Payment, etc.). This repository demonstrates how a banking platform might split responsibilities across multiple modules with each domain having its own bounded context, database, and business logic.

---

## Table of Contents

1. [Overview](#overview)  
2. [High-Level Architecture](#high-level-architecture)  
3. [Repository Structure](#repository-structure)  
4. [Key Components](#key-components)  
   - [Gateway](#gateway)  
   - [Bank-Wide Services](#bank-wide-services)  
   - [Loan Service](#loan-service)  
   - [Loan-Payment Service](#loan-payment-service)  
   - [General Transaction Services](#general-transaction-services)  
5. [Scripts & Deployment](#scripts--deployment)  
   - [Local Docker Compose](#local-docker-compose)  
   - [Running Microservices Scripts](#running-microservices-scripts)  
   - [Helm / K8s Deployment](#helm--k8s-deployment)  
6. [Development Environment](#development-environment)  
7. [References & Future Steps](#references--future-steps)

---

## Overview

This PoC aims to showcase:

- **Microservice Separation**: Splitting banking logic into domain‐focused modules (Loan, Payment, etc.) plus a Gateway for cross‐cutting concerns.  
- **Token Management & Security**: The Gateway can handle authentication, authorization, and auditing (AAA).  
- **Bank‐Wide Common Services**: Central authentication, user management, device management, etc.  
- **Loan & Payment Domain**: Handling loan agreements, executions, partial payments, bonus/penalty logic, etc.  
- **Event/Transaction Logic**: Potential general transactions service for publish/subscribe messaging or orchestrations.  
//To-be
It’s structured around **Spring Boot** microservices, each with its own database (H2 or any RDBMS) or domain model, all combined via Docker Compose and a potential **Kubernetes** or **Helm** setup.

---

## High-Level Architecture

Below is a simplified diagram of the relationships:
+—————————––+        +——————————+
| Gateway                      |        | Bank-Wide Services          |
|  Auth, Authz, Audit          |        |  - AuthController           |
|  Token Management            |        |  - Device Mgmt, etc.        |
+———––+––––––––+        +–––––––+–––––––+
|                                         |
v                                         v
+––––––––––+                      +———————+
| Loan Service       | <––> (Credit) ––>|  Loan DB / H2      |
|   - Loan API       |                      |  (RDBMS)           |
+––––––––––+                      +———————+
|
+— LoanPayment Service — (Publish Payment) —> Payment or
|         (Special cross-domain logic: bonus/penalty)
|
+—————––+                +–––––––––––+
| Payment Service   |                | Account Service      |
|   - Payment API   |                |   - Account API      |
+———+———+                +———+————+
|
v
+———–+  (Payment DB)


- **Gateway**: Single entry point, routes requests to the correct domain (Loan, Payment, or Bank‐Wide Services).  
- **Bank-Wide Services**: Provides user/device management, authentication endpoints, etc.  
- **Loan Service**: Owns loan agreements, installments, redistributions, etc.  
- **Loan-Payment Service**: Specialized cross‐domain logic combining loan execution with payment arrangement logic (bonus/penalty, partial installments, etc.).  
- **General Transaction** or **Eventing**: Possibly publishes or listens to domain events.

---

## Repository Structure


**Key Folders**:

1. **Gateway**: Houses the **OrangeHubGateway** project (Spring Cloud Gateway + Eureka server/client).  
2. **Bank-Wide-Services**: Common microservice for auth, user profile, device mgmt, etc.  
3. **Loan-Service**: Microservice for the credit domain, with endpoints `/loan`, internal DB for `LoanAgreement`, `LoanExecution`, etc.  
4. **Loan-Payment-Service**: Specialized microservice bridging Loan + Payment logic, handling partial/bonus/penalty flows.  
5. **General-Transaction-Services**: Potentially for asynchronous events or transaction orchestrations.

---

## Key Components

### Gateway

- **Role**:  
  1. Routes external requests to the correct microservice.  
  2. Handles token management (JWT), authentication/authorization checks if configured.  
  3. Potentially registers or fetches from **Eureka** for service discovery.  

- **Tech**: Spring Cloud Gateway, optional Eureka, custom filters (e.g., QuotaCheckFilter, KillSwitchFilter).

### Bank-Wide Services

- **Role**:  
  1. **AuthController**: Issues tokens, registers users, handles killSwitch or global token revocation if needed.  
  2. **Device Mgmt**: Manage user’s devices or party data.  
  3. Possibly includes role/permission management, user directory, or aggregator for user data in the entire bank context.

- **Tech**: Spring Boot, likely an RDBMS (H2, Postgres) for user or device info.

### Loan Service

- **Role**:  
  - Creates or retrieves `LoanAgreement`.  
  - Manages `LoanExecution` (status, disbursement date, installments).  
  - Stores data in `credit.PostgreSQL` or H2 for local dev.  
  - Endpoints: `/loan` (initiate), `/loan/{id}` (fetch, check distribution, etc.).

- **Tech**: Spring Boot JPA, separate DB, possibly concurrency checks with version fields.

### Loan-Payment Service

- **Role**:  
  - Cross‐domain logic that merges “loan” info with “payment” scheduling or arrangement.  
  - Bonus/penalty logic for early or late installments.  
  - Possibly publishes events to **GeneralTransactions** or Payment if needed.

- **Endpoints**:  
  - `/payment/loan/arrangement` to create new arrangement for a specific loan.  
  - `/payment/loan/submit-payment` applying discount/penalty logic.

### General Transaction Services

- **Optional** microservice to handle system events (“PaymentCreated”, “LoanRedistributed”), queues or transaction logs, orchestrations.  
- Could store events in a NoSQL or Postgres, or publish to a broker (Kafka, RabbitMQ, etc.).

---

## Scripts & Deployment

### Local Docker Compose

The root `docker-compose.yml` can orchestrate:

1. **Gateway**  
2. **Bank-Wide Services**  
3. **Loan-Service**  
4. **Loan-Payment-Service**  
5. Possibly Payment or Account service if included.  

**Usage**:

```bash
docker-compose up --build
