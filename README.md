# Fractional Real Estate Investment Portal — Backend

Spring Boot backend foundation, user management, and JWT authentication module for the Fractional Real Estate Investment Portal.

---

## 1. Project Overview

This repository provides the core backend foundation and authentication layer for the Fractional Real Estate Investment Portal:

- Standardized `ApiResponse` and `ErrorResponse` JSON contracts
- PostgreSQL persistence via Spring Data JPA (`User` entity & `UserRepository`)
- Public registration and login endpoints with BCrypt password hashing
- Stateless JWT authentication (`HS256`) and role-based access control (`@PreAuthorize`)
- Reusable `CurrentUserService` and `GET /api/users/me` profile endpoint

---

## 2. Technology Stack

- **Java 21**
- **Spring Boot 3.5.5**
- **Maven**
- **Spring Web**
- **Spring Data JPA**
- **Spring Security**
- **JJWT (`0.12.6`)**
- **PostgreSQL** (runtime) & **H2** (in-memory database for integration tests)
- **Bean Validation (Jakarta Validation)**
- **JUnit 5 & Mockito**

---

## 3. Java & Maven Setup

1. Install **JDK 21** and verify:
   ```bash
   java -version
   ```
2. Install **Maven 3.9+** and verify:
   ```bash
   mvn -version
   ```

---

## 4. PostgreSQL Configuration

Create the database locally (or in Docker):

```sql
CREATE DATABASE realestate_portal;
```

Spring Boot reads the datasource settings in `src/main/resources/application.yml` from environment variables (no credentials are hardcoded).

---

## 5. Environment Variables

Copy `.env.example` to `.env` (`.env` is already listed in `.gitignore` and must never be committed):

```bash
cp .env.example .env
```

| Variable | Description | Example / Default |
|---|---|---|
| `SERVER_PORT` | HTTP server port | `8080` |
| `DB_URL` | PostgreSQL JDBC URL | `jdbc:postgresql://localhost:5432/realestate_portal` |
| `DB_USERNAME` | PostgreSQL username | `postgres` |
| `DB_PASSWORD` | PostgreSQL password | *(required, no default)* |
| `JWT_SECRET` | HS256 signing secret (min 32 bytes / 256 bits) | *(required, no default)* |
| `JWT_EXPIRATION_MS` | Token lifetime in milliseconds | `86400000` (24 hours) |

Load variables into your shell before running the application:

**PowerShell:**
```powershell
$env:DB_URL="jdbc:postgresql://localhost:5432/realestate_portal"
$env:DB_USERNAME="postgres"
$env:DB_PASSWORD="your_postgres_password"
$env:JWT_SECRET="replace_with_a_strong_secret_at_least_32_characters_long"
$env:JWT_EXPIRATION_MS="86400000"
```

**Bash:**
```bash
set -a
source .env
set +a
```

---

## 6. Registration API Example

**Endpoint:** `POST /api/auth/register` *(Public)*

**Request:**
```json
{
  "name": "Alice Investor",
  "email": "alice@example.com",
  "password": "strongPassword123",
  "role": "INVESTOR"
}
```
> `role` is optional (`INVESTOR` by default). `INVESTOR` and `BROKER` are allowed; `ADMIN` is rejected with `400 Bad Request`.

**Response (`201 Created`):**
```json
{
  "success": true,
  "message": "User registered successfully",
  "data": {
    "id": 1,
    "name": "Alice Investor",
    "email": "alice@example.com",
    "role": "INVESTOR",
    "createdAt": "2026-12-03T17:30:00"
  },
  "timestamp": "2026-12-03T12:00:00Z"
}
```

---

## 7. Login API Example

**Endpoint:** `POST /api/auth/login` *(Public)*

**Request:**
```json
{
  "email": "alice@example.com",
  "password": "strongPassword123"
}
```

**Response (`200 OK`):**
```json
{
  "success": true,
  "message": "Login successful",
  "data": {
    "token": "<jwt-token>",
    "user": {
      "id": 1,
      "name": "Alice Investor",
      "email": "alice@example.com",
      "role": "INVESTOR",
      "createdAt": "2026-12-03T17:30:00"
    }
  },
  "timestamp": "2026-12-03T12:00:05Z"
}
```

---

## 8. JWT Authorization Header Example

Include the token from `/api/auth/login` in the `Authorization` header for all protected endpoints:

```http
Authorization: Bearer <jwt-token>
```

Example with `curl`:

```bash
curl -H "Authorization: Bearer <jwt-token>" http://localhost:8080/api/users/me
```

---

## 9. Current User Profile (`GET /api/users/me`)

**Endpoint:** `GET /api/users/me` *(Requires valid JWT)*

**Response (`200 OK`):**
```json
{
  "success": true,
  "message": "Current user retrieved successfully",
  "data": {
    "id": 1,
    "name": "Alice Investor",
    "email": "alice@example.com",
    "role": "INVESTOR",
    "createdAt": "2026-12-03T17:30:00"
  },
  "timestamp": "2026-12-03T12:00:10Z"
}
```

---

## 10. Available Roles

| Role | Spring Security Authority | Public Registration |
|---|---|---|
| `INVESTOR` | `ROLE_INVESTOR` | Allowed (also default when omitted) |
| `BROKER` | `ROLE_BROKER` | Allowed |
| `ADMIN` | `ROLE_ADMIN` | Rejected (`400 Bad Request`) |

---

## 11. Role-Based Authorization Examples

Method-level security (`@EnableMethodSecurity`) is enabled in `SecurityConfig`. Other backend modules can secure endpoints using `@PreAuthorize` and read the active user via `CurrentUserService`:

```java
@PreAuthorize("hasRole('INVESTOR')")
@PostMapping("/investments")
public ResponseEntity<?> createInvestment() {
    Long userId = currentUserService.getCurrentUserId();
    // ...
}

@PreAuthorize("hasRole('BROKER')")
@PostMapping("/properties")
public ResponseEntity<?> createProperty() { ... }

@PreAuthorize("hasRole('ADMIN')")
@PatchMapping("/properties/{id}/approve")
public ResponseEntity<?> approveProperty() { ... }
```

---

## 12. Running Tests & Application

### Run Tests (uses H2 in-memory DB via `application-test.yml`)

```bash
mvn clean test
```

### Run the Application (connects to PostgreSQL)

```bash
mvn spring-boot:run
```

Verify health endpoint:

```bash
curl http://localhost:8080/api/health
```
