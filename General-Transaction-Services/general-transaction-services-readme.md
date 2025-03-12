# General Transaction Services

## Overview

General Transaction Services is a centralized event processing and transaction orchestration service responsible for handling cross-domain events, implementing event sourcing patterns, and providing reliable transaction management capabilities across the banking platform.

## Features

- Event schema validation
- Dead letter queue for handling failed events
- Event correlation for tracking related events across services
- Event replay capability for recovery scenarios
- Transaction event sourcing
- Cross-domain event orchestration

## Technologies

- Java 21
- Spring Boot 3.4.x
- Spring Data JPA
- H2/PostgreSQL Database
- Kafka for event streaming
- JSON Schema validation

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
docker build -t alico/general-transaction-services:latest .
docker run -p 8090:8090 alico/general-transaction-services:latest
```

Using Docker Compose:

```shell
docker-compose up
```

## Event Topics

The service listens to the following Kafka topics:

- `general-transactions` - Main event stream
- `payment-events` - Payment-specific events
- `loan-updates` - Loan-related events

## API Documentation

### Admin API Endpoints

| Method | Path                                  | Description                                      |
|--------|---------------------------------------|--------------------------------------------------|
| GET    | /admin/dead-letter-queue             | Get paginated list of dead letter events         |
| GET    | /admin/dead-letter-queue/{id}        | Get details of a specific dead letter event      |
| POST   | /admin/dead-letter-queue/{id}/retry  | Retry processing a dead letter event             |
| POST   | /admin/dead-letter-queue/{id}/resolve| Mark a dead letter event as resolved             |
| POST   | /admin/dead-letter-queue/{id}/ignore | Mark a dead letter event as ignored              |
| GET    | /admin/correlation/contexts          | Get all correlation contexts                     |
| GET    | /admin/correlation/contexts/{id}     | Get details of a specific correlation context    |
| GET    | /admin/correlation/contexts/{id}/events | Get events for a correlation context          |
| POST   | /admin/correlation/contexts/{id}/replay | Replay all events for a correlation context   |

## OpenAPI Specification

```yaml
openapi: 3.1.0
info:
  title: General Transaction Services API
  description: API for transaction event management and processing
  version: 1.0.0

servers:
  - url: http://localhost:8090

tags:
  - name: Dead Letter Queue
  - name: Event Correlation
  - name: Event Schemas

paths:
  /admin/dead-letter-queue:
    get:
      tags:
        - Dead Letter Queue
      summary: Get paginated list of dead letter events
      security:
        - bearerAuth: []
      parameters:
        - name: page
          in: query
          schema:
            type: integer
            default: 0
        - name: size
          in: query
          schema:
            type: integer
            default: 20
        - name: eventType
          in: query
          schema:
            type: string
        - name: sortBy
          in: query
          schema:
            type: string
            default: failedAt
        - name: sortDirection
          in: query
          schema:
            type: string
            enum: [asc, desc]
            default: desc
      responses:
        '200':
          description: List of dead letter events
          content:
            application/json:
              schema:
                type: object
                properties:
                  content:
                    type: array
                    items:
                      $ref: '#/components/schemas/DeadLetterEvent'
                  totalElements:
                    type: integer
                  totalPages:
                    type: integer
                  size:
                    type: integer
                  number:
                    type: integer

  /admin/dead-letter-queue/{id}:
    get:
      tags:
        - Dead Letter Queue
      summary: Get details of a specific dead letter event
      security:
        - bearerAuth: []
      parameters:
        - name: id
          in: path
          required: true
          schema:
            type: integer
            format: int64
      responses:
        '200':
          description: Dead letter event details
          content:
            application/json:
              schema:
                $ref: '#/components/schemas/DeadLetterEvent'
        '404':
          description: Event not found

  /admin/dead-letter-queue/{id}/retry:
    post:
      tags:
        - Dead Letter Queue
      summary: Retry processing a dead letter event
      security:
        - bearerAuth: []
      parameters:
        - name: id
          in: path
          required: true
          schema:
            type: integer
            format: int64
      responses:
        '200':
          description: Retry initiated
          content:
            application/json:
              schema:
                type: object
                properties:
                  success:
                    type: boolean
                  message:
                    type: string
        '400':
          description: Failed to retry

  /admin/dead-letter-queue/{id}/resolve:
    post:
      tags:
        - Dead Letter Queue
      summary: Mark a dead letter event as resolved
      security:
        - bearerAuth: []
      parameters:
        - name: id
          in: path
          required: true
          schema:
            type: integer
            format: int64
        - name: notes
          in: query
          schema:
            type: string
      responses:
        '200':
          description: Event marked as resolved
          content:
            application/json:
              schema:
                type: object
                properties:
                  success:
                    type: boolean
                  message:
                    type: string

  /admin/correlation/contexts:
    get:
      tags:
        - Event Correlation
      summary: Get all correlation contexts
      security:
        - bearerAuth: []
      parameters:
        - name: status
          in: query
          schema:
            type: string
        - name: businessProcess
          in: query
          schema:
            type: string
      responses:
        '200':
          description: List of correlation contexts
          content:
            application/json:
              schema:
                type: array
                items:
                  $ref: '#/components/schemas/CorrelationContext'

  /admin/correlation/contexts/date-range:
    get:
      tags:
        - Event Correlation
      summary: Get correlation contexts by date range
      security:
        - bearerAuth: []
      parameters:
        - name: start
          in: query
          required: true
          schema:
            type: string
            format: date-time
        - name: end
          in: query
          required: true
          schema:
            type: string
            format: date-time
      responses:
        '200':
          description: List of correlation contexts
          content:
            application/json:
              schema:
                type: array
                items:
                  $ref: '#/components/schemas/CorrelationContext'

  /admin/correlation/contexts/{id}:
    get:
      tags:
        - Event Correlation
      summary: Get details of a specific correlation context
      security:
        - bearerAuth: []
      parameters:
        - name: id
          in: path
          required: true
          schema:
            type: string
      responses:
        '200':
          description: Correlation context details
          content:
            application/json:
              schema:
                $ref: '#/components/schemas/CorrelationContext'
        '404':
          description: Context not found

  /admin/correlation/contexts/{id}/events:
    get:
      tags:
        - Event Correlation
      summary: Get events for a correlation context
      security:
        - bearerAuth: []
      parameters:
        - name: id
          in: path
          required: true
          schema:
            type: string
      responses:
        '200':
          description: List of correlated events
          content:
            application/json:
              schema:
                type: array
                items:
                  $ref: '#/components/schemas/CorrelatedEvent'

  /admin/correlation/contexts/{id}/replay:
    post:
      tags:
        - Event Correlation
      summary: Replay all events for a correlation context
      security:
        - bearerAuth: []
      parameters:
        - name: id
          in: path
          required: true
          schema:
            type: string
      responses:
        '200':
          description: Events replayed
          content:
            application/json:
              schema:
                type: object
                properties:
                  correlationId:
                    type: string
                  eventsReplayed:
                    type: integer

  /admin/correlation/contexts/{id}/replay/{eventType}:
    post:
      tags:
        - Event Correlation
      summary: Replay events of a specific type for a correlation context
      security:
        - bearerAuth: []
      parameters:
        - name: id
          in: path
          required: true
          schema:
            type: string
        - name: eventType
          in: path
          required: true
          schema:
            type: string
      responses:
        '200':
          description: Events replayed
          content:
            application/json:
              schema:
                type: object
                properties:
                  correlationId:
                    type: string
                  eventType:
                    type: string
                  eventsReplayed:
                    type: integer

