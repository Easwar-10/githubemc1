from __future__ import annotations

import uuid
from dataclasses import asdict, dataclass, field
from datetime import datetime, timezone
from decimal import Decimal
from enum import Enum


class PaymentStatus(str, Enum):
    PENDING = "pending"
    AUTHORIZED = "authorized"
    CAPTURED = "captured"
    FAILED = "failed"
    CANCELLED = "cancelled"
    REFUNDED = "refunded"
    PARTIALLY_REFUNDED = "partially_refunded"


def _now() -> str:
    return datetime.now(timezone.utc).isoformat()


@dataclass
class Refund:
    payment_id: str
    amount: Decimal
    reason: str = ""
    id: str = field(default_factory=lambda: f"re_{uuid.uuid4().hex[:16]}")
    created_at: str = field(default_factory=_now)

    def to_dict(self) -> dict:
        data = asdict(self)
        data["amount"] = str(self.amount)
        return data


@dataclass
class Payment:
    amount: Decimal
    currency: str
    customer_id: str
    payment_method: str
    description: str = ""
    status: PaymentStatus = PaymentStatus.PENDING
    refunded_amount: Decimal = Decimal("0")
    failure_reason: str | None = None
    id: str = field(default_factory=lambda: f"pay_{uuid.uuid4().hex[:16]}")
    created_at: str = field(default_factory=_now)
    updated_at: str = field(default_factory=_now)
    refunds: list[Refund] = field(default_factory=list)

    @property
    def refundable_amount(self) -> Decimal:
        return self.amount - self.refunded_amount

    def touch(self) -> None:
        self.updated_at = _now()

    def to_dict(self) -> dict:
        return {
            "id": self.id,
            "amount": str(self.amount),
            "currency": self.currency,
            "customer_id": self.customer_id,
            "payment_method": self.payment_method,
            "description": self.description,
            "status": self.status.value,
            "refunded_amount": str(self.refunded_amount),
            "failure_reason": self.failure_reason,
            "created_at": self.created_at,
            "updated_at": self.updated_at,
            "refunds": [r.to_dict() for r in self.refunds],
        }
