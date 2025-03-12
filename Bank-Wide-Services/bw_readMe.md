# Bank-Wide Services

## Overview

Bank-Wide Services is a centralized microservice providing cross-cutting functionalities needed by all banking applications, including authentication, user management, authorization, token lifecycle management, and party data management.

## Features

- Authentication and token generation
- User management and registration
- Role-based authorization
- API resource registration
- Token lifecycle management (quotas, kill switch)
- Device and party data tracking

## Technologies

- Java 21
- Spring Boot 3.4.x
- Spring Security
- JWT for authentication
- Spring Data JPA
- H2/PostgreSQL Database
- Redis for caching (optional)

## Getting Started

### Prerequisites

- JDK 21+
- Gradle 8.12+
- Docker and Docker Compose (optional)

### Setup

1. Clone the repository
2. Configure application properties in `src/main/resources/application.yml`
3. Run the service:

```shell
./gradlew bootRun
```

With Docker:

```shell
docker build -t alico/bank-wide-services:latest .
docker run -p 8085:8085 alico/bank-wide-services:latest
```

## API Documentation

### API Endpoints

| Method | Path                        | Description                                        |
|--------|-----------------------------|----------------------------------------------------|
| POST   | /auth/login                 | Authenticate and generate JWT token                |
| POST   | /authorization/api-resources | Register API resources for authorization          |
| GET    | /users                      | Get users (admin only)                            |
| POST   | /users                      | Create a new user                                 |
| GET    | /users/{id}                 | Get user details                                  |
| PUT    | /users/{id}                 | Update user                                       |
| GET    | /roles                      | List available roles                              |
| POST   | /token/revoke               | Revoke a token                                    |
| POST   | /token/kill-switch/{username} | Activate kill switch for a user's tokens          |

## OpenAPI Specification

