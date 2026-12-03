# Gateway Service

## Overview

The Gateway Service serves as the entry point for all client requests to the banking platform. It handles routing, authentication, authorization, and provides API analytics and monitoring capabilities.

## Features

- API routing to appropriate microservices
- JWT-based authentication
- Rate limiting
- Circuit breaking with fallback responses
- API usage analytics
- Detailed request logging and audit trails
- Request/response transformation

## Technologies

- Java 21
- Spring Cloud Gateway
- Spring Security
- Resilience4j for circuit breaking
- Caffeine for caching
- InfluxDB for analytics storage
- Kafka for audit logging

## Getting Started

### Prerequisites

- JDK 21+
- Gradle 8.12+
- Docker and Docker Compose (optional)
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
docker build -t alico/gateway:latest .
docker run -p 8080:8080 alico/gateway:latest
```

## API Documentation

### API Endpoints

| Method | Path                     | Description                                      |
|--------|--------------------------|--------------------------------------------------|
| POST   | /oidc/login              | Get a JWT token with user ID and roles           |
| GET    | /admin/analytics/usage   | Get API usage statistics                         |
| ALL    | /{service}/**           | Routes to appropriate microservice               |

### Route Configuration

The gateway routes requests to the appropriate microservices based on the path:

- `/loan/**` → Loan Service
- `/payment/loan/**` → Loan Payment Service
- `/auth/**`, `/authorization/**` → Bank-Wide Services
- `/transactions/**` → General Transaction Services
- `/api-docs/**` → API Documentation (rewritten to service endpoints)
- `/mobile/api/**` → Mobile Banking API (with app version header check)
- `/accounts/**` → Account Management Service
- `/reports/**` → Report Generation Service
- `/notifications/**` → Notification Service

## OpenAPI Specification

```yaml
openapi: 3.1.0
info:
  title: Gateway Service API
  description: Entry point for the banking platform API
  version: 1.0.0

servers:
  - url: http://localhost:8080

tags:
  - name: Authentication
  - name: Analytics
  - name: Gateway

paths:
  /oidc/login:
    post:
      tags:
        - Authentication
      summary: Obtain a JWT token
      parameters:
        - name: sub
          in: query
          required: true
          schema:
            type: string
          description: User ID (subject)
        - name: roles
          in: query
          required: false
          schema:
            type: array
            items:
              type: string
          explode: true
          description: User roles
      responses:
        '200':
          description: JWT token
          content:
            text/plain:
              schema:
                type: string
                description: JWT token
        '400':
          description: Bad request

  /admin/analytics/usage:
    get:
      tags:
        - Analytics
      summary: Get API usage statistics
      security:
        - bearerAuth: []
      parameters:
        - name: hours
          in: query
          required: false
          schema:
            type: integer
            default: 24
          description: Number of hours to look back
      responses:
        '200':
          description: API usage statistics
          content:
            application/json:
              schema:
                type: object
                properties:
                  routeStats:
                    type: array
                    items:
                      type: object
                      properties:
                        route:
                          type: string
                        requests:
                          type: integer
                  errorStats:
                    type: array
                    items:
                      type: object
                      properties:
                        route:
                          type: string
                        errors:
                          type: integer
                  responseTimeStats:
                    type: array
                    items:
                      type: object
                      properties:
                        route:
                          type: string
                        avgResponseTime:
                          type: number
                          format: float
        '401':
          description: Unauthorized
        '403':
          description: Forbidden

  # These are examples of the routes that the gateway handles
  /loan/{**}:
    get:
      tags:
        - Gateway
      summary: Routes to Loan Service
      description: This is a pass-through route to the Loan Service
      responses:
        '200':
          description: Successfully routed to Loan Service
        '401':
          description: Unauthorized
        '503':
          description: Service unavailable (circuit breaker triggered)

  /payment/loan/{**}:
    get:
      tags:
        - Gateway
      summary: Routes to Loan Payment Service
      description: This is a pass-through route to the Loan Payment Service
      responses:
        '200':
          description: Successfully routed to Loan Payment Service
        '401':
          description: Unauthorized
        '503':
          description: Service unavailable (circuit breaker triggered)

components:
  securitySchemes:
    bearerAuth:
      type: http
      scheme: bearer
      bearerFormat: JWT
```

## Authentication

The Gateway provides a simplified OIDC-like login endpoint for development and testing:

```
POST /oidc/login?sub=userA&roles=admin,customer
```

This returns a JWT token valid for 7 days.

For production, this should be replaced with a real OIDC provider.

## Circuit Breaking

The Gateway implements circuit breaking with custom fallbacks for each service:

1. If a service is slow or failing, the circuit opens after configurable thresholds
2. Requests to an open circuit are directed to the appropriate fallback handler
3. The fallback provides a meaningful response to the client
4. After a cooling period, the circuit enters half-open state to test recovery

Circuit breaking configurations are customized for each service:

- **Loan Service**: More forgiving thresholds (60% failure rate, 15s wait)
- **Loan Payment Service**: Faster failure detection (40% failure rate, 5s wait)
- **Bank-Wide Services**: Very strict (20% failure rate, 30s wait)

## API Analytics

The Gateway collects detailed metrics on API usage:

- Request counts by route
- Response times
- Error rates
- Client IP and device info

These metrics are stored in InfluxDB and can be queried via the `/admin/analytics/usage` endpoint.

## Audit Logging

All authenticated requests are logged to a Kafka topic with:

- User ID
- Roles
- Path
- Timestamp

## Configuration

Key configuration options in `application.yml`:

```yaml
server:
  port: 8080

spring:
  cloud:
    gateway:
      routes:
        - id: loan-service
          uri: lb://LOAN-SERVICE
          predicates:
            - Path=/loan/**
          filters:
            - CircuitBreaker=loan-service-circuit-breaker

        - id: loan-payment-service
          uri: lb://LOAN-PAYMENT-SERVICE
          predicates:
            - Path=/payment/loan/**
          filters:
            - CircuitBreaker=loan-payment-service-circuit-breaker

        # Additional routes...

security:
  jwt:
    secret: ${JWT_SECRET:ORANGES_ARE_STRONG_SECRET}
    issuer: GatewayService
    expiration-days: 7

kafka:
  bootstrap-servers: localhost:9092
  audit-topic: gateway-audit

analytics:
  influxdb:
    url: http://localhost:8086
    database: api_analytics
```

## Error Handling

When circuit breakers trip, the Gateway provides user-friendly responses:

```json
{
  "status": "error",
  "message": "Loan service is currently unavailable. Please try again later."
}
```

## Project Architecture Review

The banking microservices architecture consists of:

- **Gateway**: Entry point that handles routing, authentication, and monitoring
- **Bank-Wide Services**: Central authentication and user management
- **Loan Service**: Core loan management
- **Loan-Payment Service**: Payment processing with business rules
- **General Transaction Services**: Event processing and correlation

### Additional Route Configuration Examples

```yaml
# API Documentation aggregation
- id: api-docs-route
  uri: lb://API-DOCS
  predicates:
    - Path=/api-docs/**
  filters:
    - RewritePath=/api-docs/(?<path>.*), /$\{path}/v3/api-docs

# Mobile Banking API with version check
- id: mobile-api-route
  uri: lb://MOBILE-BANKING-API
  predicates:
    - Path=/mobile/api/**
    - Header=X-App-Version, \d+\.\d+\.\d+
  filters:
    - AddRequestHeader=X-Client-Type, MOBILE

# Account Management Service
- id: account-service-route
  uri: lb://ACCOUNT-SERVICE
  predicates:
    - Path=/accounts/**
  filters:
    - CircuitBreaker=account-service-circuit-breaker
    - RewritePath=/accounts/(?<segment>.*), /account/$\{segment}

# Report Generation Service
- id: report-service-route
  uri: lb://REPORT-SERVICE
  predicates:
    - Path=/reports/**
  filters:
    - CircuitBreaker=report-service-circuit-breaker
    - AddRequestHeader=X-Max-Timeout, 60

# Notification Service
- id: notification-service-route
  uri: lb://NOTIFICATION-SERVICE
  predicates:
    - Path=/notifications/**
  filters:
    - CircuitBreaker=notification-service-circuit-breaker
```

## Improvement Opportunities

1. **API Versioning**: Implement explicit API versioning in all routes
2. **Service Mesh**: Consider integrating with a service mesh like Istio for more advanced traffic management
3. **API Documentation Aggregation**: Create a unified API documentation endpoint
4. **Health Checks**: Add dedicated routes for health checks and system status
5. **Smart Routing**: Implement business logic-based routing for complex scenarios
6. **GraphQL Gateway**: Add a GraphQL endpoint for more flexible data queries

## License

This project is proprietary and confidential. Unauthorized copying of this file, via any medium, is strictly prohibited.
