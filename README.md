# Fractional Real Estate Investment Portal

A backend system for **fractional real-estate investing**, allowing authenticated investors to purchase property units, track their portfolio, manage a wallet, view financial transactions, and receive proportional payouts when a property is sold.

The application is built using **Spring Boot, Java, PostgreSQL, JPA/Hibernate, Spring Security, and Flyway** with transactional financial operations and database-level integrity constraints.

---

## 🚀 Features

### 👤 User & Security
- Role-based user model
- Investor authentication
- Authenticated investor resolution
- Stateless Spring Security configuration
- Role-based authorization for administrative operations
- Consistent JSON error responses

### 🏢 Property Management
Properties support the following lifecycle states:

```text
DRAFT
   ↓
PENDING_APPROVAL
   ↓
APPROVED
   ↓
SOLD
```

A property can also be:

```text
REJECTED
```

Only approved and fully subscribed properties can proceed to the sale settlement flow.

### 💰 Fractional Investment
Investors can purchase fractional units of approved properties.

The investment system supports:

- Unit-based property investment
- Investment amount validation
- Available-unit validation
- Idempotent investment requests
- Wallet balance validation
- Atomic wallet debit
- Investment ledger entries
- Investment history
- Transaction rollback

### 📊 Portfolio & Holdings
Investors can view:

- Owned properties
- Units owned
- Ownership information
- Portfolio details
- Property-specific holdings

### 👛 Digital Wallet
Each investor can have a wallet with:

- Current balance
- Deposits
- Investment debits
- Sale proceeds
- Transaction history
- Balance validation

Wallet operations use `BigDecimal` for financial precision.

### 📒 Financial Ledger
Every important wallet movement is recorded in an immutable-style ledger.

Supported transaction types:

```text
DEPOSIT
INVESTMENT
SALE_PROCEEDS
PAYOUT
REFUND
```

Ledger entries store:

- Wallet
- Transaction type
- Amount
- Balance after transaction
- Reference ID
- Description
- Timestamp

### 🏷️ Property Sale
Administrators can settle a property sale once the property is fully subscribed.

The sale process:

```text
Validate property
      ↓
Lock property
      ↓
Validate sale eligibility
      ↓
Validate idempotency key
      ↓
Read investor holdings
      ↓
Calculate payouts
      ↓
Create sale
      ↓
Create payouts
      ↓
Credit investor wallets
      ↓
Create SALE_PROCEEDS ledger entries
      ↓
Mark property SOLD
      ↓
Commit transaction
```

The entire settlement is transactional.

If any step fails, the complete transaction is rolled back.

### 💸 Proportional Payouts
Sale proceeds are distributed according to investor ownership.

Formula:

```text
Investor Payout =
(Sale Price × Investor Units) / Total Property Units
```

The payout calculator uses deterministic rounding and reconciliation so that:

```text
Sum of all payouts = Exact sale price
```

### 🔁 Idempotency
Financial operations support persisted idempotency to prevent duplicate processing.

For example:

```http
Idempotency-Key: investment-12345
```

or:

```http
Idempotency-Key: sale-12345
```

Repeated identical requests can safely return the previously created result instead of creating duplicate financial transactions.

---

# 🏗️ System Architecture

The application follows a modular Spring Boot architecture.

```text
com.realestate.portal
│
├── user
│   ├── entity
│   └── repository
│
├── property
│   ├── entity
│   └── repository
│
├── investment
│   ├── controller
│   ├── dto
│   ├── entity
│   ├── repository
│   └── service
│
├── holding
│   ├── controller
│   ├── dto
│   ├── entity
│   ├── repository
│   └── service
│
├── wallet
│   ├── controller
│   ├── dto
│   ├── entity
│   ├── repository
│   └── service
│
├── ledger
│   ├── controller
│   ├── dto
│   ├── entity
│   ├── repository
│   └── service
│
├── sale
│   ├── controller
│   ├── dto
│   ├── entity
│   ├── repository
│   └── service
│
├── payout
│   ├── dto
│   ├── entity
│   ├── repository
│   └── service
│
├── security
│
└── common
    └── exception
```

---

# 🛠️ Technology Stack

| Technology | Usage |
|---|---|
| Java 21 | Programming language |
| Spring Boot 4.2.0 | Backend framework |
| Spring Web MVC | REST APIs |
| Spring Data JPA | Database persistence |
| Hibernate | ORM |
| Spring Security | Authentication & authorization |
| Spring Validation | Request validation |
| PostgreSQL | Production database |
| Flyway | Database migrations |
| H2 | Test database |
| Maven | Build & dependency management |
| JUnit | Testing |
| Mockito | Unit testing |

---

# 📦 Project Requirements

Before running the project, install:

- Java 21
- Maven or Maven Wrapper
- PostgreSQL
- Git

The repository includes Maven Wrapper scripts:

```text
mvnw
mvnw.cmd
```

