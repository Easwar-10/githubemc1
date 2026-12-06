from __future__ import annotations

import argparse
import json
import re
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import parse_qs, urlparse

from .service import PaymentError, PaymentService

_PAYMENT = re.compile(r"^/payments/([\w-]+)$")
_ACTION = re.compile(r"^/payments/([\w-]+)/(capture|cancel|refund)$")
MAX_BODY_BYTES = 64 * 1024
REQUEST_TIMEOUT_SECONDS = 10


def make_handler(service: PaymentService):
    class Handler(BaseHTTPRequestHandler):
        timeout = REQUEST_TIMEOUT_SECONDS

        def _send(self, status: int, body) -> None:
            data = json.dumps(body).encode()
            self.send_response(status)
            self.send_header("Content-Type", "application/json")
            self.send_header("Content-Length", str(len(data)))
            self.end_headers()
            self.wfile.write(data)

        def _body(self) -> dict:
            if self.headers.get("Transfer-Encoding"):
                raise PaymentError("chunked requests are not supported; send Content-Length", 411)
            try:
                length = int(self.headers.get("Content-Length") or 0)
            except ValueError:
                raise PaymentError("invalid Content-Length")
            if length < 0:
                raise PaymentError("invalid Content-Length")
            if length > MAX_BODY_BYTES:
                raise PaymentError("request body too large", 413)
            if not length:
                return {}
            try:
                data = json.loads(self.rfile.read(length))
            except json.JSONDecodeError:
                raise PaymentError("invalid JSON body")
            if not isinstance(data, dict):
                raise PaymentError("JSON body must be an object")
            return data

        def _handle(self, fn) -> None:
            try:
                fn()
            except PaymentError as e:
                if e.status_code in (411, 413):
                    self.close_connection = True
                self._send(e.status_code, {"error": e.message})

        def do_GET(self) -> None:
            def run():
                url = urlparse(self.path)
                if url.path == "/health":
                    return self._send(200, {"status": "ok"})
                if url.path == "/payments":
                    customer = parse_qs(url.query).get("customer_id", [None])[0]
                    return self._send(
                        200, [p.to_dict() for p in service.list_payments(customer)]
                    )
                m = _PAYMENT.match(url.path)
                if m:
                    return self._send(200, service.get_payment(m.group(1)).to_dict())
                self._send(404, {"error": "not found"})

            self._handle(run)

        def do_POST(self) -> None:
            def run():
                path = urlparse(self.path).path
                body = self._body()
                if path == "/payments":
                    payment = service.create_payment(
                        amount=body.get("amount"),
                        currency=body.get("currency", ""),
                        customer_id=body.get("customer_id", ""),
                        payment_method=body.get("payment_method", ""),
                        description=body.get("description", ""),
                        capture=body.get("capture", True),
                        idempotency_key=self.headers.get("Idempotency-Key"),
                    )
                    return self._send(201, payment.to_dict())
                m = _ACTION.match(path)
                if m:
                    pid, action = m.groups()
                    if action == "capture":
                        return self._send(200, service.capture_payment(pid).to_dict())
                    if action == "cancel":
                        return self._send(200, service.cancel_payment(pid).to_dict())
                    if "amount" in body and body["amount"] is None:
                        raise PaymentError("amount must be a number")
                    refund = service.refund_payment(
                        pid, body.get("amount"), body.get("reason", "")
                    )
                    return self._send(201, refund.to_dict())
                self._send(404, {"error": "not found"})

            self._handle(run)

        def log_message(self, format, *args) -> None:
            pass

    return Handler


def create_server(host: str = "127.0.0.1", port: int = 8000, service: PaymentService | None = None):
    return ThreadingHTTPServer((host, port), make_handler(service or PaymentService()))


def main() -> None:
    parser = argparse.ArgumentParser(description="Payment service HTTP API")
    parser.add_argument("--host", default="127.0.0.1")
    parser.add_argument("--port", type=int, default=8000)
    args = parser.parse_args()
    server = create_server(args.host, args.port)
    print(f"Payment service listening on http://{args.host}:{args.port}")
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        server.shutdown()


if __name__ == "__main__":
    main()
