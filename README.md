# Splitwise Clone (Spring Boot 3, Java 17, PostgreSQL)

Group expense splitting with settlements, simplified debts, audit history and concurrency-safe balances.

## Run it

```bash
docker compose up --build
```

- API: http://localhost:8080
- Swagger UI: http://localhost:8080/swagger-ui.html (click **Authorize** and paste the JWT from `/api/auth/login`)
- Health: http://localhost:8080/actuator/health

Local dev without Docker for the app: start only the DB (`docker compose up db`) and run `mvn spring-boot:run`.

Tests: `mvn test` (the integration test uses Testcontainers, so Docker must be running).

## Quick tour

```bash
# register two users
curl -s localhost:8080/api/auth/register -H 'Content-Type: application/json' \
  -d '{"name":"Alice","email":"alice@x.com","password":"password123"}'
curl -s localhost:8080/api/auth/register -H 'Content-Type: application/json' \
  -d '{"name":"Bob","email":"bob@x.com","password":"password123"}'

TOKEN=<token from the response>
curl -s localhost:8080/api/groups -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' -d '{"name":"Goa Trip"}'
curl -s localhost:8080/api/groups/1/members -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' -d '{"email":"bob@x.com"}'

# Rs.100 split equally, safe to retry thanks to Idempotency-Key
curl -s localhost:8080/api/groups/1/expenses -H "Authorization: Bearer $TOKEN" -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: dinner-001' \
  -d '{"description":"Dinner","amount":100.00,"paidBy":1,"splitType":"EQUAL","splits":[{"userId":1},{"userId":2}]}'

curl -s localhost:8080/api/groups/1/balances            -H "Authorization: Bearer $TOKEN"
curl -s localhost:8080/api/groups/1/balances/simplified -H "Authorization: Bearer $TOKEN"
```

Split inputs: `EQUAL` ignores `value`; `EXACT` uses `value` as the amount; `PERCENTAGE` uses `value` as the percent (must total 100).

## Endpoints

| Area | Endpoints |
|---|---|
| Auth | `POST /api/auth/register`, `POST /api/auth/login` |
| Groups | `POST/GET /api/groups`, `GET/PUT/DELETE /api/groups/{id}` |
| Members | `GET/POST /api/groups/{id}/members`, `DELETE /api/groups/{id}/members/{userId}`, `PUT .../{userId}/role` |
| Expenses | `POST/GET /api/groups/{id}/expenses`, `GET/PUT/DELETE .../expenses/{expenseId}`. Filters: `paidBy, from, to, minAmount, maxAmount, q, page, size, sort` |
| Settlements | `POST/GET /api/groups/{id}/settlements` (`involvingUserId` filter) |
| Balances | `GET /api/groups/{id}/balances`, `GET /api/groups/{id}/balances/simplified` |
| Audit | `GET /api/groups/{id}/activity` |
| Me | `GET /api/me/expenses`, `GET /api/me/balances` |

## Design decisions (where each Tier 3 item lives)

| Requirement | Implementation |
|---|---|
| Money precision | `BigDecimal` with scale 2 everywhere, `numeric(19,2)` columns, `@Digits` validation |
| Leftover paise | `SplitCalculator`: shares round down, remaining paise go one each to participants in ascending userId order (Rs.100 / 3 = 33.34, 33.33, 33.33). Shares always sum to the total exactly |
| Transactions | `ExpenseService.create/update/delete` are single `@Transactional` units: expense, splits, balance updates, idempotency record and audit row commit together or not at all |
| Concurrency | `BalanceLedger` locks affected `member_balances` rows with `SELECT ... FOR UPDATE` in userId order (no deadlocks). `@Version` on `Expense` and `MemberBalance` gives optimistic locking, and conflicts surface as HTTP 409 |
| Idempotency | `Idempotency-Key` header on `POST /expenses`. Unique `(user_id, idem_key)`. Same key + same payload returns the original expense, same key + different payload returns 409 |
| Balances without re-scanning | `member_balances` is updated incrementally on every expense/settlement change. Reads are one indexed query |
| Debt simplification | `DebtSimplifier`: greedy biggest-debtor vs biggest-creditor on net balances, at most n-1 payments |
| Audit history | `activity_log` rows for group, member, expense and settlement actions, written in the same transaction |
| Authorization | Non-members get 404 for a group. Admins manage group, members and roles. Expense edit/delete is creator or admin |
| Errors | `GlobalExceptionHandler` returns one JSON shape: `{timestamp,status,error,message,fieldErrors}` |
| Schema | Flyway `V1__init.sql` with foreign keys (cascades), unique constraints, check constraints and indexes. Hibernate only validates |

Balance sign convention: positive = the member is owed money, negative = the member owes money. A settlement
"payer paid payee X" adds X to the payer and subtracts X from the payee.

## Rules worth knowing

- Deleting an expense is a soft delete (history stays auditable) and reverses its effect on balances.
- A member can't be removed, and a group can't be deleted, while balances are unsettled. The last admin can't leave.
- Settlements can only be recorded by the payer or the payee.
- Set `JWT_SECRET` (32+ chars) in any real deployment.

## Ideas to extend

Refresh tokens, email invitations for unregistered users, multi-currency, recurring expenses, receipts upload, idempotency for settlements, key expiry cleanup job.
