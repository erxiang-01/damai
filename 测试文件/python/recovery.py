"""对本机隔离库做备份恢复演练。两库逐表比较，避免只检查行数。"""

import os
import secrets
import sys
from pathlib import Path

import pymysql

root = Path(__file__).resolve().parents[2]
results = root / "测试文件" / "运行结果"
sys.path.insert(0, str(root / "python/ops"))
import backup

if os.environ.get("DB_NAME") != "daimai_test" or os.environ.get("DB_PORT") != "33307":
    raise RuntimeError("仅限本地测试库")
target = "daimai_restore_" + secrets.token_hex(4)
snapshot = backup.run("create", results / "backups")
backup.run("verify", snapshot)
with (
    pymysql.connect(
        host="127.0.0.1",
        user=os.environ["DB_USER"],
        password=os.environ["DB_PASSWORD"],
        port=33307,
        autocommit=True,
    ) as con,
    con.cursor() as q,
):
    q.execute(
        "CREATE DATABASE "
        + target
        + " CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_as_cs"
    )
    os.environ.update(DB_NAME=target, MEDIA_ROOT=str(results / target))
    backup.run("restore", snapshot)
    q.execute("SHOW TABLES FROM daimai_test")
    tables = q.fetchall()
    for (table,) in tables:

        def rows(db, table=table):
            q.execute(f"SELECT * FROM {db}.`{table}`")
            return sorted(map(repr, q.fetchall()))

        assert rows("daimai_test") == rows(target), table
    for p in (snapshot / "media").rglob("*"):
        if p.is_file():
            assert backup.sha(p) == backup.sha(
                Path(os.environ["MEDIA_ROOT"]) / p.relative_to(snapshot / "media")
            )
    print("OK: recovery", len(tables), "tables and all media")
