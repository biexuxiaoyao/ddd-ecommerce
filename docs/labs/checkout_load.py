"""Measure checkout and payment against a disposable PostgreSQL container."""

import argparse
from concurrent.futures import ThreadPoolExecutor
from contextlib import closing
from http.client import HTTPConnection
import json
import math
import os
from pathlib import Path
import re
import subprocess
import tempfile
import time
from uuid import uuid4


ROOT = Path(__file__).resolve().parents[2]
JAR = ROOT / "ddd-ecommerce-bootstrap/target/ddd-ecommerce-bootstrap-1.0.0.jar"
DATABASE = "ddd_ecommerce_test_load"
DEMO_ITEMS = (("P1", "S1"), ("P1", "S2"), ("P2", "S3"), ("P3", "S4"))


def command(*args):
    return subprocess.check_output(args, text=True, stderr=subprocess.STDOUT).strip()


def await_ready(check, timeout=45):
    deadline = time.monotonic() + timeout
    while time.monotonic() < deadline:
        try:
            if result := check():
                return result
        except (OSError, subprocess.CalledProcessError):
            pass
        time.sleep(0.2)
    raise TimeoutError("等待隔离环境就绪超时")


def call(connection, method, path, payload=None, headers=None):
    body = json.dumps(payload) if payload is not None else None
    started = time.perf_counter()
    connection.request(method, path, body, {"Content-Type": "application/json"} | (headers or {}))
    reply = connection.getresponse()
    data = json.loads(reply.read())
    if reply.status == 429 and int(reply.getheader("Retry-After", "0")) < 1:
        raise RuntimeError("429 缺少有效的 Retry-After")
    elapsed = (time.perf_counter() - started) * 1000
    return reply.status, data, elapsed


def purchase(port, buyer, product, sku):
    with closing(HTTPConnection("127.0.0.1", port, timeout=10)) as connection:
        trace = uuid4().hex
        headers = {"traceparent": f"00-{trace}-{trace[:16]}-01"}
        status, result, checkout_ms = call(connection, "POST", "/api/orders", {
            "customerId": buyer,
            "province": "广东省", "city": "深圳市", "district": "南山区", "detail": "压测地址",
            "items": [{"productId": product, "skuId": sku, "quantity": 1}],
        }, headers | {"Idempotency-Key": buyer})
        if status == 400 and "库存不足" in result["message"]:
            return "out_of_stock", checkout_ms, None
        if status == 429:
            return "checkout_limited", checkout_ms, None
        if status != 200 or result["code"] != 0:
            raise RuntimeError(f"下单返回 {status} {result}")
        status, paid, payment_ms = call(connection, "POST", "/api/payments", {
            "orderId": result["data"], "channel": "ALIPAY",
        }, headers)
        if status == 429:
            return "payment_limited", checkout_ms, payment_ms
        if status != 200 or paid["data"]["status"] != "SUCCESS":
            raise RuntimeError(f"支付返回 {status} {paid}")
        return "paid", checkout_ms, payment_ms


def percentiles(samples):
    ordered = sorted(samples)
    if not ordered:
        return {"count": 0}
    return {"count": len(ordered)} | {
        f"p{p}_ms": round(ordered[math.ceil(p / 100 * len(ordered)) - 1], 2) for p in (50, 95, 99)
    }


