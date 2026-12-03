# Wallet, Ledger, Sale & Payout Module (Member 4)

Implements the `WalletService` contract that Member 3 defined. Integrated into the team's existing
Spring Boot project, using its Flyway migrations, `PortalException` hierarchy, `GlobalExceptionHandler`,
`CurrentInvestorProvider` and the Member 2/3 `Property` and `Holding` entities.

## Packages

| Package | Contents |
| --- | --- |
| `wallet` | `Wallet`, `WalletRepository`, `WalletService` (Member 3 contract), `WalletServiceImpl`, `WalletAccountService`, `MoneyRules`, `WalletController` |
| `ledger` | `LedgerEntry`, `LedgerEntryType`, `LedgerEntryRepository`, `LedgerService`, `LedgerController` |
| `sale` | `PropertySale`, `PropertySaleRepository`, `SaleService`, `SaleController` |
| `payout` | `Payout`, `PayoutRepository`, `PayoutCalculator` (pure), `OwnershipShare`, `PayoutAllocation` |

## Endpoints

| Method | Path | Role | Behaviour |
| --- | --- | --- | --- |
| GET | `/api/wallet` | INVESTOR | Own wallet. Created with zero balance on first call. |
| POST | `/api/wallet/deposit` | INVESTOR | Body `{"amount": 50000}`. Amount must be positive with at most 2 decimals. |
| GET | `/api/wallet/ledger?page=0&size=20` | INVESTOR | Own ledger only, newest first. |
| POST | `/api/properties/{propertyId}/sales` | ADMIN | Requires `Idempotency-Key`. Body `{"salePrice": 120000}`. 201 when settled, 200 on identical replay. |

The investor is resolved by `CurrentInvestorProvider`. No user id is accepted from the client.

## Integration points

**Member 2 (Property).** `SaleService` calls `PropertyRepository.findByIdForUpdate`, the same
pessimistic lock Member 3 uses. Eligibility is `status = APPROVED` and `availableUnits = 0`. On
settlement it sets `status = SOLD`, which Member 4 owns.

**Member 3 (Investment and Holding).** `InvestmentService` calls `WalletService.debitForInvestment`
unchanged, inside its own transaction. The sale reads `HoldingRepository.findByPropertyIdOrderByIdAsc`
and uses `unitsOwned` for ownership. Zero-unit rows are ignored.

**Member 1 (Security).** Investor endpoints use `CurrentInvestorProvider`. Sale endpoints use
`@PreAuthorize("hasRole('ADMIN')")`, enforced by the existing `@EnableMethodSecurity`.

## Financial rules

- All money is `BigDecimal` at scale 2 and stored as `NUMERIC(19,2)`.
- Payouts are computed from persisted holdings with the largest-remainder method. Each investor gets
  a cent-truncated share, leftover cents go to the largest discarded fractions, and ties go to the lower
  investor id. Allocations always sum exactly to the sale price.
- A sale requires every unit to be held (`holdings sum = total_units`). Otherwise the unsold share would
  have no owner.
- Idempotency: `property_sales.idempotency_key` is unique. An identical retry returns the stored result.
  Reusing a key with different parameters returns 409 `IDEMPOTENCY_KEY_CONFLICT`.
- Double sale: `property_sales.property_id` is unique, and the property row is locked before any check.
- Ledger: `(wallet_id, entry_type, reference_id)` is unique. A settlement cannot be credited twice.
- Lock order is property, then wallet. Member 3's purchase and Member 4's sale follow the same order.

## Errors

All errors extend `PortalException` and are formatted by the existing `GlobalExceptionHandler`.

| Code | Status | When |
| --- | --- | --- |
| `INSUFFICIENT_BALANCE` | 422 | Debit larger than balance (existing class) |
| `INVALID_AMOUNT`, `INVALID_REFERENCE`, `IDEMPOTENCY_KEY_REQUIRED`, `INVALID_IDEMPOTENCY_KEY` | 400 | Input validation |
| `PROPERTY_NOT_SALEABLE` | 422 | Not APPROVED, or units still available |
| `PROPERTY_ALREADY_SOLD` | 409 | Sold by an earlier sale |
| `DUPLICATE_SETTLEMENT` | 409 | Settlement reference already credited |
| `NO_VALID_HOLDINGS`, `PROPERTY_NOT_FULLY_SUBSCRIBED`, `DUPLICATE_HOLDING`, `SALE_PRICE_TOO_SMALL`, `INVALID_PROPERTY_UNITS` | 422 | Payout calculation |
| `IDEMPOTENCY_KEY_CONFLICT` | 409 | Key reused with different sale parameters (existing class) |
