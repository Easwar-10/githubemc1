import json
import threading
import unittest
import urllib.error
import urllib.request

from payment_service.api import create_server


class ApiTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.server = create_server(port=0)
        cls.base = f"http://127.0.0.1:{cls.server.server_address[1]}"
        threading.Thread(target=cls.server.serve_forever, daemon=True).start()

    @classmethod
    def tearDownClass(cls):
        cls.server.shutdown()
        cls.server.server_close()

    def _req(self, method, path, body=None, headers=None):
        data = json.dumps(body).encode() if body is not None else None
        req = urllib.request.Request(self.base + path, data=data, method=method,
                                     headers={"Content-Type": "application/json", **(headers or {})})
        try:
            with urllib.request.urlopen(req) as r:
                return r.status, json.loads(r.read())
        except urllib.error.HTTPError as e:
            return e.code, json.loads(e.read())

    def test_flow(self):
        status, p = self._req("POST", "/payments", {
            "amount": "50.00", "currency": "EUR", "customer_id": "cus_api",
            "payment_method": "card_mc", "capture": False,
        }, {"Idempotency-Key": "api-1"})
        self.assertEqual((status, p["status"]), (201, "authorized"))

        status, again = self._req("POST", "/payments", {"amount": "1", "currency": "EUR",
                                  "customer_id": "x", "payment_method": "y"}, {"Idempotency-Key": "api-1"})
        self.assertEqual(again["id"], p["id"])

        self.assertEqual(self._req("POST", f"/payments/{p['id']}/capture")[1]["status"], "captured")
        status, refund = self._req("POST", f"/payments/{p['id']}/refund", {"amount": "20"})
        self.assertEqual((status, refund["amount"]), (201, "20"))
        status, got = self._req("GET", f"/payments/{p['id']}")
        self.assertEqual(got["status"], "partially_refunded")
        status, lst = self._req("GET", "/payments?customer_id=cus_api")
        self.assertEqual(len(lst), 1)

    def test_refund_rejects_null_amount(self):
        _, p = self._req("POST", "/payments", {"amount": "10", "currency": "USD",
                         "customer_id": "c", "payment_method": "m"})
        self.assertEqual(self._req("POST", f"/payments/{p['id']}/refund", {"amount": None})[0], 400)
        self.assertEqual(self._req("GET", f"/payments/{p['id']}")[1]["status"], "captured")

    def test_rejects_chunked_and_oversized_bodies(self):
        import http.client
        host, port = self.server.server_address
        conn = http.client.HTTPConnection(host, port)
        conn.putrequest("POST", "/payments")
        conn.putheader("Transfer-Encoding", "chunked")
        conn.endheaders()
        conn.send(b"0\r\n\r\n")
        self.assertEqual(conn.getresponse().status, 411)
        conn.close()
        conn = http.client.HTTPConnection(host, port)
        conn.putrequest("POST", "/payments")
        conn.putheader("Content-Length", str(10 * 1024 * 1024))
        conn.endheaders()
        self.assertEqual(conn.getresponse().status, 413)
        conn.close()

    def test_errors(self):
        self.assertEqual(self._req("POST", "/payments", {"amount": "-1"})[0], 400)
        self.assertEqual(self._req("GET", "/payments/pay_nope")[0], 404)
        self.assertEqual(self._req("GET", "/health"), (200, {"status": "ok"}))


if __name__ == "__main__":
    unittest.main()
