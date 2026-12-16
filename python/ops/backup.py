"""账本备份与恢复。先取一致性 SQL 快照，再复制只追加的附件。恢复只接受空库与新目录。"""

import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
from datetime import UTC, datetime
from pathlib import Path

import pymysql


def sha(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def manifest(base):
    entries = {}
    for file in base.rglob("*"):
        rel = file.relative_to(base).as_posix()
        if file.is_symlink():
            raise ValueError("备份禁止符号链接")
        if not file.is_file() or rel == "SHA256.json":
            continue
        if not re.fullmatch(
            r"ledger\.sql|media/(pictures|attachments)/[a-f0-9]{64}(\.png)?", rel
        ):
            raise ValueError("备份目录包含意外文件")
        entries[rel] = sha(file)
        if rel.startswith("media/") and not file.suffix and entries[rel] != file.name:
            raise ValueError("原件内容与文件编号不符")
    if "ledger.sql" not in entries:
        raise ValueError("缺少账本文件")
    return entries


def run(action, folder):
    """按指定动作创建、校验或恢复备份。恢复前核对文件清单，并拒绝覆盖已有目录和数据表。"""
    name = os.environ["DB_NAME"]
    if not re.fullmatch(r"daimai[_a-z0-9]*", name):
        raise ValueError("仅适用于大麦数据库")
    media = Path(os.environ["MEDIA_ROOT"]).resolve()
    user = os.environ["DB_USER"]
    port = int(os.getenv("DB_PORT", "3306"))
    password = os.environ["DB_PASSWORD"]
    env = {
        k: v
        for k, v in os.environ.items()
        if k in {"PATH", "SYSTEMROOT", "WINDIR", "TEMP", "TMP", "HOME"}
    }
    env["MYSQL_PWD"] = password
    args = [
        "--no-defaults",
        "--protocol=TCP",
        "--host=127.0.0.1",
        "--user=" + user,
        "--port=" + str(port),
        "--default-character-set=utf8mb4",
    ]
    if action == "create":
        if not media.is_dir() or folder.is_relative_to(media):
            raise ValueError("请核对媒体目录及备份目录")
        dest = folder / datetime.now(UTC).strftime("daimai-%Y%m%dT%H%M%SZ")
        dest.mkdir(mode=0o700, parents=True, exist_ok=False)
        with (dest / "ledger.sql").open("xb") as out:
            subprocess.run(
                [
                    "mysqldump",
                    *args,
                    "--single-transaction",
                    "--no-tablespaces",
                    "--set-gtid-purged=OFF",
                    "--skip-add-drop-table",
                    "--hex-blob",
                    name,
                ],
                env=env,
                stdout=out,
                check=True,
            )
        shutil.copytree(media, dest / "media", symlinks=True)
        (dest / "SHA256.json").write_text(
            json.dumps(manifest(dest), indent=2), encoding="utf8"
        )
        print(dest)
        return dest
    if manifest(folder) != json.loads(
        (folder / "SHA256.json").read_text(encoding="utf8")
    ):
        raise ValueError("备份摘要有误，已终止")
    if action == "verify":
        print("备份摘要校验通过")
        return
    if media.exists() or media.is_relative_to(folder):
        raise ValueError("仅允许恢复至全新媒体目录")
    with (
        pymysql.connect(
            host="127.0.0.1", port=port, user=user, password=password, database=name
        ) as con,
        con.cursor() as q,
    ):
        q.execute("SHOW TABLES")
        if q.fetchone():
            raise ValueError("拒绝覆盖已有数据库")
    shutil.copytree(folder / "media", media)
    with (folder / "ledger.sql").open("rb") as src:
        subprocess.run(
            ["mysql", *args, "--binary-mode", name], env=env, stdin=src, check=True
        )
    print("已恢复至空库和新媒体目录，切换服务前请复核金额及附件")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("action", choices=["create", "verify", "restore"])
    parser.add_argument("folder", type=Path)
    args = parser.parse_args()
    run(args.action, args.folder.resolve())
