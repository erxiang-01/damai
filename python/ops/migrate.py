"""单次离线迁移。源快照只读，目标必须为空。所有写入共用一个事务。"""

import hashlib
import json
import os
import re
import shutil
import sqlite3
import sys
from decimal import Decimal
from pathlib import Path

import pymysql

ROOT = Path(__file__).resolve().parents[2]
# 与 Java 持久层使用同一份字段映射，保证旧账本迁移后仍能按原字段读回。
MODELS = json.loads((ROOT / "java/src/main/resources/tables.json").read_text("utf8"))
COMMON = {
    "id": "id",
    "off": "archived",
    "hold": "held",
    "deletedBatch": "deleted_batch",
    "note": "note",
    "source": "source_ref",
    "file": "source_file",
}


def mysql():
    return pymysql.connect(
        host="127.0.0.1",
        port=int(os.getenv("DB_PORT", "3306")),
        user=os.environ["DB_USER"],
        password=os.environ["DB_PASSWORD"],
        database=os.environ["DB_NAME"],
        charset="utf8mb4",
        autocommit=False,
    )


def digest(file):
    with file.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def verify_files(src, target):
    """只接受备份脚本生成的文件。原件的名字也必须和内容摘要对应。"""
    manifest = json.loads((src / "SHA256.json").read_text("utf8"))
    files = {
        p.relative_to(src / "data").as_posix(): p
        for p in (src / "data").rglob("*")
        if p.is_file()
    }
    if files.keys() != manifest.keys() or "store.sqlite3" not in files:
        raise ValueError("备份清单不一致")
    for rel, file in files.items():
        if file.is_symlink() or digest(file) != manifest[rel]:
            raise ValueError("备份校验失败")
        if rel == "store.sqlite3":
            continue
        if not re.fullmatch(r"(pictures|attachments)/[0-9a-f]{64}(\.png)?", rel):
            raise ValueError("未知媒体路径")
        if not file.suffix and file.name != manifest[rel]:
            raise ValueError("文件标识和内容不一致")
        dest = target / rel
        dest.parent.mkdir(parents=True, exist_ok=True, mode=0o700)
        if not dest.exists():
            with dest.open("xb") as out, file.open("rb") as inp:
                shutil.copyfileobj(inp, out)
            dest.chmod(0o600)
        if digest(dest) != manifest[rel]:
            raise ValueError("目标原件冲突")
    return len(files) - 1


def insert_record(q, shop, seq, row):
    spec = MODELS[row["kind"]]
    fields = spec["fields"]
    data = {"shop_id": shop, "seq_no": seq}
    for field, col in COMMON.items():
        data[col] = (
            row.get(field)
            if field not in ("off", "hold", "deletedBatch")
            else bool(row.get(field))
        )
    for k in fields:
        v = row.get(k)
        data[k] = (
            None
            if v == ""
            and k
            in (
                "date",
                "arrival",
                "batch",
                "unit",
                "boxWeight",
                "units",
                "weight",
                "rate",
                "amount",
                "alloc",
                "qty",
                "boxes",
            )
            else v
        )
    extras = {
        k: v
        for k, v in row.items()
        if k not in COMMON and k not in fields and k not in ("kind", "distribution")
    }
    data["extras"] = json.dumps(extras, ensure_ascii=False, allow_nan=False)
    cols = ",".join(chr(96) + v + chr(96) for v in data)
    q.execute(
        "INSERT INTO "
        + spec["table"]
        + " ("
        + cols
        + ") VALUES ("
        + ",".join(["%s"] * len(data))
        + ")",
        list(data.values()),
    )
    # 回读每个列值。禁止金额、件数、日期在转换时被静默截断。
    q.execute(
        "SELECT " + cols + " FROM " + spec["table"] + " WHERE shop_id=%s AND id=%s",
        (shop, row["id"]),
    )
    for (key, expected), actual in zip(data.items(), q.fetchone(), strict=True):
        if key == "extras":
            ok = json.loads(expected) == json.loads(actual)
        elif isinstance(actual, Decimal):
            ok = actual == Decimal(str(expected))
        else:
            ok = actual == expected or str(actual) == str(expected)
        if not ok:
            raise ValueError(f"回读不一致 {spec['table']}.{key}")


