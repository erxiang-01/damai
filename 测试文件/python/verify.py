"""只针对 33307 本地隔离迁移库。所有新增记录位于单独的验收店，正式库禁止使用。"""

import base64
import hashlib
import http.cookiejar as cookies
import json
import os
import secrets
import subprocess
import urllib.error
import urllib.request as http
from concurrent.futures import ThreadPoolExecutor
from io import BytesIO
from pathlib import Path

import pymysql
from openpyxl import Workbook

ROOT = Path(__file__).resolve().parents[2]
baseline = json.loads((ROOT / "测试文件/运行结果/baseline.json").read_text("utf-8"))
assert (
    os.environ["DB_PORT"] == "33307"
    and os.environ["DB_NAME"] == "daimai_test"
    and os.environ["REDIS_PORT"] == "36379"
)
con = pymysql.connect(
    host="127.0.0.1",
    user=os.environ["DB_USER"],
    password=os.environ["DB_PASSWORD"],
    port=33307,
    database="daimai_test",
    autocommit=True,
)
q = con.cursor()
test_id = "u" + secrets.token_hex(8)
salt = secrets.token_hex(16)
pwd = secrets.token_urlsafe(20)
verifier = hashlib.pbkdf2_hmac(
    "sha256", pwd.encode(), bytes.fromhex(salt), 650000
).hex()
q.execute(
    "INSERT INTO account(id,login_name,salt,verifier,is_admin,active) VALUES(%s,%s,%s,%s,1,1)",
    (test_id, test_id, salt, verifier),
)
jar = cookies.CookieJar()
client = http.build_opener(http.ProxyHandler({}), http.HTTPCookieProcessor(jar))
origin = "http://127.0.0.1:15174"


def call(action, data=None, expect=200):
    payload = {"actor": test_id, **data} if data is not None else None
    headers = {"Origin": origin, "X-Daimai": "1", "Content-Type": "application/json"}
    url = "http://127.0.0.1:18766/api/"
    if payload and any(field in payload for field in ("data", "label", "files")):
        # 和页面使用相同的 multipart 协议，验证服务端文件名、摘要及多个附件字段。
        boundary = secrets.token_hex(16)
        chunks = []

        def part(key, filename, content, mime="application/octet-stream"):
            chunks.extend(
                [
                    f'--{boundary}\r\nContent-Disposition: form-data; name="{key}"; filename="{filename}"\r\nContent-Type: {mime}\r\n\r\n'.encode(),
                    content,
                    b"\r\n",
                ]
            )

        if "data" in payload:
            part("file", payload.pop("filename"), base64.b64decode(payload.pop("data")))
        if "label" in payload:
            label = payload.pop("label")
            part("label", label["filename"], base64.b64decode(label["data"]))
        for file in payload.pop("files", []):
            part("files", file["filename"], base64.b64decode(file["data"]))
        part("payload", "blob", json.dumps(payload).encode(), "application/json")
        chunks.append(f"--{boundary}--\r\n".encode())
        headers["Content-Type"] = f"multipart/form-data; boundary={boundary}"
        req = http.Request(
            url + "attach/" + action, data=b"".join(chunks), headers=headers
        )
    else:
        req = http.Request(
            url + action,
            data=json.dumps(payload).encode() if payload else None,
            headers=headers,
        )
    try:
        r = client.open(req, timeout=45)
    except urllib.error.HTTPError as e:
        r = e
    body = r.read()
    if r.status != expect:
        raise AssertionError((action, r.status, body[:160]))
    if not body.startswith(b"{"):
        return body
    result = json.loads(body)
    assert result["code"] == expect, (action, result["code"])
    return result.get("data") if expect == 200 else result


def redis(*args):
    return (
        subprocess.check_output(
            ["redis-cli", "-p", "36379", "--raw", *args],
            env={**os.environ, "REDISCLI_AUTH": os.environ["REDIS_PASSWORD"]},
        )
        .decode()
        .strip()
    )


def challenge():
    img = call("captcha")
    key = img["challengeId"]
    assert img["image"].startswith("data:image/png;base64,")
    val = redis("GET", "daimai:captcha:" + key)
    assert len(val) == 4 and val.isalpha()
    assert 0 < int(redis("TTL", "daimai:captcha:" + key)) <= 120
    assert set(img) == {"image", "challengeId"}
    return {"challengeId": key, "captcha": val.lower()}


