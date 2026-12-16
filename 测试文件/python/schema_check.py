"""验证新库结构及旧库升级，逐表比较中文注释、列属性、索引和原有记录。只访问本机隔离库。"""

import os
import re
import secrets
import subprocess
from pathlib import Path

import pymysql

ROOT = Path(__file__).resolve().parents[2]
SCRIPTS = ROOT / "java/database"


def apply_sql(db, script):
    """通过客户端按文件执行，避免按分号拆分带中文注释的语句。"""
    with script.open("rb") as src:
        subprocess.run(
            [
                "mysql",
                "--no-defaults",
                "--host=127.0.0.1",
                "--port=33307",
                "--user=" + os.environ["DB_USER"],
                "--default-character-set=utf8mb4",
                db,
            ],
            env={**os.environ, "MYSQL_PWD": os.environ["DB_PASSWORD"]},
            stdin=src,
            check=True,
        )


def structure(cur, db):
    cur.execute("SHOW TABLES FROM " + db)
    tables = [row[0] for row in cur.fetchall()]
    definitions = {}
    for table in tables:
        cur.execute(f"SHOW CREATE TABLE `{db}`.`{table}`")
        definitions[table] = re.sub(r" AUTO_INCREMENT=\d+", "", cur.fetchone()[1])
    return definitions


def rows(cur, db, tables):
    snapshot = {}
    for table in tables:
        cur.execute(f"SELECT * FROM `{db}`.`{table}`")
        snapshot[table] = sorted(map(repr, cur.fetchall()))
    return snapshot


def check_comments(cur, db):
    for catalog, field, count in [
        ("tables", "table_comment", 21),
        ("columns", "column_comment", 306),
    ]:
        cur.execute(
            f"SELECT {field} FROM information_schema.{catalog} WHERE table_schema=%s",
            (db,),
        )
        comments = cur.fetchall()
        if len(comments) != count or any(
            not re.search("[一-鿿]", value) for (value,) in comments
        ):
            raise ValueError(f"{db} 的表或字段缺少中文注释，请检查 {catalog}")


def main():
    db = os.environ["DB_NAME"]
    if db not in {"daimai_preview", "daimai_test"} or os.environ["DB_PORT"] != "33307":
        raise RuntimeError("仅限本机的预览和测试副本")
    with (
        pymysql.connect(
            host="127.0.0.1",
            port=33307,
            user=os.environ["DB_USER"],
            password=os.environ["DB_PASSWORD"],
            autocommit=True,
        ) as con,
        con.cursor() as cur,
    ):
        reference = "daimai_schema_" + secrets.token_hex(4)
        # 参考库继承待测库的排序规则，验证时不改变已有 SKU、账号或店名的比较方式。
        cur.execute(
            "SELECT DEFAULT_COLLATION_NAME FROM information_schema.schemata WHERE schema_name=%s",
            (db,),
        )
        collation = cur.fetchone()[0]
        if collation not in {"utf8mb4_bin", "utf8mb4_0900_as_cs"}:
            raise RuntimeError("当前库的排序规则尚未纳入测试")
        cur.execute(
            "CREATE DATABASE "
            + reference
            + " CHARACTER SET utf8mb4 COLLATE "
            + collation
        )
        apply_sql(reference, SCRIPTS / "schema.sql")
        check_comments(cur, reference)
        expected = structure(cur, reference)
        before = structure(cur, db)

        # 先排除已有自定义结构，避免注释升级意外覆盖字段类型或默认值。
        def strip_comments(ddls):
            return {k: re.sub(r" COMMENT[ =]'[^']*'", "", v) for k, v in ddls.items()}

        if strip_comments(before) != strip_comments(expected):
            raise RuntimeError("检测到非注释差异，未执行升级")
        data = rows(cur, db, before)
        if before != expected:
            apply_sql(db, SCRIPTS / "migrations/V002__chinese_comments.sql")
        check_comments(cur, db)
        if expected != structure(cur, db) or data != rows(cur, db, before):
            raise RuntimeError("升级后库结构或数据与预期不符")
        print(
            db,
            "通过：21 张表、306 个字段注释均含中文，结构与新库一致，全部原始记录不变",
        )


if __name__ == "__main__":
    main()
