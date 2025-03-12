# Loan Payment Service

## Overview

The Loan Payment Service is a specialized microservice responsible for managing loan payment arrangements and transactions. It handles payment scheduling, processing payments with discount/penalty logic, and maintaining payment thresholds.

## Features

- Create and manage payment arrangements for loans
- Process payments with early payment discounts and late payment penalties
- Support for payment threshold management
- Redis caching for performance optimization
- Asynchronous payment processing
- API rate limiting
- Outbox pattern for reliable event publishing

## Technologies

- Java 21
- Spring Boot 3.4.x
- Spring Data JPA
- PostgreSQL/H2 Database
- Redis for caching
- MongoDB for audit logs
- Kafka for event streaming
- JWT authentication

## Getting Started

### Prerequisites

- JDK 21+
- Gradle 8.12+
- Docker and Docker Compose
- Redis
- MongoDB (optional, for audit logs)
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
docker build -t alico/loan-payment-service:latest .
docker run -p 8083:8083 alico/loan-payment-service:latest
```

Using Docker Compose:

```shell
docker-compose up
```

## API Documentation

The Loan Payment Service provides a RESTful API with the following endpoints:

### API Endpoints

| Method | Path                                  | Description                                      |
|--------|---------------------------------------|--------------------------------------------------|
| POST   | /payment/loan/arrangement            | Create a new payment arrangement                  |
| GET    | /payment/loan/arrangement/{id}       | Get payment arrangement details                   |
| PUT    | /payment/loan/arrangement/{id}       | Update an existing payment arrangement            |
| POST   | /payment/loan/submit-payment         | Submit a payment with discount/penalty logic      |
| GET    | /loan-payment/thresholds/{product}/{key} | Get a threshold value                         |
| POST   | /loan-payment/thresholds             | Create a new threshold (admin only)               |
| PUT    | /loan-payment/thresholds/{product}/{key} | Update a threshold value (admin only)         |

## OpenAPI Specification

```yaml
openapi: 3.1.0
info:
  title: Loan Payment Service API
  description: API for managing loan payment arrangements and transactions
  version: 1.0.0

servers:
  - url: http://localhost:8083

tags:
  - name: Payment Arrangements
  - name: Payment Transactions
  - name: Thresholds

paths:
  /payment/loan/arrangement:
    post:
      tags:
        - Payment Arrangements
      summary: Create a new loan payment arrangement
      security:
        - bearerAuth: []
      requestBody:
        required: true
        content:
          application/json:
            schema:
              $ref: '#/components/schemas/LoanPaymentArrangementCreateRequest'
      responses:
        '201':
          description: Arrangement created
          content:
            application/json:
              schema:
                $ref: '#/components/schemas/LoanPaymentArrangementResponse'
        '400':
          description: Bad request
        '401':
          description: Unauthorized
        '409':
          description: Duplicate arrangement

  /payment/loan/arrangement/{arrangementUUID}:
    get:
      tags:
        - Payment Arrangements
      summary: Get details of a loan payment arrangement
      security:
        - bearerAuth: []
      parameters:
        - name: arrangementUUID
          in: path
          required: true
          schema:
            type: string
      responses:
        '200':
          description: Payment arrangement details
          content:
            application/json:
              schema:
                $ref: '#/components/schemas/LoanPaymentArrangementResponse'
        '404':
          description: Arrangement not found
        '401':
          description: Unauthorized

    put:
      tags:
        - Payment Arrangements
      summary: Update an existing loan payment arrangement
      security:
        - bearerAuth: []
      parameters:
        - name: arrangementUUID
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
              $ref: '#/components/schemas/LoanPaymentArrangementUpdateRequest'
      responses:
        '200':
          description: Arrangement updated
          content:
            application/json:
              schema:
                $ref: '#/components/schemas/LoanPaymentArrangementResponse'
        '400':
          description: Bad request
        '404':
          description: Arrangement not found
        '409':
          description: Concurrency conflict
        '401':
          description: Unauthorized

  /payment/loan/submit-payment:
    post:
      tags:
        - Payment Transactions
      summary: Submit a payment with discount/penalty logic
      security:
        - bearerAuth: []
      parameters:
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
              $ref: '#/components/schemas/SubmitPaymentRequest'
      responses:
        '200':
          description: Payment submitted
          content:
            application/json:
              schema:
                $ref: '#/components/schemas/SubmitPaymentResponse'
          headers:
            ETag:
              description: New version for concurrency control
              schema:
                type: string
        '400':
          description: Bad request
        '404':
          description: Arrangement not found
        '409':
          description: Concurrency conflict
        '401':
          description: Unauthorized

  /loan-payment/thresholds/{productCode}/{key}:
    get:
      tags:
        - Thresholds
      summary: Get a threshold value
      security:
        - bearerAuth: []
      parameters:
        - name: productCode
          in: path
          required: true
          schema:
            type: string
        - name: key
          in: path
          required: true
          schema:
            type: string
      responses:
        '200':
          description: Threshold value
          content:
            text/plain:
              schema:
                type: string
        '404':
          description: Threshold not found
        '401':
          description: Unauthorized

  /loan-payment/thresholds:
    post:
      tags:
        - Thresholds
      summary: Create a new threshold
      security:
        - bearerAuth: []
      requestBody:
        required: true
        content:
          application/json:
            schema:
              $ref: '#/components/schemas/CreateThresholdRequest'
      responses:
        '201':
          description: Threshold created
        '400':
          description: Bad request
        '409':
          description: Threshold already exists
        '401':
          description: Unauthorized
        '403':
          description: Forbidden - admin only

  /loan-payment/thresholds/{productCode}/{key}:
    put:
      tags:
        - Thresholds
      summary: Update a threshold value
      security:
        - bearerAuth: []
      parameters:
        - name: productCode
          in: path
          required: true
          schema:
            type: string
        - name: key
          in: path
          required: true
          schema:
            type: string
        - name: newValue
          in: query
          required: true
          schema:
            type: string
        - name: newVersion
          in: query
          required: true
          schema:
            type: integer
      responses:
        '200':
          description: Threshold updated
        '400':
          description: Bad request
        '404':
          description: Threshold not found
        '409':
          description: Version conflict
        '401':
          description: Unauthorized
        '403':
          description: Forbidden - admin only