def migrate(src, target):
    """验证只读快照后按外键关系迁入店铺、商品、单据及授权，全部校验通过后统一提交。"""
    total = verify_files(src, target)
    con = sqlite3.connect(
        (src / "data/store.sqlite3").as_uri() + "?mode=ro&immutable=1", uri=True
    )
    if con.execute("PRAGMA integrity_check").fetchall() != [("ok",)]:
        raise ValueError("SQLite 完整性检查失败")
    shops = con.execute(
        "SELECT shop_id,display_name,site,note,position_no FROM shop_list ORDER BY position_no"
    ).fetchall()
    tables = {
        a
        for (a,) in con.execute(
            "SELECT name FROM sqlite_master WHERE type='table' AND name NOT LIKE 'sqlite_%'"
        )
    }
    if tables != {"shop_list", "dm_accounts"} | {
        s[0] + suffix for s in shops for suffix in ("_meta", "_records")
    }:
        raise ValueError("存在未映射表")
    report = {"files": total, "shops": {}, "accounts": 0}
    with mysql() as db, db.cursor() as q:
        q.execute("SELECT COUNT(*) FROM shop")
        if q.fetchone()[0]:
            raise ValueError("目标已有店铺，拒绝覆盖")
        for shop in shops:
            sid = shop[0]
            if not re.fullmatch("[a-z][a-z0-9]{0,24}", sid):
                raise ValueError("无效店铺编号")
            rev = con.execute(f"SELECT revision FROM {sid}_meta WHERE id=1").fetchone()[
                0
            ]
            q.execute("INSERT INTO shop VALUES(%s,%s,%s,%s,%s,%s)", (*shop, rev))
            rows = []
            for uid, body in con.execute(
                f"SELECT uid,body FROM {sid}_records ORDER BY rowid"
            ):
                r = json.loads(body)
                if r["id"] != uid or r["kind"] not in MODELS:
                    raise ValueError("存在未知类型或不匹配的编号，迁移停止")
                for key in ("photo", "hash", "labelToken"):
                    if r.get(key):
                        path = ("pictures/" if key == "photo" else "attachments/") + r[
                            key
                        ]
                        if not (target / path).is_file() or (
                            key == "photo" and not (target / (path + ".png")).is_file()
                        ):
                            raise ValueError("缺少关联原件或缩略图")
                rows.append(r)
            for b in sorted({r["batch"] for r in rows if r.get("batch")}):
                q.execute(
                    "INSERT INTO purchase_batch(shop_id,batch_name) VALUES(%s,%s)",
                    (sid, b),
                )
            for seq, row in sorted(
                enumerate(rows), key=lambda pair: pair[1]["kind"] != "product"
            ):
                insert_record(q, sid, seq, row)
            for row in rows:
                for line, n in row.get("distribution", {}).items():
                    q.execute(
                        "INSERT INTO route_allocation VALUES(%s,%s,%s,%s,%s)",
                        (sid, row["batch"], row["id"], line, n),
                    )
            report["shops"][sid] = {"rows": len(rows), "revision": rev}
        for uid, name, salt, verifier, profile in con.execute(
            "SELECT uid,login_name,salt,verifier,profile FROM dm_accounts"
        ):
            p = json.loads(profile)
            q.execute(
                "INSERT INTO account VALUES(%s,%s,%s,%s,%s,%s,%s,%s,%s,0)",
                (
                    uid,
                    name,
                    salt,
                    verifier,
                    p["admin"],
                    p["active"],
                    p.get("fullName", ""),
                    p.get("phone", ""),
                    p.get("position", ""),
                ),
            )
            for shop in p["shops"]:
                q.execute("INSERT INTO account_shop VALUES(%s,%s)", (uid, shop))
            for k in p["pages"]:
                q.execute("INSERT INTO account_module VALUES(%s,%s)", (uid, k))
            report["accounts"] += 1
        q.execute("SELECT COUNT(*) FROM account WHERE active AND is_admin")
        if not q.fetchone()[0]:
            raise ValueError("缺少可用管理员")
        q.execute(
            "INSERT INTO audit_event(actor_id,operation,resource,content_hash) VALUES('migration','IMPORT','sqlite',%s)",
            (digest(src / "data/store.sqlite3"),),
        )
        db.commit()
    con.close()
    print(json.dumps(report, ensure_ascii=False))


if __name__ == "__main__":
    migrate(Path(sys.argv[1]).resolve(), Path(os.environ["MEDIA_ROOT"]).resolve())
