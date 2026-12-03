# Investment & Holdings Module (Member 3)

## 1. Scope & Module Ownership

Owned exclusively by Member 3:
- `com.realestate.portal.investment.*`: `Investment`, `InvestmentStatus`, `InvestmentRepository`, `InvestmentService`, `InvestmentController`, DTOs
- `com.realestate.portal.holding.*`: `Holding`, `HoldingRepository`, `HoldingService`, `OwnershipCalculationService`, `PortfolioController`, DTOs
- `src/main/resources/db/migration/V2__investment_holding_tables.sql`

### Integration with Member 1 (`ravi`) & Contracts for Members 2 and 4
Integrated directly onto Member 1's backend foundation (`PortalApplication`, `pom.xml` on Spring Boot `3.5.5`, `User`, `Role`, `UserRepository`, `config/SecurityConfig`, `exception/GlobalExceptionHandler`, `application.yml`):
- `com.realestate.portal.security.*` (`AuthenticatedInvestorPrincipal`, `CurrentInvestorProvider`) — bridges Member 1's auth principal / `UserRepository` with Member 3 services
- `com.realestate.portal.common.exception.InvestmentExceptionHandler` — scoped exclusively to `InvestmentController` and `PortfolioController` so Member 1's `GlobalExceptionHandler` remains untouched
- `com.realestate.portal.property.*` (`Property`, `PropertyStatus`, `PropertyRepository`) — baseline contract for Member 2 (`PropertyRepository#findByIdForUpdate` with `@Lock(LockModeType.PESSIMISTIC_WRITE)` MUST remain available for Member 3)
- `com.realestate.portal.wallet.service.WalletService` — **interface only** (Member 4 owns implementation; no production implementation is provided in `src/main`)
- `src/main/resources/db/migration/V2__investment_holding_tables.sql` — DDL script for `investments` and `holdings` tables alongside JPA entity constraints

---

## 2. Atomic Unit Purchase & Transaction Sequence

`InvestmentService.purchaseUnits(...)` runs inside a single Spring `@Transactional` boundary (default propagation `REQUIRED`):

1. Authenticate and verify investor (`CurrentInvestorProvider.requireAuthenticatedInvestorId()` — requires `Role.INVESTOR`).
2. Validate `propertyId > 0`, `units > 0`, and resolve `idempotencyKey` (`Idempotency-Key` header or `CreateInvestmentRequest.idempotencyKey`).
3. Fast-path lookup on `(investorId, idempotencyKey)` to immediately replay identical retries or reject mismatched parameters (`409 Conflict`).
4. Load `Property` with `LockModeType.PESSIMISTIC_WRITE` (`SELECT p FROM Property p WHERE p.id = :id` -> `SELECT ... FOR UPDATE`).
5. Re-check `(investorId, idempotencyKey)` inside the lock to close concurrent duplicate-key races.
6. Verify `Property.status == PropertyStatus.APPROVED` (rejects `DRAFT`, `PENDING_APPROVAL`, `REJECTED`, `SOLD`).
7. Verify `Property.availableUnits >= requestedUnits`.
8. Calculate `amount = pricePerUnit * units` server-side using `BigDecimal` (`RoundingMode.HALF_UP`, scale `2`). Client-sent amounts are ignored.
9. Call `walletService.debitForInvestment(investorId, amount, referenceId)` inside the same transaction.
10. Persist `Investment` (`status = COMPLETED`), create/update `Holding` (`(investorId, propertyId)`), and decrement `Property.availableUnits`.
11. Commit. Any failure at any step rolls back the entire transaction—including the wallet debit.

---

## 3. Dependency & Wallet Integration Contract (Member 4)

Dependency direction is strictly acyclic:

```
investment ──▶ WalletService (interface)
holding    ──▶ PropertyRepository, InvestmentRepository (read-only sums)
```

`WalletService` (implemented by Member 4) **MUST NOT** depend on `InvestmentService`.

Required method:

```java
void debitForInvestment(Long investorId, BigDecimal amount, String referenceId);
```

- Participates in Member 3's active `@Transactional` boundary (default `Propagation.REQUIRED`).
- Throws `InsufficientBalanceException` (or a `RuntimeException`) if balance is insufficient so the purchase transaction rolls back atomically.
- Member 4 may inject `OwnershipCalculationService` when implementing proportional payout distribution.

---

## 4. Ownership Calculation Formula

Implemented once in `OwnershipCalculationService` using `BigDecimal` only (zero `double`/`float`):

- **Ownership Fraction**:
  `unitsOwned / totalPropertyUnits` (`scale = 6`, `RoundingMode.HALF_UP`)
  Example: `25 / 100 = 0.250000`
- **Ownership Percentage**:
  `ownershipFraction * 100` (`scale = 4`, `RoundingMode.HALF_UP`)
  Example: `0.250000 * 100 = 25.0000`

---

## 5. REST API Endpoints

| Method | Path | Description | Auth |
| --- | --- | --- | --- |
| `POST` | `/api/properties/{propertyId}/investments` | Purchase fractional units (`Idempotency-Key` header or `idempotencyKey` field; `201 Created` or `200 OK` on replay) | `INVESTOR` |
| `GET` | `/api/investments` | List authenticated investor's investments | `INVESTOR` |
| `GET` | `/api/investments/{investmentId}` | Get single investment receipt for authenticated investor | `INVESTOR` |
| `GET` | `/api/portfolio` | Get investor portfolio summary, holdings, invested amounts, and ownership percentages | `INVESTOR` |
| `GET` | `/api/portfolio/{propertyId}` | Get investor holding & ownership details for a specific property | `INVESTOR` |

---

## 6. Integration Notes & Assumptions

1. **Property `SOLD` state**: Completing a purchase that drops `availableUnits` to `0` keeps `Property.status` as `APPROVED` (and subsequent purchases fail with `InsufficientUnitsException`) rather than mutating status to `SOLD`, preserving `SOLD` for Member 4's full-property exit/sale workflow unless Member 2 explicitly introduces a `FULLY_FUNDED` state.
2. **PostgreSQL vs Test H2**: Runtime (`application.yml`) uses PostgreSQL with `hibernate.ddl-auto: update`; automated tests use H2 in `MODE=PostgreSQL` (`create-drop`) so both Member 1 and Member 3 tests run standalone without external DB setup.