components:
  securitySchemes:
    bearerAuth:
      type: http
      scheme: bearer
      bearerFormat: JWT

  schemas:
    LoanPaymentArrangementCreateRequest:
      type: object
      properties:
        arrangementUUID:
          type: string
          description: Optional - for idempotency
          pattern: "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
        loanAgreementUUID:
          type: string
          pattern: "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
        totalAmount:
          type: number
          format: decimal
        installmentSize:
          type: integer
          minimum: 1
          maximum: 120
        expectedPaymentDate:
          type: string
          format: date-time
      required:
        - loanAgreementUUID
        - totalAmount
        - installmentSize
        - expectedPaymentDate

    LoanPaymentArrangementUpdateRequest:
      type: object
      properties:
        totalAmount:
          type: number
          format: decimal
        expectedPaymentDate:
          type: string
          format: date-time
        installmentSize:
          type: integer
          minimum: 1
          maximum: 120
        arrangementVersion:
          type: integer
          description: For concurrency control
      required:
        - arrangementVersion

    LoanPaymentArrangementResponse:
      type: object
      properties:
        arrangementUUID:
          type: string
        loanAgreementUUID:
          type: string
        totalAmount:
          type: number
          format: decimal
        remainingAmount:
          type: number
          format: decimal
        paidAmount:
          type: number
          format: decimal
        installmentSize:
          type: integer
        expectedPaymentDate:
          type: string
          format: date-time
        arrangementVersion:
          type: integer
        createdAt:
          type: string
          format: date-time
        updatedAt:
          type: string
          format: date-time

    SubmitPaymentRequest:
      type: object
      properties:
        arrangementUUID:
          type: string
          pattern: "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
        paymentDate:
          type: string
          format: date-time
        payAmount:
          type: number
          format: decimal
          minimum: 0.01
        arrangementVersion:
          type: integer
          description: For concurrency control
      required:
        - arrangementUUID
        - payAmount

    SubmitPaymentResponse:
      type: object
      properties:
        transactionId:
          type: string
        arrangementUUID:
          type: string
        finalPaidAmount:
          type: number
          format: decimal
        discount:
          type: number
          format: decimal
        penalty:
          type: number
          format: decimal
        paymentDate:
          type: string
          format: date-time
        updatedRemainingAmount:
          type: number
          format: decimal
        updatedArrangementVersion:
          type: integer

    CreateThresholdRequest:
      type: object
      properties:
        thresholdKey:
          type: string
        productCode:
          type: string
        thresholdValue:
          type: string
        tresholdVersion:
          type: integer
          default: 1
        description:
          type: string
      required:
        - thresholdKey
        - productCode
        - thresholdValue
```

## Payment Processing Logic

The service applies business rules for payments:

1. **Early Payment Discount**: Payments made more than 30 days before the expected date receive a 0.1% discount.
2. **Late Payment Penalty**: Payments made after the expected date incur a penalty of 0.1% per month (prorated).
3. **Maximum Payment Threshold**: Configurable maximum amount for a single payment transaction.

## Event Structure

The Loan Payment Service publishes events to Kafka topics when payment arrangements are created, updated, or when payments are submitted:

```json
{
  "eventType": "PAYMENT_SUBMITTED",
  "aggregateId": "payment-123456",
  "timestamp": "2025-03-10T14:30:00Z",
  "payload": {
    "arrangementUUID": "arrangement-123456",
    "loanAgreementUUID": "loan-123456",
    "finalPaidAmount": 1000.00,
    "discount": 0.00,
    "penalty": 0.00
  }
}
```

## Concurrency Control

The service uses optimistic locking via the `@Version` annotation on entities to prevent concurrent updates. When updating arrangements or submitting payments, clients must provide the current version number or use an `If-Match` header.

## Caching Strategy

The service uses Redis caching for:

- Payment arrangements (30-minute TTL)
- Threshold values (12-hour TTL)
- Transaction details (15-minute TTL)

## Authentication and Authorization

The service uses JWT tokens for authentication. Threshold management endpoints require ADMIN role.

```
Authorization: Bearer <token>
```

## Asynchronous Processing

Payment processing can optionally be handled asynchronously for improved performance:
- Initial request returns immediately with status
- Actual processing occurs in a background thread
- Result notification via events
- Configurable thread pool sizes for different types of operations

## Error Handling

Error responses follow a consistent structure:

```json
{
  "status": 400,
  "errorCode": "VALIDATION_ERROR",
  "message": "Validation failed",
  "path": "/payment/loan/submit-payment",
  "timestamp": "2025-03-10T14:30:00Z",
  "errors": [
    {
      "field": "payAmount",
      "message": "payAmount must be greater than zero"
    }
  ]
}
```

## Monitoring

The service exports metrics in Prometheus format on `/actuator/prometheus` and provides health checks on `/actuator/health`.

## License

This project is proprietary and confidential. Unauthorized copying, via any medium, is strictly prohibited.
