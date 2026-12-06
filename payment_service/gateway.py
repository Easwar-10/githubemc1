from __future__ import annotations

from dataclasses import dataclass
from decimal import Decimal
from typing import Protocol


@dataclass
class GatewayResult:
    success: bool
    message: str = ""


class PaymentGateway(Protocol):
    def authorize(self, payment_method: str, amount: Decimal, currency: str) -> GatewayResult: ...
    def capture(self, payment_id: str, amount: Decimal) -> GatewayResult: ...
    def refund(self, payment_id: str, amount: Decimal) -> GatewayResult: ...


class MockGateway:
    """Simulated processor. Methods starting with 'fail_' are declined."""

    def authorize(self, payment_method: str, amount: Decimal, currency: str) -> GatewayResult:
        if payment_method.startswith("fail_"):
            return GatewayResult(False, "card_declined")
        return GatewayResult(True)

    def capture(self, payment_id: str, amount: Decimal) -> GatewayResult:
        return GatewayResult(True)

    def refund(self, payment_id: str, amount: Decimal) -> GatewayResult:
        return GatewayResult(True)