```yaml
openapi: 3.1.0
info:
  title: Bank-Wide Services API
  description: Central authentication and user management service
  version: 1.0.0

servers:
  - url: http://localhost:8085

tags:
  - name: Authentication
  - name: Authorization
  - name: User Management
  - name: Token Management

paths:
  /auth/login:
    post:
      tags:
        - Authentication
      summary: Authenticate and get JWT token
      parameters:
        - name: username
          in: header
          required: true
          schema:
            type: string
        - name: password
          in: header
          required: true
          schema:
            type: string
        - name: deviceId
          in: header
          required: false
          schema:
            type: string
        - name: deviceType
          in: header
          required: false
          schema:
            type: string
        - name: ipAddress
          in: header
          required: false
          schema:
            type: string
      responses:
        '200':
          description: Successful authentication
          content:
            text/plain:
              schema:
                type: string
                description: JWT token
        '401':
          description: Authentication failed

  /authorization/api-resources:
    post:
      tags:
        - Authorization
      summary: Register API resources for authorization
      security:
        - bearerAuth: []
      requestBody:
        required: true
        content:
          application/json:
            schema:
              $ref: '#/components/schemas/ApiResourceRegisterRequest'
      responses:
        '200':
          description: API resource registered
        '400':
          description: Invalid request
        '401':
          description: Unauthorized
        '403':
          description: Forbidden - admin only

  /users:
    get:
      tags:
        - User Management
      summary: Get all users
      security:
        - bearerAuth: []
      responses:
        '200':
          description: List of users
          content:
            application/json:
              schema:
                type: array
                items:
                  $ref: '#/components/schemas/UserResponse'
        '401':
          description: Unauthorized
        '403':
          description: Forbidden - admin only
    
    post:
      tags:
        - User Management
      summary: Create a new user
      security:
        - bearerAuth: []
      requestBody:
        required: true
        content:
          application/json:
            schema:
              $ref: '#/components/schemas/UserCreateRequest'
      responses:
        '201':
          description: User created
          content:
            application/json:
              schema:
                $ref: '#/components/schemas/UserResponse'
        '400':
          description: Invalid request
        '409':
          description: User already exists
        '401':
          description: Unauthorized
        '403':
          description: Forbidden - admin only

  /users/{id}:
    get:
      tags:
        - User Management
      summary: Get user details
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
          description: User details
          content:
            application/json:
              schema:
                $ref: '#/components/schemas/UserResponse'
        '404':
          description: User not found
        '401':
          description: Unauthorized
        '403':
          description: Forbidden
    
    put:
      tags:
        - User Management
      summary: Update user
      security:
        - bearerAuth: []
      parameters:
        - name: id
          in: path
          required: true
          schema:
            type: string
      requestBody:
        required: true
        content:
          application/json:
            schema:
              $ref: '#/components/schemas/UserUpdateRequest'
      responses:
        '200':
          description: User updated
          content:
            application/json:
              schema:
                $ref: '#/components/schemas/UserResponse'
        '400':
          description: Invalid request
        '404':
          description: User not found
        '401':
          description: Unauthorized
        '403':
          description: Forbidden

  /roles:
    get:
      tags:
        - User Management
      summary: List available roles
      security:
        - bearerAuth: []
      responses:
        '200':
          description: List of roles
          content:
            application/json:
              schema:
                type: array
                items:
                  $ref: '#/components/schemas/Role'
        '401':
          description: Unauthorized

  /token/revoke:
    post:
      tags:
        - Token Management
      summary: Revoke a token
      security:
        - bearerAuth: []
      requestBody:
        required: true
        content:
          application/json:
            schema:
              type: object
              properties:
                tokenId:
                  type: string
      responses:
        '200':
          description: Token revoked
        '404':
          description: Token not found
        '401':
          description: Unauthorized
        '403':
          description: Forbidden

  /token/kill-switch/{username}:
    post:
      tags:
        - Token Management
      summary: Activate kill switch for a user's tokens
      security:
        - bearerAuth: []
      parameters:
        - name: username
          in: path
          required: true
          schema:
            type: string
      responses:
        '200':
          description: Kill switch activated
        '404':
          description: User not found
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
    ApiResourceRegisterRequest:
      type: object
      properties:
        httpMethod:
          type: string
          enum: [GET, POST, PUT, DELETE, PATCH]
        path:
          type: string
        roleNames:
          type: array
          items:
            type: string
        resourceName:
          type: string
      required:
        - httpMethod
        - path
        - roleNames

    UserCreateRequest:
      type: object
      properties:
        username:
          type: string
        password:
          type: string
          format: password
        sub:
          type: string
        profile:
          type: string
        roles:
          type: array
          items:
            type: string
      required:
        - username
        - password
        - sub

    UserUpdateRequest:
      type: object
      properties:
        profile:
          type: string
        password:
          type: string
          format: password
        roles:
          type: array
          items:
            type: string
        killSwitchEnabled:
          type: boolean

    UserResponse:
      type: object
      properties:
        id:
          type: integer
          format: int64
        username:
          type: string
        sub:
          type: string
        profile:
          type: string
        roles:
          type: array
          items:
            $ref: '#/components/schemas/Role'
        killSwitchEnabled:
          type: boolean

    Role:
      type: object
      properties:
        id:
          type: integer
          format: int64
        roleName:
          type: string
```

## Authentication Flow

1. Client sends credentials to `/auth/login` with optional device information
2. Service validates credentials and returns a JWT token
3. Client includes token in subsequent requests as `Authorization: Bearer <token>`
4. Gateway and other services validate the token

## Token Management

The service provides several token management features:

- **Token Quotas**: Limit the number of API calls per token
- **Kill Switch**: Immediately invalidate all tokens for a user
- **Token Revocation**: Revoke individual tokens
- **Token Tracking**: Record token usage and last access time

## Security Considerations

- All passwords are hashed using BCrypt
- Tokens have configurable expiration (default: 7 days)
- API resources can be restricted to specific roles
- Token kill switch provides emergency access revocation

## Database Schema

Key entities:

- **UserEntity**: User account details
- **RoleEntity**: Available roles
- **TokenEntity**: Active tokens and their status
- **ApiResourceEntity**: API resources and role requirements
- **PartyDataEntity**: User device and access information

## Monitoring

The service exports metrics in Prometheus format on `/actuator/prometheus` and provides health checks on `/actuator/health`.

## License

This project is proprietary and confidential. Unauthorized copying of this file, via any medium, is strictly prohibited.
