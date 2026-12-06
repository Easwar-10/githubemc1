# githubemc1

## Payment service (Java 17, Spring Boot 4)

REST payment service with an in-memory store and a pluggable `PaymentGateway` (`MockPaymentGateway` by default).

Features: create/authorize/capture/cancel payments, full and partial refunds, `Idempotency-Key` support, per-currency amount validation (e.g. no fractional JPY).

### Run

```bash
./mvnw spring-boot:run        # http://localhost:8080
./mvnw test
```

### API

| Method | Path | Description |
|---|---|---|
| POST | `/api/payments` | Create payment. Body: `amount`, `currency`, `customerId`, `paymentMethod`, optional `description`, `capture` (default `true`). Optional `Idempotency-Key` header |
| GET | `/api/payments?customerId=...` | List payments |
| GET | `/api/payments/{id}` | Get payment |
| POST | `/api/payments/{id}/capture` | Capture an authorized payment |
| POST | `/api/payments/{id}/cancel` | Cancel a pending/authorized payment |
| POST | `/api/payments/{id}/refunds` | Refund. Body: `amount`, optional `reason` |

Supported currencies: USD, EUR, GBP, INR, JPY. Payment methods starting with `fail_` are declined by the mock gateway. JSON scalars are not coerced (send `amount` as a number and `capture` as a boolean).

```bash
curl -X POST localhost:8080/api/payments -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: order-123' \
  -d '{"amount": 49.99, "currency": "USD", "customerId": "cus_1", "paymentMethod": "card_visa"}'
```
