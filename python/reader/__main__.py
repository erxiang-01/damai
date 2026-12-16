"""本机文件适配器。标准输入接收单次任务，标准输出仅返回 JSON，不持有数据库凭据。"""

import base64
import json
import sys
from pathlib import Path

from .labels import check, labels
from .media import picture, validate_label


def run(request):
    """按约定的操作类型分发解析任务，返回值由 Java 再次校验权限并决定是否入账。"""
    payload = request["payload"]
    op = request["operation"]
    if op == "labels":
        files = payload["files"]
        check(sum(len(f["data"]) for f in files) <= 28 * 1024 * 1024, "文件合计过大")
        return {"routes": labels(files)}
    if op == "invoiceAmount":
        from .invoice import suggest_amount

        return {"amount": suggest_amount(payload)}
    if op == "parse":
        from .import_plan import plan

        raw = base64.b64decode(payload["data"], validate=True)
        check(0 < len(raw) <= 20 * 1024**2, "文件最大 20 MB")
        items, notes, skip = plan(raw, Path(payload["filename"]).name, request["rows"])
        return {"items": items, "notes": notes, "skip": skip}
    if op == "product":
        out = {}
        if payload.get("data"):
            out["thumbnail"], out["mime"] = picture(payload["data"])
        if payload.get("label"):
            validate_label(payload["label"])
        return out
    raise ValueError("未知解析操作")


try:
    result = run(json.load(sys.stdin))
    print(json.dumps(result, ensure_ascii=False, allow_nan=False))
except (ValueError, KeyError, TypeError) as e:
    print(json.dumps({"error": str(e)[:180]}, ensure_ascii=False))
