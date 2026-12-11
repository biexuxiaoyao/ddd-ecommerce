"""Cut one ecommerce node's real Docker link to the database while serving its regional cache."""

import contextlib
from http.client import HTTPConnection
import json
from pathlib import Path
import subprocess
import time
from uuid import uuid4


ROOT = Path(__file__).resolve().parents[2]
JAR = ROOT / "ddd-ecommerce-bootstrap/target/ddd-ecommerce-bootstrap-1.0.0.jar"


def docker(*args):
    return subprocess.check_output(["docker", *args], stderr=subprocess.STDOUT, text=True).strip()


def cleanup_docker(*args):
    subprocess.run(["docker", *args], stderr=subprocess.DEVNULL, stdout=subprocess.DEVNULL, check=False)


def wait_for(check, seconds=60):
    deadline = time.monotonic() + seconds
    while time.monotonic() < deadline:
        try:
            if result := check():
                return result
        except (OSError, subprocess.CalledProcessError):
            pass
        time.sleep(0.2)
    raise TimeoutError("等待隔离实验状态超时")


def call(port, method, path, body=None, request_id=None):
    headers = {"Content-Type": "application/json"}
    if request_id is not None:
        headers["Idempotency-Key"] = request_id
    content = json.dumps(body) if body is not None else None
    with contextlib.closing(HTTPConnection("127.0.0.1", port, timeout=8)) as connection:
        connection.request(method, path, content, headers)
        reply = connection.getresponse()
        response = reply.read()
        return reply.status, json.loads(response) if response else None


def ok(port, method, path, body=None, request_id=None):
    status, payload = call(port, method, path, body, request_id)
    assert status == 200 and payload["code"] == 0, (status, payload)
    return payload["data"]


def run():
    token = uuid4().hex[:8]
    password = uuid4().hex
    name = f"ddd-ecommerce-cap-{token}"
    logs = []
    with contextlib.ExitStack() as cleanup:
        def make_network(role):
            network = f"{name}-{role}"
            docker("network", "create", network)
            cleanup.callback(cleanup_docker, "network", "rm", network)
            return network

        authority, west, east = (make_network(role) for role in ("authority", "west", "east"))

        def start(*arguments):
            container = docker("run", "-d", "--label", f"codex.task={name}", *arguments)
            cleanup.callback(cleanup_docker, "rm", "-fv", container)
            return container

        pg = start("--network", authority, "--network-alias", "authority-db",
                   "-e", "POSTGRES_DB=ddd_ecommerce_test_cap_network", "-e", "POSTGRES_USER=cap",
                   "-e", f"POSTGRES_PASSWORD={password}", "postgres:16-alpine")

        def sql(query):
            return docker("exec", pg, "psql", "-XAt", "-v", "ON_ERROR_STOP=1", "-U", "cap",
                          "-d", "ddd_ecommerce_test_cap_network", "-c", query)

        wait_for(lambda: sql("SELECT 1") == "1")
        for region in (west, east):
            start("--network", region, "--network-alias", "cache", "redis:7.4-alpine")

        def app(region, seed):
            node = start("--network", f"name={region},gw-priority=1", "--network", authority,
                         "-p", "127.0.0.1::8080", "-v", f"{JAR}:/cap-lab.jar:ro",
                         "-e", "POSTGRES_URL=jdbc:postgresql://authority-db:5432/ddd_ecommerce_test_cap_network"
                               "?connectTimeout=1&socketTimeout=2",
                         "-e", "POSTGRES_USER=cap", "-e", f"POSTGRES_PASSWORD={password}",
                         "-e", "REDIS_HOST=cache", "-e", f"CATALOG_CACHE_NAMESPACE={name}:{region}",
                         "--entrypoint", "java", "apache/kafka:3.9.1", "-jar", "/cap-lab.jar",
                         "--spring.profiles.active=postgres,redis", f"--app.demo.seed={str(seed).lower()}",
                         "--app.payment.recovery.enabled=false", "--spring.datasource.hikari.connection-timeout=1500")
            logs.append(node)
            port = int(docker("port", node, "8080/tcp").rsplit(":", 1)[-1])
            def ready():
                status, response = call(port, "GET", "/api/products")
                return status == 200 and response["data"]

            wait_for(ready)
            return node, port

        def price(port):
            product = ok(port, "GET", "/api/products/P1")
            return next(sku["price"] for sku in product["skus"] if sku["skuId"] == "S1")

        def order(port, buyer):
            return call(port, "POST", "/api/orders", {
                "customerId": buyer, "province": "广东省", "city": "深圳市", "district": "南山区",
                "detail": "断链实验", "items": [{"productId": "P1", "skuId": "S1", "quantity": 1}],
            }, request_id=f"{token}-{buyer}")

        try:
            west_node, west_port = app(west, True)
            east_node, east_port = app(east, False)
            sql("UPDATE t_inventory SET available = 2 WHERE sku_id = 'S1'")
            original_price = price(east_port)
            docker("network", "disconnect", authority, east_node)
            ok(west_port, "PATCH", "/api/products/P1/skus/S1/price", {"price": "10.00"})
            assert price(west_port) == "¥10.00" and price(east_port) == original_price
            status, response = order(east_port, "east-disconnected")
            assert status == 503, (status, response)
            assert sql("SELECT count(*) FROM t_order") == "0"
            status, _ = order(west_port, "west")
            assert status == 200
            print("实际断链 · 东区旧价可读但无法确认下单，西区可读新价并预占库存", flush=True)

            docker("network", "connect", authority, east_node)
            docker("stop", west_node)
            def write_through_east():
                status, body = order(east_port, "east-recovered")
                if status == 503:
                    return None
                assert status == 200, (status, body)
                return body["data"]

            order_id = wait_for(write_through_east)
            assert ok(east_port, "GET", f"/api/orders/{order_id}")["totalAmount"] == "¥10.00"
            assert sql("SELECT available, locked FROM t_inventory WHERE sku_id = 'S1'") == "0|2"
            assert order(east_port, "east-third")[0] == 400
            print("恢复链路并停止西区 JVM · 东区接续写入，以权威新价成交，库存只预占两件", flush=True)
            wait_for(lambda: price(east_port) == "¥10.00", seconds=80)
            print("东区缓存 TTL 到期 · 商品展示也回读新价", flush=True)
        except BaseException:
            for node in logs:
                log = docker("logs", "--tail", "24", node).replace(password, "[redacted]")
                print(log)
            raise


if __name__ == "__main__":
    if not JAR.is_file():
        raise SystemExit("Run mvn -DskipTests package first")
    run()