components:
  securitySchemes:
    bearerAuth:
      type: http
      scheme: bearer
      bearerFormat: JWT

  schemas:
    DeadLetterEvent:
      type: object
      properties:
        id:
          type: integer
          format: int64
        eventSource:
          type: string
        eventType:
          type: string
        eventKey:
          type: string
        payload:
          type: string
        errorMessage:
          type: string
        failedAt:
          type: string
          format: date-time
        processedAt:
          type: string
          format: date-time
        retryCount:
          type: integer
        status:
          type: string
          enum: [PENDING, RETRYING, RESOLVED, IGNORED]
        processingNotes:
          type: string

    CorrelationContext:
      type: object
      properties:
        id:
          type: integer
          format: int64
        correlationId:
          type: string
        businessProcess:
          type: string
        initiatingSystem:
          type: string
        status:
          type: string
          enum: [PENDING, COMPLETED, FAILED]
        createdAt:
          type: string
          format: date-time
        completedAt:
          type: string
          format: date-time

    CorrelatedEvent:
      type: object
      properties:
        id:
          type: integer
          format: int64
        eventType:
          type: string
        eventKey:
          type: string
        eventSource:
          type: string
        sequenceNumber:
          type: integer
        payload:
          type: string
        timestamp:
          type: string
          format: date-time
        status:
          type: string
          enum: [RECEIVED, PROCESSED, FAILED]
```

## Event Schema Validation

The service validates events against JSON schemas to ensure they have the correct structure. Default schemas are provided for common event types, and custom schemas can be registered.

### Example Schema for Payment Events:

```json
{
  "$schema": "http://json-schema.org/draft-07/schema#",
  "type": "object",
  "required": ["eventType", "aggregateId", "timestamp", "payload"],
  "properties": {
    "eventType": {
      "type": "string",
      "enum": ["PAYMENT_SUBMITTED", "PAYMENT_COMPLETED", "PAYMENT_FAILED"]
    },
    "aggregateId": {
      "type": "string",
      "pattern": "^[a-zA-Z0-9-_]+$"
    },
    "timestamp": {
      "type": "string",
      "format": "date-time"
    },
    "payload": {
      "type": "object",
      "required": ["arrangementUUID", "finalPaidAmount"],
      "properties": {
        "arrangementUUID": {
          "type": "string",
          "pattern": "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
        },
        "finalPaidAmount": {
          "type": "number",
          "minimum": 0
        }
      }
    }
  }
}
```

## Dead Letter Queue

Failed events are stored in the dead letter queue for manual inspection and retry. The service includes:

- Automatic retry attempts
- Manual retry capability
- Event inspection tools
- Resolution tracking

## Event Correlation

The service tracks related events using correlation IDs, allowing:

- Tracing events across services
- Replay of related events
- Analysis of business process flows
- Troubleshooting of failed processes

## Authentication and Authorization

The admin API requires JWT authentication with the ADMIN role.

```
Authorization: Bearer <token>
```

## Error Handling

Error responses include a standard structure with details about the error:

```json
{
  "status": 404,
  "errorCode": "NOT_FOUND",
  "message": "Event not found with ID: 123",
  "path": "/admin/dead-letter-queue/123",
  "timestamp": "2025-03-10T14:30:00Z"
}
```

## License

This project is proprietary and confidential. Unauthorized copying of this file, via any medium, is strictly prohibited.
