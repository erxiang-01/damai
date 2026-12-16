"""可选集成测试。命令行依次传入历史账本、下单表、结算单和同批外箱标目录。"""

import sys
from collections import Counter

from verify import Path, base64, call, challenge, con, pwd, q, test_id


def upload(p):
    return {"filename": p.name, "data": base64.b64encode(p.read_bytes()).decode()}


def run():
    call("login", {**challenge(), "name": test_id, "password": pwd})
    shop = call("shop", {"name": "单据" + test_id})["shop"]

    def current():
        return next(d for d in call("state")["views"] if d["shop"] == shop)

    def save(action, **data):
        return call(action, {"shop": shop, "rev": current()["rev"], **data})

    for path in sys.argv[1:4]:
        spec = upload(Path(path))
        result = save("preview", **spec)
        counts = Counter(r["kind"] for r in result["items"])
        assert counts
        before = len(current()["records"])
        save("import", **spec, batch="单据测试")
        assert len(current()["records"]) == before + sum(counts.values())
        assert not save("preview", **spec)["items"]
        print("OK:", counts, "re-import skipped")
    files = [upload(p) for p in Path(sys.argv[4]).glob("FBA*.pdf")]
    routes = save("labels", files=files)["routes"]
    print(
        "OK: labels",
        len(routes),
        "destinations",
        sum(r["boxes"] for r in routes),
        "boxes",
        sum(sum(r["contents"].values()) for r in routes),
        "units",
    )
    assert len(routes) == 5 and sum(sum(r["contents"].values()) for r in routes) == 500
    call("logout", {})


if __name__ == "__main__":
    try:
        run()
    finally:
        q.execute("UPDATE account SET active=0 WHERE id=%s", (test_id,))
        con.close()
