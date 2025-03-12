# Loan Service

## Overview

The Loan Service is a microservice responsible for managing loan agreements, loan executions, and loan payment operations. It provides APIs for creating, retrieving, updating, and managing loans within the banking platform.

## Features

- Create and manage loan agreements
- Track loan execution status and disbursements
- Support for different loan products and types
- Optimistic concurrency control for safe updates
- Event-driven architecture using Kafka and Outbox pattern
- Advanced validation with custom constraints

## Technologies

- Java 21
- Spring Boot 3.4.x
- Spring Data JPA
- H2/PostgreSQL Database
- Kafka for event streaming
- JSON Web Token (JWT) authentication

## Getting Started

### Prerequisites

- JDK 21+
- Gradle 8.11+
- Docker and Docker Compose
- Kafka

### Setup

1. Clone the repository
2. Configure application properties in `src/main/resources/application.yml`
3. Run the service:

```shell
./gradlew bootRun
```

With Docker:

```shell
docker build -t alico/loan-service:latest .
docker run -p 8081:8081 alico/loan-service:latest
```

Using Docker Compose:

```shell
docker-compose up
```

## API Documentation

The Loan Service provides a RESTful API with the following endpoints:

### API Endpoints

| Method | Path             | Description                                    |
|--------|------------------|------------------------------------------------|
| POST   | /loan            | Create a new loan                              |
| GET    | /loan/{loanId}   | Get loan details by ID                         |
| PUT    | /loan/{loanId}   | Update an existing loan                        |
| DELETE | /loan/{loanId}   | Delete a loan (if supported)                   |

## OpenAPI Specification

```yaml
openapi: 3.1.0
info:
  title: Loan Service API
  description: API for managing loans
  version: 1.0.0

servers:
  - url: http://localhost:8081

tags:
  - name: Loan

paths:
  /loan:
    post:
      tags:
        - Loan
      summary: Initiate a new loan
      security:
        - bearerAuth: []
      requestBody:
        required: true
        content:
          application/json:
            schema:
              $ref: '#/components/schemas/LoanRequest'
      responses:
        '201':
          description: Loan created
          content:
            application/json:
              schema:
                $ref: '#/components/schemas/LoanResponse'
        '400':
          description: Bad request
        '409':
          description: Duplicate or conflict
        '401':
          description: Unauthorized

  /loan/{loanId}:
    get:
      tags:
        - Loan
      summary: Fetch details of an existing loan
      security:
        - bearerAuth: []
      parameters:
        - name: loanId
          in: path
          required: true
          schema:
            type: string
          description: Loan identifier
        - name: object
          in: query
          required: false
          schema:
            type: string
            enum: [agreement, execution, redistribution, all]
            default: agreement
          description: Which sub-objects to return
      responses:
        '200':
          description: Loan details
          content:
            application/json:
              schema:
                $ref: '#/components/schemas/LoanResponse'
        '404':
          description: Loan not found
        '401':
          description: Unauthorized

    put:
      tags:
        - Loan
      summary: Update an existing loan
      security:
        - bearerAuth: []
      parameters:
        - name: loanId
          in: path
          required: true
          schema:
            type: string
        - name: If-Match
          in: header
          required: false
          schema:
            type: string
          description: Optional ETag for concurrency control
      requestBody:
        required: true
        content:
          application/json:
            schema:
              $ref: '#/components/schemas/LoanUpdateRequest'
      responses:
        '200':
          description: Loan updated
          content:
            application/json:
              schema:
                $ref: '#/components/schemas/LoanResponse'
        '400':
          description: Invalid data
        '404':
          description: Loan not found
        '409':
          description: Concurrency conflict
        '401':
          description: Unauthorized

components:
  securitySchemes:
    bearerAuth:
      type: http
      scheme: bearer
      bearerFormat: JWT

  schemas:
    LoanRequest:
      type: object
      properties:
        agreementUUID:
          type: string
          description: For idempotency
        loanProductType:
          type: string
        interestRate:
          type: number
          format: float
        loanServiceFees:
          type: number
          format: float
        monetaryAmount:
          type: number
          format: float
        installments:
          type: integer
      required:
        - loanProductType
        - monetaryAmount

    LoanUpdateRequest:
      type: object
      properties:
        loanVersion:
          type: integer
          description: Current version for concurrency check
        interestRate:
          type: number
          format: float
        loanServiceFees:
          type: number
          format: float
        monetaryAmount:
          type: number
          format: float
        installments:
          type: integer
        enumLoanAgreementStatus:
          type: string
        enumLoanExecutionStatus:
          type: string
      required:
        - loanVersion

    LoanResponse:
      type: object
      properties:
        loanVersion:
          type: integer
        loanAgreementDto:
          $ref: '#/components/schemas/LoanAgreement'
        loanExecutionDto:
          $ref: '#/components/schemas/LoanExecution'
        
    LoanAgreement:
      type: object
      properties:
        agreementUUID:
          type: string
        loanProductType:
          type: string
        interestRate:
          type: number
          format: float
        loanServiceFees:
          type: number
          format: float
        loanAmount:
          type: number
          format: float
        installments:
          type: integer
        createdAt:
          type: string
          format: date-time

    LoanExecution:
      type: object
      properties:
        executionUUID:
          type: string
        enumLoanExecutionStatus:
          type: string
        loanExecutionVersion:
          type: integer
        disbursementDate:
          type: string
          format: date-time
```

## Event Structure

The Loan Service publishes events to Kafka topics when loans are created, updated, or when their status changes. Events follow this general structure:

```json
{
  "eventType": "LOAN_CREATED",
  "aggregateId": "loan-123456",
  "timestamp": "2025-03-10T14:30:00Z",
  "payload": {
    "agreementUUID": "loan-123456",
    "loanProductType": "PERSONAL",
    "interestRate": 5.5,
    "loanAmount": 10000.00,
    "status": "ACTIVE"
  }
}
```

## Concurrency Control

The Loan Service uses optimistic locking via the `@Version` annotation on entities to prevent concurrent updates from causing data corruption. When updating a loan, clients must provide the current version of the loan in the request. If the version doesn't match, the update fails with a 409 Conflict response.

## Authentication and Authorization

The service uses JWT tokens for authentication. Requests must include a valid token in the Authorization header:

```
Authorization: Bearer <token>
```

## Error Handling

The service uses standard HTTP status codes to indicate success or failure:

- 200/201: Success
- 400: Bad Request (validation error)
- 401: Unauthorized
- 403: Forbidden
- 404: Not Found
- 409: Conflict (concurrency issue)
- 500: Internal Server Error

Error responses include a structured JSON body with details about the error.

## Monitoring

The service exports metrics in Prometheus format on `/actuator/prometheus` and provides health checks on `/actuator/health`.

## License

This project is proprietary and confidential. Unauthorized copying of this file, via any medium, is strictly prohibited.
