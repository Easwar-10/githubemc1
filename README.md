# githubemc1

## Payment service

A dependency-free Python (3.10+) payment service with an in-memory store, a pluggable gateway (`MockGateway` by default), and a JSON HTTP API.

Features: create/authorize/capture/cancel payments, full and partial refunds, idempotency keys, amount/currency validation.

### Run

```bash
python -m payment_service --port 8000
```

### API

| Method | Path | Description |
|---|---|---|
| GET | `/health` | Health check |
| POST | `/payments` | Create payment (`amount`, `currency`, `customer_id`, `payment_method`, optional `description`, `capture`; optional `Idempotency-Key` header) |
| GET | `/payments?customer_id=...` | List payments |
| GET | `/payments/{id}` | Get payment |
| POST | `/payments/{id}/capture` | Capture an authorized payment |
| POST | `/payments/{id}/cancel` | Cancel a pending/authorized payment |
| POST | `/payments/{id}/refund` | Refund (optional `amount`, `reason`; full refund if `amount` omitted) |

Payment methods starting with `fail_` are declined by the mock gateway.

```bash
curl -X POST localhost:8000/payments -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: order-123' \
  -d '{"amount": "49.99", "currency": "USD", "customer_id": "cus_1", "payment_method": "card_visa"}'
```

### Test

```bash
python -m unittest discover -s tests -v
```
