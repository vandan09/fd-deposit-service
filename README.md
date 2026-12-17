# FD Deposit Service

A Spring Boot service that opens fixed deposits through a bank API without ever creating a duplicate FD on retries and without losing results when the bank is slow.

The bank is faked inside the same app (under `/fake-bank`), but the service always calls it over HTTP, the same way it would call a real bank.

## Tech

Java 17, Spring Boot 3.5, Maven, Spring `RestClient`, Resilience4j (circuit breaker + retry), JUnit 5.

## Running it

```bash
mvn spring-boot:run
```

The app starts on `http://localhost:8080`.

Run the tests:

```bash
mvn test
```

The slow-bank tests wait on the 2-second timeout, so the suite takes a few seconds.

## Configuration

Everything that might change lives in `src/main/resources/application.yml`:

| Property | Default | What it does |
|---|---|---|
| `bank.base-url` | `http://localhost:${server.port}/fake-bank` | Where the bank is |
| `bank.read-timeout` | `2s` | How long we wait for the bank |
| `deposits.min-amount` | `10` | Smallest amount allowed |
| `resilience4j.circuitbreaker.instances.bank.*` | 5 failures in a row, 30s open | Circuit breaker |
| `resilience4j.retry.instances.bankStatusRead.*` | 2 attempts | Retry for the status read only |

## Sample calls

### Scenario 1: normal request

```bash
curl -i -X POST http://localhost:8080/v1/deposits \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: order-1001" \
  -H "X-Client-Id: novio" \
  -d '{"customerRef":"CUST-1001","sourceAccount":"501234567890","amount":25000,"tenureMonths":12}'
```

```
HTTP/1.1 200
{"transactionRef":"FD...","status":"SUCCESS","fdAccountNumber":"FD9000001234","reasonCode":null,"maskedSourceAccount":"XXXXXXXX7890"}
```

### Scenario 4: slow bank (amount 999)

```bash
curl -i -X POST http://localhost:8080/v1/deposits \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: order-2001" \
  -H "X-Client-Id: novio" \
  -d '{"customerRef":"CUST-1001","sourceAccount":"501234567890","amount":999,"tenureMonths":12}'
```

Returns after about 2 seconds:

```
HTTP/1.1 202
{"transactionRef":"FD...","status":"PENDING","fdAccountNumber":null,"reasonCode":null,"maskedSourceAccount":"XXXXXXXX7890"}
```

### Scenario 5: retry of scenario 4 with the same key

Run exactly the same command again:

```bash
curl -i -X POST http://localhost:8080/v1/deposits \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: order-2001" \
  -H "X-Client-Id: novio" \
  -d '{"customerRef":"CUST-1001","sourceAccount":"501234567890","amount":999,"tenureMonths":12}'
```

```
HTTP/1.1 200
{"transactionRef":"FD...","status":"SUCCESS","fdAccountNumber":"FD9000001235","reasonCode":null,"maskedSourceAccount":"XXXXXXXX7890"}
```

Same `transactionRef` as before, and the bank did not open a second FD.

You can also check a deposit by reference:

```bash
curl -i http://localhost:8080/v1/deposits/<transactionRef>
```

And the circuit breaker state:

```bash
curl http://localhost:8080/actuator/circuitbreakers
```

## How a create request works

1. Validate headers and body. All problems are reported together, one error per field.
2. Build the `transactionRef` from `X-Client-Id + ":" + Idempotency-Key`: a version 3 name-based UUID (`UUID.nameUUIDFromBytes`), dashes removed, first 18 hex characters, prefixed with `FD`. The same caller and key always produce the same reference.
3. Ask the bank's status API about that reference.
   - **Found**: return what the bank says. Create is not called.
   - **Not found**: call create.
4. Create is called once and never retried automatically.
   - Answer within 2 seconds: return it (SUCCESS or FAILED).
   - Timeout: return `202 PENDING` with the reference. The caller retries with the same key (or calls the GET endpoint), and step 3 finds the real result.
   - Bank says 409 duplicate: another request with the same key got there first, so ask the status API again and return that.

The service stores nothing. The bank is the only source of truth.

### Scenarios 4 and 5 step by step

**Scenario 4 (amount 999):**
1. Status check for the reference: bank says 404, so this is a new request.
2. Create is called. The fake bank records the FD as SUCCESS straight away, then sleeps 5 seconds before answering.
3. Our 2-second read timeout fires first. We can't know what happened, so we don't guess and we don't retry the create.
4. We answer `202 PENDING` with the reference. The timeout counts as one failure on the circuit breaker.

