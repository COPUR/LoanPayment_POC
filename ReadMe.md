# Orange_LoanPayment_POC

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