def arrivals(pool, attempt, options):
    if options.rps == 0:
        return list(pool.map(attempt, range(options.orders)))

    results = []
    pending = set()
    start = time.perf_counter()
    for index in range(options.orders):
        release = (index // options.burst) * options.burst / options.rps
        time.sleep(max(0, start + release - time.perf_counter()))
        finished = {request for request in pending if request.done()}
        pending -= finished
        results.extend(request.result() for request in finished)
        if len(pending) >= 2 * options.workers:
            results.append(("client_saturated", None, None))
        else:
            pending.add(pool.submit(attempt, index))
    results.extend(request.result() for request in pending)
    return results


def scenario(port, pool, mode, options, sql):
    requests = options.orders
    items = DEMO_ITEMS if mode == "distributed" else (DEMO_ITEMS[0],)
    per_sku = requests if mode == "distributed" else max(1, requests // 10)
    sku_filter = ",".join(f"'{sku}'" for _, sku in items)
    sql(f"UPDATE t_inventory SET available = {per_sku}, locked = 0 WHERE sku_id IN ({sku_filter})")
    expected_paid = requests if mode == "distributed" else per_sku

    def attempt(index):
        return purchase(port, f"load-{mode}-{index}", *items[index % len(items)])

    started = time.perf_counter()
    results = arrivals(pool, attempt, options)
    seconds = time.perf_counter() - started
    accepted = [result for result in results if result[0] == "paid"]
    declined = [result for result in results if result[0] == "out_of_stock"]
    checkout_limited = [result for result in results if result[0] == "checkout_limited"]
    payment_limited = [result for result in results if result[0] == "payment_limited"]
    saturated = sum(result[0] == "client_saturated" for result in results)
    if not (options.checkout_limit or options.payment_limit or saturated):
        assert len(accepted) == expected_paid and len(declined) == requests - expected_paid
    order_count = int(sql(f"SELECT count(*) FROM t_order WHERE status = 'PAID' AND customer_id LIKE 'load-{mode}-%'"))
    payments_count = int(sql(f"""
        SELECT count(*) FROM t_payment AS payment JOIN t_order AS orders ON payment.order_id = orders.order_id
        WHERE payment.status = 'SUCCESS' AND orders.customer_id LIKE 'load-{mode}-%'
        """))
    assert order_count == payments_count == len(accepted)
    placed = len(accepted) + len(payment_limited)
    stock = sql(f"SELECT sum(available), sum(locked) FROM t_inventory WHERE sku_id IN ({sku_filter})")
    assert stock == f"{per_sku * len(items) - placed}|{len(payment_limited)}", stock
    unpaid = sql(f"SELECT order_id FROM t_order WHERE status = 'CREATED' AND customer_id LIKE 'load-{mode}-%'")
    assert len(unpaid.splitlines()) == len(payment_limited)
    with closing(HTTPConnection("127.0.0.1", port, timeout=10)) as connection:
        for order in unpaid.splitlines():
            status, _, _ = call(connection, "POST", f"/api/orders/{order}/cancel", {"reason": "隔离压测收尾"})
            assert status == 200
    assert int(sql(f"SELECT sum(locked) FROM t_inventory WHERE sku_id IN ({sku_filter})")) == 0
    return {
        "orders_attempted": requests,
        "orders_paid": len(accepted),
        "rejected_out_of_stock": len(declined),
        "checkout_limited": percentiles([row[1] for row in checkout_limited]),
        "payment_limited": percentiles([row[2] for row in payment_limited]),
        "client_saturated": saturated,
        "elapsed_seconds": round(seconds, 3),
        "checkout_attempts_per_second": round((requests - saturated) / seconds, 2),
        "paid_orders_per_second": round(len(accepted) / seconds, 2),
        "checkout_success": percentiles([row[1] for row in accepted]),
        "checkout_out_of_stock": percentiles([row[1] for row in declined]),
        "payment_success": percentiles([row[2] for row in accepted]),
        "invariants": {"paid_order_rows": order_count, "successful_payment_rows": payments_count,
                       "stock_available_before_cleanup": int(stock.split("|")[0]),
                       "stock_locked_before_cleanup": len(payment_limited), "stock_locked_after_cleanup": 0},
    }


def stop(process):
    if process.poll() is None:
        process.terminate()
        try:
            process.wait(timeout=10)
        except subprocess.TimeoutExpired:
            process.kill()
            process.wait()


def run(options):
    workers, warmup = options.workers, options.warmup
    password = uuid4().hex
    container = command("docker", "run", "-d", "--label", "codex.task=ddd-ecommerce-load",
                        "-p", "127.0.0.1::5432", "-e", f"POSTGRES_DB={DATABASE}",
                        "-e", "POSTGRES_USER=load", "-e", f"POSTGRES_PASSWORD={password}", "postgres:16-alpine")
    redis = None
    try:
        port = command("docker", "port", container, "5432/tcp").rsplit(":", 1)[-1]

        def sql(query):
            return command("docker", "exec", container, "psql", "-XAt", "-v", "ON_ERROR_STOP=1",
                           "-U", "load", "-d", DATABASE, "-c", query)

        await_ready(lambda: sql("select 1") == "1")
        env = {key: os.environ[key] for key in ("PATH", "JAVA_HOME", "LANG") if key in os.environ}
        env.update(POSTGRES_URL=f"jdbc:postgresql://127.0.0.1:{port}/{DATABASE}",
                   POSTGRES_USER="load", POSTGRES_PASSWORD=password)
        profiles = "postgres"
        extra_arguments = []
        namespace = "ddd-ecommerce:test:load-admission"
        if options.checkout_limit or options.payment_limit:
            redis = command("docker", "run", "-d", "--label", "codex.task=ddd-ecommerce-load",
                            "-p", "127.0.0.1::6379", "redis:7.4-alpine")
            redis_port = command("docker", "port", redis, "6379/tcp").rsplit(":", 1)[-1]
            await_ready(lambda: command("docker", "exec", redis, "redis-cli", "PING") == "PONG")
            checkout_limit = options.checkout_limit or 1000000
            payment_limit = options.payment_limit or 1000000
            warmup = min(warmup, checkout_limit, payment_limit)
            profiles += ",trade-protection"
            extra_arguments = [f"--spring.data.redis.port={redis_port}", f"--app.trade.admission.namespace={namespace}",
                               f"--app.trade.admission.checkout-limit={checkout_limit}",
                               f"--app.trade.admission.payment-limit={payment_limit}"]
        with tempfile.TemporaryDirectory(prefix="ddd-ecommerce-load-") as directory:
            log = Path(directory) / "ecommerce.log"
            with log.open("w") as output:
                app = subprocess.Popen([
                    "java", "-Djava.net.useSystemProxies=false", "-DsocksNonProxyHosts=127.0.0.1|localhost",
                    "-jar", str(JAR), "--server.port=0", "--server.address=127.0.0.1",
                    f"--spring.profiles.active={profiles}", "--app.demo.seed=true",
                    "--app.payment.gateway=mock", "--app.payment.recovery.enabled=false",
                    "--management.endpoints.web.exposure.include=health,metrics",
                    "--logging.level.com.example.dddecommerce=WARN", *extra_arguments,
                ], cwd=directory, env=env, stdout=output, stderr=subprocess.STDOUT)
            try:
                def ready():
                    logs = log.read_text()
                    if app.poll() is not None:
                        raise RuntimeError("电商应用启动失败")
                    match = re.search(r"Tomcat started on port (\d+)", logs)
                    if match:
                        with closing(HTTPConnection("127.0.0.1", int(match[1]), timeout=2)) as connection:
                            if call(connection, "GET", "/api/products")[1]["data"]:
                                return int(match[1])

                app_port = await_ready(ready)
                with ThreadPoolExecutor(max_workers=workers) as pool:
                    sql(f"UPDATE t_inventory SET available = {warmup} WHERE sku_id = 'S4'")
                    results = list(pool.map(lambda index: purchase(app_port, f"warmup-{index}", "P3", "S4"),
                                            range(warmup)))
                    assert all(result[0] == "paid" for result in results)
                    report = {"workers": workers, "warmup_orders": warmup, "target_rps": options.rps,
                              "burst": options.burst, "checkout_limit": options.checkout_limit,
                              "payment_limit": options.payment_limit}
                    for mode in ("distributed", "hot_stock"):
                        if redis:
                            command("docker", "exec", redis, "redis-cli", "DEL",
                                    namespace + ":checkout", namespace + ":payment")
                        report[mode] = scenario(app_port, pool, mode, options, sql)
                print(json.dumps(report, ensure_ascii=False, indent=2))
            except BaseException:
                print("\n".join(log.read_text().replace(password, "[redacted]").splitlines()[-25:]))
                raise
            finally:
                stop(app)
    finally:
        if redis is not None:
            subprocess.run(["docker", "rm", "-fv", redis], stdout=subprocess.DEVNULL,
                           stderr=subprocess.DEVNULL, check=False)
        subprocess.run(["docker", "rm", "-fv", container], stdout=subprocess.DEVNULL,
                       stderr=subprocess.DEVNULL, check=False)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--workers", type=int, default=24)
    parser.add_argument("--orders", type=int, default=400, help="下单请求数，每种场景各一次")
    parser.add_argument("--warmup", type=int, default=40)
    parser.add_argument("--rps", type=int, default=0, help="每秒外部下单请求数，0 为闭环")
    parser.add_argument("--burst", type=int, default=1, help="开放负载每次同时发出的请求数")
    parser.add_argument("--checkout-limit", type=int, default=0, help="每秒下单上限，0 表示此路不限")
    parser.add_argument("--payment-limit", type=int, default=0, help="每秒支付上限，0 表示此路不限")
    args = parser.parse_args()
    if args.workers < 1 or args.orders < 1 or args.warmup < 1:
        parser.error("workers, orders and warmup must be positive")
    if min(args.rps, args.checkout_limit, args.payment_limit) < 0 or args.burst < 1:
        parser.error("rps and limits must be non-negative, burst must be positive")
    if not JAR.is_file():
        raise SystemExit("Run mvn -DskipTests package first")
    run(args)


if __name__ == "__main__":
    main()
