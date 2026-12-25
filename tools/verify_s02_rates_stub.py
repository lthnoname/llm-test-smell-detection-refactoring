"""Diagnostic only: test S02 with an in-process HTTP fixture on loopback."""
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
import os
import subprocess
import sys
from threading import Thread
from urllib.parse import parse_qs, urlparse

from run_refactoring_study import ROOT


class RatesHandler(BaseHTTPRequestHandler):
    def do_GET(self):
        url = urlparse(self.path)
        base = parse_qs(url.query).get("base", ["USD"])[0]
        if url.path != "/latest" or base not in ("USD", "EUR", "RUB"):
            self.send_error(404)
            return
        body = json.dumps({"base": base, "rates": {"USD": 1, "EUR": 0.9, "RUB": 80}}).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def log_message(self, *_):
        pass


def main():
    with ThreadingHTTPServer(("127.0.0.1", 0), RatesHandler) as server:
        thread = Thread(target=server.serve_forever, daemon=True)
        thread.start()
        try:
            env = os.environ.copy()
            env["RATES_URL"] = f"http://127.0.0.1:{server.server_port}"
            subprocess.run([sys.executable, "tools/verify_refactoring_study.py", "--run-id",
                            "refactor-20261225-02", "--projects", "S02", "--cases", "S02-060",
                            "--tag", "diagnostic-S02-local-rates", "--timeout", "900"],
                           cwd=ROOT, env=env, check=True)
        finally:
            server.shutdown()
            thread.join()


if __name__ == "__main__":
    main()