**Scenario 5 (same request again):**
1. Same client and key, so the same reference.
2. Status check: the bank now finds it (it was recorded before the bank started sleeping) and returns SUCCESS with the FD number.
3. We return `200 SUCCESS`. Create is not called, so there is still only one FD.

## Errors

Every error has the same shape:

```json
{
  "reasonCode": "BANK_UNAVAILABLE",
  "message": "Bank system is unavailable",
  "rejectType": "SOFT",
  "transactionRef": "FD1a2b3c4d5e6f7a8b9c",
  "errors": []
}
```

| Case | HTTP | reasonCode | rejectType |
|---|---|---|---|
| Bad input or missing header | 400 | `VALIDATION_FAILED` | HARD |
| Unknown reference on GET | 404 | `NOT_FOUND` | HARD |
| Bank down, unreachable, or circuit open | 503 | `BANK_UNAVAILABLE` | SOFT |

Insufficient funds is not an error response: it comes back as a normal `200` with `status: FAILED` and `reasonCode: INSUFFICIENT_FUNDS`, as the assignment's scenario 3 asks.

## Circuit breaker and retry

- One circuit breaker (`bank`) covers every call to the bank, both status and create. This is what lets scenario 7 answer without calling the bank at all.
- It opens after 5 failed calls in a row, where a failure is a 503 or a timeout. It stays open for 30 seconds, then lets one trial call through.
- A 404 from the status API and a 409 from create are normal answers, so the breaker ignores them.
- The status read is retried once on a connection failure (Resilience4j Retry). Create is never retried; `BankConnectorRetryTest` checks both.

## Logging

One line per `/v1` request, written by `RequestLogFilter`:

```
POST /v1/deposits transactionRef=FD5b1c... outcome=SUCCESS httpStatus=200 tookMs=34
```

Request bodies are never logged. Account numbers appear only masked (last 4 digits) in responses, and not at all in logs. The request records also override `toString()` so the account can't slip into a log line by accident.

## Tests

`DepositScenariosTest` has one test per row of the scenario table (1 to 11), plus a couple of extra checks. Other tests:

- `BankConnectorRetryTest`: status read retried once, create never retried (bonus 1)
- `CircuitBreakerActuatorTest`: breaker state on Actuator (bonus 2)
- `TransactionRefGeneratorTest`, `AccountMaskerTest`

## Assumptions

- **GET `/v1/deposits/{ref}` returns `maskedSourceAccount: null`.** The bank's status response doesn't include the source account, and the service is stateless, so there is nothing to mask.
- **If the status check itself fails** (503, timeout, or the bank is unreachable), we answer `503 BANK_UNAVAILABLE` (SOFT) and do not call create, because we don't know whether the FD already exists.
- **A 409 from create** means another request with the same key won the race. We ask the status API and return the bank's result.
- **Circuit breaker failures** are only 503s and timeouts, as written in the assignment. A connection failure still returns 503 to the caller but does not count toward the breaker.
- **Validation and not-found reason codes** are not named in the assignment, so I used `VALIDATION_FAILED` and `NOT_FOUND`.
- **`transactionRef` in an error** is filled in whenever both headers are present, and is `null` otherwise.
- **The log line** covers only `/v1` requests. The fake bank stands in for an external system, so it isn't part of our request log.
- **Amount** is read as a decimal so values like `25000.5` are rejected as "must be a whole number" instead of being silently rounded.

## What if two requests with the same key arrive at exactly the same time?

Both requests build the same `transactionRef`, both ask the status API, and both get 404. Both then call create.

The bank is what keeps this safe. It accepts the first create and answers the second with `409 DUPLICATE_TRANSACTION`, opening nothing. When our service sees the 409, it asks the status API again and returns the bank's result. Both callers end up with the same answer and only one FD exists.

One rough edge: if the first create is still in progress (for example the slow 999 case), the second request may get its 409 before the first has an answer. Here the fake bank records the FD before replying, so the status lookup still works. A real bank might not record anything until it finishes. The fix would be to return `202 PENDING` for that case instead of an error.

The other way to handle this is to stop the second request ever reaching the bank: for example, a short-lived lock per idempotency key in Redis, or a unique row in a database. The assignment asks for a stateless service with no database, so I left that to the bank.
