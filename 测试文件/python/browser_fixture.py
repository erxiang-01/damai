"""仅为隔离数据库生成临时浏览器验收账号，进程退出即撤销。"""

import shutil

from verify import ROOT, baseline, con, os, pwd, q, subprocess, test_id

try:
    env = {
        k: v
        for k, v in os.environ.items()
        if k not in ("DB_PASSWORD", "REDIS_PASSWORD")
    }
    env.update(
        E2E_SHOP=baseline["stores"][0],
        E2E_SKU=baseline["sku"],
        E2E_NAME=test_id,
        E2E_PASS=pwd,
        REDISCLI_AUTH=os.environ["REDIS_PASSWORD"],
    )
    raise SystemExit(
        subprocess.call(
            [shutil.which("npm.cmd" if os.name == "nt" else "npm"), "test"],
            cwd=ROOT / "测试文件" / "vue",
            env=env,
        )
    )
finally:
    q.execute(
        "UPDATE account SET active=0,auth_version=auth_version+1 WHERE id=%s",
        (test_id,),
    )
    con.close()
