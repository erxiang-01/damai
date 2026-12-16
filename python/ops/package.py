"""仅打包已构建产物、迁移与运维代码，拒绝未提交版本和任何本机数据目录。"""

import hashlib
import json
import subprocess
import tarfile
from io import BytesIO
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]


def git(*args):
    return subprocess.check_output(["git", *args], cwd=ROOT).decode().strip()


def build():
    """只打包清单允许的生产文件，压缩后逐项回读并计算整个发布包的摘要。"""
    if git("status", "--porcelain"):
        raise RuntimeError("请先核对并提交本次版本")
    rev = git("rev-parse", "HEAD")
    dest = ROOT / ".local/releases"
    dest.mkdir(parents=True, exist_ok=True)
    output = dest / f"daimai-{rev[:12]}.tar.gz"
    files = {
        "api.jar": ROOT / "java/target/daimai-api.jar",
        "vue/index.html": ROOT / "vue/dist/index.html",
    }
    for p in (ROOT / "vue/dist/assets").iterdir():
        if p.suffix in {".js", ".css", ".svg", ".woff2"}:
            files["vue/assets/" + p.name] = p
    for rule in (
        "python/reader/*.py",
        "python/requirements.txt",
        "java/database/schema.sql",
        "java/database/README.md",
        "java/database/migrations/*.sql",
        "python/ops/*.py",
        "python/ops/requirements.txt",
        "python/ops/deploy/*.example",
        "python/ops/deploy/*.service",
        "python/ops/deploy/*.conf",
        "python/ops/deploy/README.md",
        "java/src/main/resources/tables.json",
        "java/docs/*.md",
    ):
        for p in ROOT.glob(rule):
            files[p.relative_to(ROOT).as_posix()] = p
    # 关键文件移动或缺失时停止发布，避免仅因通配符未匹配而漏打包。
    required = {
        "java/database/schema.sql",
        "java/src/main/resources/tables.json",
        "python/reader/__main__.py",
        "python/requirements.txt",
        "python/ops/migrate.py",
        "python/ops/deploy/daimai.service",
    }
    if not required.issubset(files) or not any(name.endswith(".js") for name in files):
        raise RuntimeError("发布文件不全，请复核工程目录和前端构建结果")
    hashes = {}
    with tarfile.open(output, "x:gz") as tar:
        for name, path in sorted(files.items()):
            if (
                not path.is_file()
                or path.is_symlink()
                or not path.resolve().is_relative_to(ROOT)
            ):
                raise ValueError("构建产物缺失或路径无效")
            data = path.read_bytes()
            hashes[name] = hashlib.sha256(data).hexdigest()
            info = tarfile.TarInfo(name)
            info.size = len(data)
            tar.addfile(info, BytesIO(data))
        data = json.dumps({"revision": rev, "files": hashes}, indent=2).encode()
        info = tarfile.TarInfo("manifest.json")
        info.size = len(data)
        tar.addfile(info, BytesIO(data))
    with tarfile.open(output, "r:gz") as tar:
        for name, digest in hashes.items():
            if hashlib.sha256(tar.extractfile(name).read()).hexdigest() != digest:
                raise RuntimeError("发布包回读校验失败")
    with output.open("rb") as f:
        checksum = hashlib.file_digest(f, "sha256").hexdigest()
    output.with_name(output.name + ".sha256").write_text(
        f"{checksum}  {output.name}\n", encoding="ascii"
    )
    print(output, len(hashes), "files verified", checksum)


if __name__ == "__main__":
    build()
