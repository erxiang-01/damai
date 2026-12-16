"""将已识别的表格转换为导入候选记录，不直接写入数据库。"""

from .spreadsheets import read, txt
from .validation import validate


def plan(raw, name, rows):
    """按店内商品编码、货件和运单匹配已有记录。返回候选行、核对提示及跳过行数。"""
    items, notes = read(raw, name)
    catalog = {
        x["sku"].casefold(): x
        for x in rows.values()
        if x["kind"] == "product" and not x.get("off") and x.get("sku")
    }
    pending = {}
    skip = 0
    for r in items:
        k = r["kind"]
        uid = r["id"]
        sku = txt(r.get("sku")).casefold()
        if k == "product":
            validate(r)
        if k == "tracking":
            matches = [
                u
                for u in rows.values()
                if u["kind"] in ("stock", "shipment", "route")
                and u.get("fba") == r["fba"]
                and not u.get("off")
            ]
            if matches:
                for u in matches:
                    if u.get("track") and r["track"] in u["track"].split(" / "):
                        skip += 1
                        continue
                    t = pending.get(u["id"], u)
                    pending[u["id"]] = {
                        **t,
                        "track": " / ".join(filter(None, [t.get("track"), r["track"]])),
                    }
                continue
        if k == "product" and sku in catalog:
            uid = r["id"] = catalog[sku]["id"]
        if k == "stock" and not r.get("historical"):
            same = [
                u
                for u in rows.values()
                if u["kind"] == "stock"
                and not u.get("off")
                and r.get("fba")
                and u.get("fba") == r["fba"]
                and txt(u.get("sku")).casefold() == sku
            ]
            if same and uid not in rows:
                notes.append("已有同一 FBA 与 SKU，跳过重复候选 " + r["sku"])
                skip += 1
                continue
            prod = catalog.get(sku, {})
            if r.get("unit") is None:
                r["unit"] = prod.get("unit")
            r["name"] = r.get("name") or prod.get("name") or r["sku"]
            r["year"] = r.get("date", "")[:4] or "待定"
            r["boxes"] = None
            if prod.get("units"):
                import math

                r["boxes"] = math.ceil(r["qty"] / prod["units"])
            if not r.get("track"):
                r["track"] = " / ".join(
                    dict.fromkeys(
                        u["track"]
                        for u in rows.values()
                        if u["kind"] == "tracking"
                        and u.get("fba") == r.get("fba")
                        and not u.get("off")
                    )
                )
            validate(r)
        if k == "bill":
            r["settlement"] = r["batch"]
            if any(
                u.get("kind") == "bill"
                and not u.get("off")
                and u.get("way") == r["way"]
                and u.get("fba") == r["fba"]
                and u.get("fee") == r["fee"]
                and u.get("settlement") != r["settlement"]
                for u in rows.values()
            ):
                raise ValueError(
                    "同一运单及费用已出现在其他结算单，请先核对 " + r["way"]
                )
        if uid in rows and not rows[uid].get("off"):
            if (
                k == "product"
                and not r["source"].startswith("总账")
                and r.get("unit") != rows[uid].get("unit")
            ):
                pending[uid] = {
                    **rows[uid],
                    **{field: v for field, v in r.items() if v not in ("", None)},
                }
                notes.append("更新固定价 " + r["sku"] + "，历史订单单价保持原值")
                continue
            if any(
                r.get(f) != None and r.get(f) != rows[uid].get(f)
                for f in ["qty", "amount", "paid", "freight", "rate"]
            ):
                notes.append("与已有明细有差异，保留旧值 " + r["source"])
            skip += 1
            continue
        if uid in pending:
            raise ValueError("同一文件出现重复主键，请复核 " + r["source"])
        pending[uid] = {**r, "file": name}
    return list(pending.values()), notes, skip