---

# ⚙️ Configuration

The application uses environment variables for database configuration.

Default configuration:

```properties
DB_URL=jdbc:postgresql://localhost:5432/fractional_portal
DB_USERNAME=postgres
DB_PASSWORD=postgres
```

The application configuration uses:

```properties
spring.jpa.hibernate.ddl-auto=validate
spring.flyway.enabled=true
spring.flyway.locations=classpath:db/migration
```

Hibernate therefore validates the schema instead of automatically modifying it.

---

# 🗄️ Database Setup

Create a PostgreSQL database:

```sql
CREATE DATABASE fractional_portal;
```

Then configure:

```text
DB_URL
DB_USERNAME
DB_PASSWORD
```

Flyway automatically executes the database migrations during application startup.

Current migrations:

```text
V1__baseline_users_properties_tables.sql
V2__investment_holding_tables.sql
V3__wallet_ledger_sale_payout_tables.sql
```

### Main financial tables

```text
users
properties
investments
holdings
wallets
ledger_entries
property_sales
payouts
```

Database constraints are used to protect financial integrity, including:

- Non-negative wallet balances
- Unique wallet per user
- Unique property sale
- Unique sale idempotency key
- Unique payout per investor/sale
- Unique payout reference
- Positive payout amounts
- Valid ledger entry types

---

# ▶️ Running the Application

### 1. Clone the repository

```bash
git clone <repository-url>
cd Fractional_Portal
```

### 2. Configure PostgreSQL

Create the database:

```sql
CREATE DATABASE fractional_portal;
```

Set your database credentials.

### 3. Run the application

Linux/macOS:

```bash
./mvnw spring-boot:run
```

Windows:

```bash
mvnw.cmd spring-boot:run
```

The backend starts using the Spring Boot application configuration.

---

# 🔌 API Endpoints

## Investment APIs

### Create Investment

```http
POST /api/properties/{propertyId}/investments
```

Supports:

```http
Idempotency-Key: <unique-key>
```

Request body contains the investment/unit purchase information.

### List My Investments

```http
GET /api/investments
```

### Get Investment

```http
GET /api/investments/{investmentId}
```

---

# 📊 Portfolio APIs

### Get My Portfolio

```http
GET /api/portfolio
```

### Get Property Holding

```http
GET /api/portfolio/{propertyId}
```

These endpoints operate using the authenticated investor.

---

# 👛 Wallet APIs

### Get Wallet

```http
GET /api/wallet
```

### Deposit Money

```http
POST /api/wallet/deposit
```

Example:

```json
{
  "amount": 100000.00
}
```

The authenticated investor is used automatically; the client does not provide an investor ID.

---

# 📒 Ledger API

### Get Wallet Ledger

```http
GET /api/wallet/ledger?page=0&size=20
```

Returns the authenticated investor's financial ledger entries.

---

# 🏷️ Property Sale API

### Sell Property

```http
POST /api/properties/{propertyId}/sales
```

Required:

```http
Idempotency-Key: <unique-sale-key>
```

The endpoint is restricted to:

```text
ADMIN
```

Example request:

```json
{
  "salePrice": 120000.00
}
```

A successful new settlement returns:

```text
201 Created
```

An identical idempotent retry can return:

```text
200 OK
```

---

# 💸 Payout Example

Suppose a property has:

```text
Total Units = 100
Sale Price  = ₹120,000
```

Investor A owns:

```text
25 units
```

Investor B owns:

```text
75 units
```

The payout becomes:

```text
Investor A = ₹30,000
Investor B = ₹90,000
```

Total:

```text
₹30,000 + ₹90,000 = ₹120,000
```

The system performs deterministic rounding/reconciliation to ensure that the total distributed amount exactly matches the sale price.

---

# 🔐 Security

The application uses Spring Security with stateless session management.

API endpoints require authentication:

```text
/api/**
```

Investor-specific operations use:

```text
CurrentInvestorProvider
```

This prevents clients from simply supplying another investor's ID when accessing their wallet or portfolio.

Administrative sale settlement is protected using:

```java
@PreAuthorize("hasRole('ADMIN')")
```

Unauthorized requests return HTTP:

```text
401 Unauthorized
```

Access-denied requests return:

```text
403 Forbidden
```

---

# 🔒 Financial Transaction Safety

Financial operations are designed around database transactions.

For an investment:

```text
Investment
    +
Wallet Debit
    +
Ledger Entry
```

must succeed together.

For a property sale:

```text
Property Sale
     +
Payouts
     +
Wallet Credits
     +
Ledger Entries
     +
Property SOLD status
```

must succeed together.

If an exception occurs, the transaction is rolled back to prevent partial financial settlement.

---

# 🧮 Money Handling

The system uses:

```java
BigDecimal
```

for monetary values.

Floating-point arithmetic is avoided for financial calculations.

Database monetary columns use:

```text
NUMERIC(19,2)
```

