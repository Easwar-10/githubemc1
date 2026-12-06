from __future__ import annotations

import threading
from decimal import Decimal, InvalidOperation

from .gateway import MockGateway, PaymentGateway
from .models import Payment, PaymentStatus, Refund

SUPPORTED_CURRENCIES = {"USD", "EUR", "GBP", "INR", "JPY"}
ZERO_DECIMAL_CURRENCIES = {"JPY"}
MAX_AMOUNT = Decimal("1000000")


class PaymentError(Exception):
    def __init__(self, message: str, status_code: int = 400):
        super().__init__(message)
        self.message = message
        self.status_code = status_code


class PaymentService:
    def __init__(self, gateway: PaymentGateway | None = None):
        self._gateway = gateway or MockGateway()
        self._payments: dict[str, Payment] = {}
        self._idempotency: dict[str, str] = {}
        self._lock = threading.RLock()

    @staticmethod
    def _parse_amount(value, currency: str) -> Decimal:
        try:
            amount = Decimal(str(value))
        except (InvalidOperation, ValueError, TypeError):
            raise PaymentError("amount must be a number")
        if not amount.is_finite() or amount <= 0:
            raise PaymentError("amount must be greater than 0")
        if amount > MAX_AMOUNT:
            raise PaymentError(f"amount must not exceed {MAX_AMOUNT}")
        places = 0 if currency in ZERO_DECIMAL_CURRENCIES else 2
        if amount != amount.quantize(Decimal(1).scaleb(-places)):
            raise PaymentError(f"amount must have at most {places} decimal places for {currency}")
        return amount

    def create_payment(
        self,
        amount,
        currency: str,
        customer_id: str,
        payment_method: str,
        description: str = "",
        capture: bool = True,
        idempotency_key: str | None = None,
    ) -> Payment:
        with self._lock:
            if idempotency_key and idempotency_key in self._idempotency:
                return self._payments[self._idempotency[idempotency_key]]

            for name, value in (("currency", currency), ("customer_id", customer_id),
                                ("payment_method", payment_method), ("description", description)):
                if not isinstance(value, str):
                    raise PaymentError(f"{name} must be a string")
            currency = currency.upper()
            if currency not in SUPPORTED_CURRENCIES:
                raise PaymentError(f"unsupported currency: {currency or '<empty>'}")
            parsed = self._parse_amount(amount, currency)
            if not customer_id:
                raise PaymentError("customer_id is required")
            if not payment_method:
                raise PaymentError("payment_method is required")
            if not isinstance(capture, bool):
                raise PaymentError("capture must be a boolean")

            payment = Payment(
                amount=parsed,
                currency=currency,
                customer_id=customer_id,
                payment_method=payment_method,
                description=description,
            )

            result = self._gateway.authorize(payment_method, parsed, currency)
            if not result.success:
                payment.status = PaymentStatus.FAILED
                payment.failure_reason = result.message
            else:
                payment.status = PaymentStatus.AUTHORIZED
                if capture:
                    self._capture(payment)

            self._payments[payment.id] = payment
            if idempotency_key:
                self._idempotency[idempotency_key] = payment.id
            return payment

    def get_payment(self, payment_id: str) -> Payment:
        payment = self._payments.get(payment_id)
        if payment is None:
            raise PaymentError(f"payment not found: {payment_id}", 404)
        return payment

    def list_payments(self, customer_id: str | None = None) -> list[Payment]:
        payments = list(self._payments.values())
        if customer_id:
            payments = [p for p in payments if p.customer_id == customer_id]
        return payments

    def capture_payment(self, payment_id: str) -> Payment:
        with self._lock:
            payment = self.get_payment(payment_id)
            if payment.status != PaymentStatus.AUTHORIZED:
                raise PaymentError(f"cannot capture payment in status {payment.status.value}", 409)
            self._capture(payment)
            return payment

    def _capture(self, payment: Payment) -> None:
        result = self._gateway.capture(payment.id, payment.amount)
        if not result.success:
            payment.status = PaymentStatus.FAILED
            payment.failure_reason = result.message
        else:
            payment.status = PaymentStatus.CAPTURED
        payment.touch()

    def cancel_payment(self, payment_id: str) -> Payment:
        with self._lock:
            payment = self.get_payment(payment_id)
            if payment.status not in (PaymentStatus.PENDING, PaymentStatus.AUTHORIZED):
                raise PaymentError(f"cannot cancel payment in status {payment.status.value}", 409)
            payment.status = PaymentStatus.CANCELLED
            payment.touch()
            return payment

    def refund_payment(self, payment_id: str, amount=None, reason: str = "") -> Refund:
        with self._lock:
            payment = self.get_payment(payment_id)
            if payment.status not in (PaymentStatus.CAPTURED, PaymentStatus.PARTIALLY_REFUNDED):
                raise PaymentError(f"cannot refund payment in status {payment.status.value}", 409)
            refund_amount = payment.refundable_amount if amount is None else self._parse_amount(amount, payment.currency)
            if refund_amount > payment.refundable_amount:
                raise PaymentError(
                    f"refund amount exceeds refundable amount {payment.refundable_amount}"
                )
            result = self._gateway.refund(payment.id, refund_amount)
            if not result.success:
                raise PaymentError(f"refund failed: {result.message}", 502)

            refund = Refund(payment_id=payment.id, amount=refund_amount, reason=reason)
            payment.refunds.append(refund)
            payment.refunded_amount += refund_amount
            payment.status = (
                PaymentStatus.REFUNDED
                if payment.refundable_amount == 0
                else PaymentStatus.PARTIALLY_REFUNDED
            )
            payment.touch()
            return refund
