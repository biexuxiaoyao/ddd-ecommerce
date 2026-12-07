"""Run a two-region CAP policy exercise against an isolated ecommerce process."""

import json
import os
from pathlib import Path
import re
import subprocess
import tempfile
import time
from urllib.error import HTTPError, URLError
from urllib.request import ProxyHandler, Request, build_opener


HTTP = build_opener(ProxyHandler({}))
ROOT = Path(__file__).resolve().parents[2]
JAR = ROOT / "ddd-ecommerce-bootstrap/target/ddd-ecommerce-bootstrap-1.0.0.jar"


def request(port, path, method="GET", body=None):
    payload = json.dumps(body).encode() if body is not None else None
    query = Request(f"http://127.0.0.1:{port}{path}", payload,
                    {"Content-Type": "application/json"}, method=method)
    try:
        with HTTP.open(query, timeout=3) as reply:
            return reply.status, json.load(reply)
    except HTTPError as error:
        return error.code, json.load(error)


class Region:
    def __init__(self, port):
        self.port = port
        self.connected = True
        self.product_snapshot = None

    def call_authority(self, path, method="GET", body=None):
        # Inject loss of the region-to-authority link for both reads and writes.
        if not self.connected:
            raise ConnectionError("authority unreachable")
        return request(self.port, path, method, body)

    def product(self, path):
        try:
            status, body = self.call_authority(path)
            assert status == 200, body
            self.product_snapshot = body["data"]
        except (ConnectionError, URLError):
            if self.product_snapshot is None:
                raise
        return self.product_snapshot

    def order(self, command):
        try:
            return self.call_authority("/api/orders", "POST", command)
        except (ConnectionError, URLError):
            return 503, {"message": "authority unreachable"}


def wait_for_products(process, log):
    deadline = time.monotonic() + 45
    while process.poll() is None and time.monotonic() < deadline:
        match = re.search(r"Tomcat started on port (\d+)", log.read_text())
        if match:
            port = int(match.group(1))
            try:
                status, result = request(port, "/api/products")
                if status == 200 and result["data"]:
                    return port, result["data"][0]
            except URLError:
                pass
        time.sleep(0.2)
    raise RuntimeError(log.read_text())


def exercise(port, product):
    west, east = Region(port), Region(port)
    sku = product["skus"][0]["skuId"]
    product_id = product["productId"]
    detail = f"/api/products/{product_id}"

    def price(region):
        return next(entry["price"] for entry in region.product(detail)["skus"]
                    if entry["skuId"] == sku)

    old_price = price(east)
    assert price(west) == old_price
    east.connected = False
    patch_status, patch_result = west.call_authority(f"{detail}/skus/{sku}/price", "PATCH", {"price": "1.23"})
    assert patch_status == 200, patch_result
    current_price = price(west)
    assert current_price != old_price and price(east) == old_price
    print(f"AP 商品展示 · 西区 {current_price}，断链的东区 {old_price}")

    _, stock = west.call_authority(f"/api/inventory/{sku}")
    available = stock["data"]["available"]
    address = {"province": "广东省", "city": "深圳市", "district": "南山区", "detail": "实验地址"}
    item = {"productId": product_id, "skuId": sku}
    east_order = dict(address, customerId="east", items=[dict(item, quantity=1)])
    assert east.order(east_order)[0] == 503
    status, order = west.order(dict(address, customerId="west", items=[dict(item, quantity=available)]))
    assert status == 200 and order["data"], order
    print("CP 库存预占 · 东区断链时返回 503，西区确认并预占剩余库存")

    east.connected = True
    assert price(east) == current_price
    status, denied = east.order(east_order)
    assert status == 400 and "库存不足" in denied["message"], denied
    print("链路恢复 · 东区读到新价格，尝试下单时收到库存不足")


def main():
    if not JAR.is_file():
        raise SystemExit("Run mvn -DskipTests package first")
    with tempfile.TemporaryDirectory(prefix="ddd-ecommerce-cap-") as directory:
        log = Path(directory) / "ecommerce.log"
        env = {key: os.environ[key] for key in ("PATH", "JAVA_HOME", "LANG") if key in os.environ}
        with log.open("w") as output, subprocess.Popen([
            "java", "-jar", str(JAR), "--server.port=0", "--server.address=127.0.0.1",
            "--spring.profiles.active=default", "--spring.datasource.url=jdbc:h2:mem:cap-lab",
            "--spring.jpa.show-sql=false", "--app.demo.seed=true", "--app.payment.recovery.enabled=false",
        ], stdout=output, stderr=subprocess.STDOUT, cwd=directory, env=env) as process:
            try:
                exercise(*wait_for_products(process, log))
            finally:
                process.terminate()
                try:
                    process.wait(timeout=10)
                except subprocess.TimeoutExpired:
                    process.kill()


if __name__ == "__main__":
    main()