def run():
    call("state", expect=401)
    call("login", {"name": test_id, "password": pwd}, 400)
    expired = challenge()
    redis("EXPIRE", "daimai:captcha:" + expired["challengeId"], "0")
    call("login", {**expired, "name": test_id, "password": pwd}, 400)
    # 完全相同的两个并发登录中，只有一个能消费验证码。请求互不共享 Cookie。
    same = {**challenge(), "name": test_id, "password": pwd}

    def attempt(_):
        req = http.Request(
            "http://127.0.0.1:18766/api/login",
            data=json.dumps(same).encode(),
            headers={
                "Origin": origin,
                "X-Daimai": "1",
                "Content-Type": "application/json",
            },
        )
        try:
            with http.build_opener(http.ProxyHandler({})).open(req, timeout=15) as resp:
                return resp.status
        except urllib.error.HTTPError as exc:
            return exc.code

    with ThreadPoolExecutor(max_workers=2) as pool:
        assert sorted(pool.map(attempt, range(2))) == [200, 400]
    wrong = {**challenge(), "name": test_id, "password": pwd}
    call("login", {**wrong, "password": "bad"}, 400)
    call("login", wrong, 400)
    print(
        "OK: mandatory challenge, expiration, concurrent use, password failure invalidation"
    )
    data = {**challenge(), "name": test_id, "password": pwd}
    call("login", {**data, "captcha": "0000"}, 400)
    call("login", data, 400)
    call("login", {**data, **challenge()})
    token = next(iter(jar)).value
    key = "daimai:session:" + hashlib.sha256(token.encode()).hexdigest()
    user = json.loads(redis("GET", key))
    assert 0 < int(redis("TTL", key)) <= 28800
    assert user == call("session")
    assert (
        user["id"] == test_id
        and "verifier" not in user
        and "salt" not in user
        and "pages" in user
    )
    state = call("state")
    originals = [d for d in state["views"] if d["shop"] in baseline["stores"]]
    assert sum(d["info"]["products"] for d in originals) == baseline["products"]
    assert sum(d["info"]["total"] for d in originals) == baseline["cost"]
    assert sum(len(d["costs"]) for d in originals) == baseline["batches"]
    assert sum(d["report"]["total"] for d in originals) == baseline["cost"]
    for d in originals:
        for record in d["records"]:
            if record.get("photo"):
                assert (
                    hashlib.sha256(
                        call("files/photo/" + record["id"] + "?shop=" + d["shop"])
                    ).hexdigest()
                    == record["photo"]
                )
    print("OK: Redis one-time challenge, session, migration totals and original images")
    shop = call("shop", {"name": "验收" + test_id})["shop"]

    def current():
        return next(d for d in call("state")["views"] if d["shop"] == shop)

    def save(action, expect=200, **kw):
        return call(action, {"shop": shop, "rev": current()["rev"], **kw}, expect)

    for sku in ("A", "B"):
        save(
            "save",
            record={
                "kind": "product",
                "name": sku,
                "sku": sku,
                "unit": 20,
                "units": 100,
            },
        )
    goods = current()["records"]
    lines = [
        {"product": p["id"], "qty": n, "unit": 20, "perBox": n // 5}
        for p, n in zip(goods, (300, 200))
    ]
    routes = [
        {"fba": "FBA" + str(i), "boxes": 1, "method": "按箱", "rate": "15.01"}
        for i in range(5)
    ]
    save("bundle", 400, batch="bad", lines=lines, packing="uniform", routes=routes[:-1])
    save("bundle", batch="TEST", lines=lines, packing="uniform", routes=routes)
    assert current()["costs"][0]["total"] == 10075.05
    save(
        "save",
        record={"kind": "expense", "name": "快递", "amount": "0.01", "batch": "TEST"},
    )
    c = current()["costs"][0]
    assert round(sum(t["amount"] for t in c["detail"]), 2) == 10075.06
    save("batch", batch="TEST", new="混装")
    save("batchStatus", batch="混装", restore=False)
    assert not current()["costs"]
    save("batchStatus", batch="混装", restore=True)
    assert current()["costs"][0]["total"] == 10075.06
    save("save", 409, rev=0, record={"kind": "product", "sku": "C", "name": "C"})
    save(
        "editProducts",
        groups={shop: {"ids": [p["id"] for p in goods], "rev": current()["rev"]}},
        changes={"unit": "30"},
    )
    assert current()["costs"][0]["goods"] == 10000
    raw = base64.b64encode("SKU,采购单价\nC,3.60".encode()).decode()
    assert save("preview", filename="data.csv", data=raw)["items"][0]["sku"] == "C"
    save("import", filename="data.csv", data=raw)
    book = Workbook()
    book.active.append(["应收金额", 89.23])
    stream = BytesIO()
    book.save(stream)
    file = {
        "filename": "发票.xlsx",
        "data": base64.b64encode(stream.getvalue()).decode(),
    }
    assert save("invoiceAmount", **file)["amount"] == 89.23
    invoice = {
        "kind": "invoice",
        "link": "批次 混装",
        "amount": 89.23,
        "applyFreight": True,
    }
    save("save", record=invoice, **file)
    save("save", 400, record=invoice, **file)
    doc = next(r for r in current()["records"] if r["kind"] == "invoice")
    assert doc["filename"] == file["filename"]
    assert call("files/invoice/" + doc["id"] + "?shop=" + shop) == stream.getvalue()
    assert current()["costs"][0]["freight"] == 89.23
    save("save", record={"kind": "payment", "batch": "混装", "amount": 32})
    assert current()["costs"][0]["due"] == 10057.24
    png = base64.b64decode(call("captcha")["image"].split(",")[1])
    image = {"filename": "样图.png", "data": base64.b64encode(png).decode()}
    save(
        "save",
        record={"kind": "product", "name": "图片", "sku": "D"},
        label=image,
        **image,
    )
    img = next(r for r in current()["records"] if r.get("sku") == "D")
    assert img["labelName"] == image["filename"]
    assert call("files/thumb/" + img["id"] + "?shop=" + shop).startswith(b"\x89PNG")
    for k in ["label", "photo"]:
        assert call("files/" + k + "/" + img["id"] + "?shop=" + shop) == png
    print(
        "OK: invoice amount, duplicate rejection, payment, attachment and label integrity"
    )
    print(
        "OK: mixed packing, cent allocation, transaction rollback, rename/restore, optimistic lock, price snapshot, file import"
    )
    name = "test_" + test_id
    save(
        "account",
        name=name,
        password=pwd,
        shops=[shop],
        pages=["product"],
        fullName="测试",
        active=True,
    )
    uid = next(u["id"] for u in call("state")["people"] if u["name"] == name)
    call("logout", {})
    assert not redis("GET", key)
    call("login", {**challenge(), "name": name, "password": pwd})
    state = call("state")
    assert (
        len(state["views"]) == 1
        and not state["people"]
        and state["me"]["fullName"] == "测试"
    )
    snapshot = json.loads(
        redis(
            "GET",
            "daimai:session:"
            + hashlib.sha256(next(iter(jar)).value.encode()).hexdigest(),
        )
    )
    assert (
        snapshot == state["me"]
        and snapshot["pages"] == ["product"]
        and snapshot["shops"] == [shop]
    )
    call(
        "save",
        {
            "actor": uid,
            "shop": baseline["stores"][0],
            "rev": 20,
            "record": {"kind": "product"},
        },
        403,
    )
    call(
        "save",
        {
            "actor": uid,
            "shop": shop,
            "rev": current()["rev"],
            "record": {"kind": "card"},
        },
        403,
    )
    call(
        "profile",
        {
            "actor": uid,
            "fullName": "测试二",
            "position": "运营",
            "phone": "13800000000",
        },
    )
    assert call("session")["position"] == "运营"
    new_pass = secrets.token_urlsafe(24)
    call("password", {"actor": uid, "old": pwd, "password": new_pass})
    call("state", expect=401)
    call("login", {**challenge(), "name": name, "password": new_pass})
    q.execute("UPDATE account SET active=0 WHERE id=%s", (uid,))
    call("state", expect=401)
    print("OK: logout, profile, store and module isolation, revocation")


if __name__ == "__main__":
    try:
        run()
    finally:
        q.execute("UPDATE account SET active=0 WHERE id=%s", (test_id,))
        con.close()
