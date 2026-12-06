import unittest
from decimal import Decimal

from payment_service import PaymentError, PaymentService, PaymentStatus


class PaymentServiceTest(unittest.TestCase):
    def setUp(self):
        self.svc = PaymentService()

    def _create(self, **kw):
        args = dict(amount="100.00", currency="usd", customer_id="cus_1", payment_method="card_visa")
        args.update(kw)
        return self.svc.create_payment(**args)

    def test_create_and_capture(self):
        p = self._create()
        self.assertEqual(p.status, PaymentStatus.CAPTURED)
        self.assertEqual(p.currency, "USD")
        self.assertEqual(p.amount, Decimal("100.00"))

    def test_authorize_then_capture(self):
        p = self._create(capture=False)
        self.assertEqual(p.status, PaymentStatus.AUTHORIZED)
        self.assertEqual(self.svc.capture_payment(p.id).status, PaymentStatus.CAPTURED)

    def test_declined(self):
        p = self._create(payment_method="fail_card")
        self.assertEqual(p.status, PaymentStatus.FAILED)
        self.assertEqual(p.failure_reason, "card_declined")

    def test_validation(self):
        for kw in [{"amount": "0"}, {"amount": "-5"}, {"amount": "abc"}, {"amount": "1.001"},
                   {"amount": "NaN"}, {"currency": "XYZ"}, {"customer_id": ""}, {"payment_method": ""}]:
            with self.subTest(kw=kw), self.assertRaises(PaymentError):
                self._create(**kw)

    def test_zero_decimal_currency(self):
        self.assertEqual(self._create(amount="500", currency="JPY").amount, Decimal("500"))
        with self.assertRaises(PaymentError):
            self._create(amount="0.5", currency="JPY")
        p = self._create(amount="500", currency="JPY")
        with self.assertRaises(PaymentError):
            self.svc.refund_payment(p.id, "0.5")

    def test_string_fields_must_be_strings(self):
        for kw in [{"currency": 840}, {"customer_id": 1}, {"payment_method": None}, {"description": 5}]:
            with self.subTest(kw=kw), self.assertRaises(PaymentError):
                self._create(**kw)

    def test_capture_flag_must_be_bool(self):
        with self.assertRaises(PaymentError):
            self._create(capture="false")

    def test_idempotency(self):
        a = self._create(idempotency_key="k1")
        b = self._create(idempotency_key="k1", amount="5")
        self.assertIs(a, b)
        self.assertEqual(len(self.svc.list_payments()), 1)

    def test_partial_and_full_refund(self):
        p = self._create()
        self.svc.refund_payment(p.id, "40")
        self.assertEqual(p.status, PaymentStatus.PARTIALLY_REFUNDED)
        self.svc.refund_payment(p.id)
        self.assertEqual(p.status, PaymentStatus.REFUNDED)
        self.assertEqual(p.refunded_amount, Decimal("100.00"))
        with self.assertRaises(PaymentError):
            self.svc.refund_payment(p.id, "1")

    def test_over_refund_rejected(self):
        p = self._create()
        with self.assertRaises(PaymentError):
            self.svc.refund_payment(p.id, "100.01")

    def test_cancel(self):
        p = self._create(capture=False)
        self.assertEqual(self.svc.cancel_payment(p.id).status, PaymentStatus.CANCELLED)
        with self.assertRaises(PaymentError):
            self.svc.capture_payment(p.id)
        with self.assertRaises(PaymentError):
            self.svc.cancel_payment(self._create().id)

    def test_not_found(self):
        with self.assertRaises(PaymentError) as ctx:
            self.svc.get_payment("pay_missing")
        self.assertEqual(ctx.exception.status_code, 404)

    def test_list_by_customer(self):
        self._create(customer_id="a")
        self._create(customer_id="b")
        self.assertEqual(len(self.svc.list_payments("a")), 1)


if __name__ == "__main__":
    unittest.main()