This provides predictable two-decimal financial storage.

---

# 🧪 Testing

The project contains unit, integration, web integration, transaction rollback, payout, wallet, and end-to-end tests.

Current test areas include:

```text
OwnershipCalculationServiceTest
InvestmentIntegrationTest
InvestmentServiceUnitTest
InvestmentTransactionRollbackTest
InvestmentAndPortfolioWebIntegrationTest
PayoutCalculatorTest
SaleServiceIntegrationTest
InvestmentToSaleEndToEndTest
WalletServiceIntegrationTest
```

Run all tests:

### Linux/macOS

```bash
./mvnw clean test
```

### Windows

```bash
mvnw.cmd clean test
```

---

# 🔄 End-to-End Investment & Sale Flow

The complete financial lifecycle is:

```text
Investor
   │
   ▼
Browse Approved Property
   │
   ▼
Purchase Fractional Units
   │
   ├── Wallet Debit
   ├── Investment Record
   ├── Holding Update
   └── Investment Ledger
   │
   ▼
Property Fully Subscribed
   │
   ▼
Admin Initiates Sale
   │
   ├── Property Lock
   ├── Sale Validation
   ├── Ownership Calculation
   ├── Payout Calculation
   ├── Wallet Credits
   ├── Sale-Proceeds Ledger
   └── Property → SOLD
   │
   ▼
Investors Receive Proportional Sale Proceeds
```

---

# 🛡️ Error Handling

The project provides centralized exception handling through:

```text
GlobalExceptionHandler
```

The application includes domain-specific exceptions such as:

```text
PortalException
InsufficientBalanceException
InsufficientUnitsException
InvalidInvestmentException
InvalidFinancialOperationException
PropertyNotInvestableException
PropertyNotSaleableException
PropertyAlreadySoldException
DuplicateIdempotencyKeyException
DuplicateSettlementException
PayoutCalculationException
ResourceNotFoundException
UnauthorizedInvestorException
```

This keeps API error responses consistent across the application.

---

# 📁 Important Files

### Application

```text
src/main/java/com/realestate/portal/FractionalPortalApplication.java
```

### Security

```text
src/main/java/com/realestate/portal/security/
```

### Investment

```text
src/main/java/com/realestate/portal/investment/
```

### Holdings

```text
src/main/java/com/realestate/portal/holding/
```

### Wallet

```text
src/main/java/com/realestate/portal/wallet/
```

### Ledger

```text
src/main/java/com/realestate/portal/ledger/
```

### Sale

```text
src/main/java/com/realestate/portal/sale/
```

### Payout

```text
src/main/java/com/realestate/portal/payout/
```

### Database migrations

```text
src/main/resources/db/migration/
```

---

# 🌳 Git Branching Strategy

The project is developed using separate branches for team members/features.

Typical structure:

```text
main
│
├── Member 1 — Authentication/User
├── Member 2 — Property Workflow
├── Member 3 — Investment & Holdings
└── Member 4 — Wallet, Ledger, Sale & Payout
```

Feature branches should be merged through the team's integration branch before the final production merge into `main`.

---

# 👥 Team Module Responsibilities

| Module | Responsibility |
|---|---|
| User & Security | Authentication, users and roles |
| Property | Property lifecycle and availability |
| Investment | Fractional property purchases |
| Holdings | Investor ownership and portfolio |
| Wallet | Investor balances and deposits |
| Ledger | Financial transaction history |
| Sale | Property sale settlement |
| Payout | Proportional investor payout calculation |

---

# 🎯 Core Design Principles

The project follows these principles:

- Modular architecture
- RESTful APIs
- Layered Spring architecture
- Database transactions for financial operations
- Idempotent financial requests
- Database-level integrity constraints
- `BigDecimal` for monetary calculations
- Authenticated-user ownership checks
- Role-based authorization
- Flyway-controlled schema migrations
- Unit and integration testing
- Deterministic payout calculations

---

# 🚧 Current Scope

This repository contains the backend implementation for the fractional real-estate investment platform, including investment, holdings, wallet, ledger, sale settlement, payout calculation, security, database migrations, and automated tests.

Frontend/client applications can consume the REST APIs exposed by the backend.

---

# 📜 License

This project is intended for educational, academic, and project-development purposes.

---

## 👨‍💻 Development

Built as a collaborative backend project using:

**Java 21 + Spring Boot 4.2.0 + PostgreSQL + JPA + Spring Security + Flyway + Maven**

---

## ⭐ Project Summary

**Fractional Real Estate Investment Portal** provides a transactional backend for fractional property investment.

The platform connects:

```text
Properties
    ↓
Fractional Investments
    ↓
Investor Holdings
    ↓
Wallet & Ledger
    ↓
Property Sale
    ↓
Proportional Payouts
```

with a strong focus on **financial consistency, idempotency, transaction safety, and accurate ownership-based settlement**.
