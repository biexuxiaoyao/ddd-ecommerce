"""Exercise TCC success, replay, crash recovery, empty rollback and suspension prevention."""

from contextlib import ExitStack, closing
from http.client import HTTPConnection
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
from threading import Thread
import time
from uuid import uuid4


ROOT = Path(__file__).resolve().parents[2]
JAR = ROOT / "ddd-ecommerce-tcc-lab/target/ddd-ecommerce-tcc-lab-1.0.0.jar"


def eventually(action, seconds=15):
    deadline = time.monotonic() + seconds
    while time.monotonic() < deadline:
        if result := action():
            return result
        time.sleep(0.1)
    raise TimeoutError("等待实验结果超时")


def request(port, path, method="GET", payload=None):
    with closing(HTTPConnection("127.0.0.1", port, timeout=3)) as connection:
        body = json.dumps(payload) if payload is not None else None
        connection.request(method, path, body, {"Content-Type": "application/json"})
        reply = connection.getresponse()
        content = reply.read()
        return reply.status, json.loads(content) if content else None


def launch(cleanup, directory, profile, label, *flags):
    log = directory / f"{label}.log"
    env = {key: os.environ[key] for key in ("PATH", "JAVA_HOME", "LANG") if key in os.environ}
    with log.open("w") as output:
        process = subprocess.Popen([
            "java", "-jar", str(JAR), f"--spring.profiles.active={profile}", "--server.port=0", *flags,
        ], stdout=output, stderr=subprocess.STDOUT, cwd=directory, env=env)

    def stop():
        if process.poll() is None:
            process.terminate()
            try:
                process.wait(timeout=10)
            except subprocess.TimeoutExpired:
                process.kill()
                process.wait()

    cleanup.callback(stop)

    def ready():
        output = log.read_text()
        if process.poll() is not None:
            raise RuntimeError(output)
        if "Started TccLabApplication" in output:
            return int(re.search(r"Tomcat started on port (\d+)", output).group(1))
        return None

    return process, eventually(ready, seconds=40)


class WalletProxy(BaseHTTPRequestHandler):
    def do_PUT(self):
        payload = self.read_payload()
        if self.server.block_confirm and self.path.endswith("/confirm"):
            self.send_response(503)
        else:
            status, _ = request(self.server.wallet_port, self.path, "PUT", payload)
            lost_try = self.server.drop_try_reply and self.path.endswith("/try") and status == 204
            self.send_response(503 if lost_try else status)
        self.end_headers()

    def read_payload(self):
        if self.headers.get("Transfer-Encoding") != "chunked":
            return json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        chunks = []
        while size := int(self.rfile.readline().split(b";", 1)[0], 16):
            chunks.append(self.rfile.read(size))
            self.rfile.read(2)
        return json.loads(b"".join(chunks))

    def log_message(self, *_):
        pass


def resource(port):
    status, body = request(port, "/internal/tcc/resource")
    assert status == 200, body
    return body


def main():
    if not JAR.is_file():
        raise SystemExit("Run mvn -DskipTests package first")
    with tempfile.TemporaryDirectory(prefix="ddd-ecommerce-tcc-") as directory, ExitStack() as cleanup:
        directory = Path(directory)
        _, inventory = launch(cleanup, directory, "inventory", "inventory")
        _, wallet = launch(cleanup, directory, "wallet", "wallet")
        proxy = cleanup.enter_context(ThreadingHTTPServer(("127.0.0.1", 0), WalletProxy))
        proxy.wallet_port = wallet
        proxy.block_confirm = True
        proxy.drop_try_reply = False
        Thread(target=proxy.serve_forever, daemon=True).start()
        cleanup.callback(proxy.shutdown)
        flags = [f"--app.tcc.inventory-url=http://127.0.0.1:{inventory}",
                 f"--app.tcc.wallet-url=http://127.0.0.1:{proxy.server_port}",
                 "--app.tcc.try-window=PT5S", "--app.tcc.poll-ms=150"]
        coordinator, port = launch(cleanup, directory, "coordinator", "coordinator-before", *flags)

        def start(stock, wallet_cents):
            path = f"/api/tcc/transactions/{uuid4()}"
            status, body = request(port, path, "PUT", {"stock": stock, "walletCents": wallet_cents})
            assert status == 202, body
            return path

        def state(path):
            status, body = request(port, path)
            assert status == 200, body
            return body["status"]

        purchase = start(2, 250)
        eventually(lambda: state(purchase) == "CONFIRMING" and resource(inventory)["consumed"] == 2)
        assert resource(wallet)["frozen"] == 250
        coordinator.kill()
        coordinator.wait(timeout=10)
        proxy.block_confirm = False
        _, port = launch(cleanup, directory, "coordinator", "coordinator-after", *flags)
        eventually(lambda: state(purchase) == "CONFIRMED")
        assert request(port, purchase, "PUT", {"stock": 2, "walletCents": 250})[1]["status"] == "CONFIRMED"
        assert request(port, purchase, "PUT", {"stock": 1, "walletCents": 250})[0] == 409
        assert resource(inventory) == {"available": 8, "frozen": 0, "consumed": 2}
        assert resource(wallet) == {"available": 9750, "frozen": 0, "consumed": 250}
        print("协调器崩溃恢复 · 确认继续执行，两边均只核销一次")

        rejected = start(3, 10001)
        eventually(lambda: state(rejected) == "CANCELLED")
        assert resource(inventory)["available"] == 8
        # Use an amount the wallet can cover, so a 409 can only come from the tombstone.
        late_branch = f"/internal/tcc/{uuid4()}"
        for _ in range(2):
            assert request(wallet, f"{late_branch}/cancel", "PUT", {"amount": 25})[0] == 204
        assert request(wallet, f"{late_branch}/try", "PUT", {"amount": 25})[0] == 409
        assert resource(wallet) == {"available": 9750, "frozen": 0, "consumed": 250}
        print("余额不足 · 库存释放，钱包空回滚可重放并拒绝迟到 Try")

        proxy.drop_try_reply = True
        unknown = start(1, 75)
        eventually(lambda: resource(wallet)["frozen"] == 75)
        eventually(lambda: state(unknown) == "CANCELLED")
        assert resource(inventory) == {"available": 8, "frozen": 0, "consumed": 2}
        assert resource(wallet) == {"available": 9750, "frozen": 0, "consumed": 250}
        print("Try 响应丢失 · 截止后回滚，两边已冻结的资源都释放")


if __name__ == "__main__":
    main()
