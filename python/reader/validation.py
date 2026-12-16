"""导入预检规则，先校验商品和数量，再计算候选货款和物流费。"""

from .spreadsheets import D, cash, num, txt


def must(ok, msg):
    if not ok:
        raise ValueError(msg)


def validate(r):
    """规范数值和缺失项，历史行保留实际金额，新进货行按本次单价计算。"""
    kind = r["kind"]
    for f in (("weight",) if kind != "pack" else ()) + (
        "qty",
        "unit",
        "freight",
        "rate",
        "boxes",
        "amount",
        "units",
        "paid",
        "alloc",
    ):
        if f in r:
            z = r[f]
            if z in ("", None):
                r[f] = None
                continue
            n = num(z)
            must(n is not None and (n >= 0 or f == "amount"), f + " 数值无效")
            if f in ("qty", "units"):
                must(n.is_integer(), "件数等计数必须为整数")
            r[f] = n
    if kind == "stock" and not r.get("historical"):
        must(r.get("qty") and (r.get("sku") or r.get("name")), "请填写商品和数量")
        r["paid"] = (
            cash(D(str(r["qty"])) * D(str(r["unit"])))
            if r.get("unit") != None
            else None
        )
        mode = r.get("mode") or "整票"
        if r.get("rate") is None:
            r["freight"] = None
        if r.get("rate") is not None:
            mult = {
                "整票": 1,
                "按件": r["qty"],
                "按箱": r.get("boxes"),
                "按公斤": r.get("weight"),
            }.get(mode)
            must(mult, "请补充计价所需箱数或公斤数")
            r["freight"] = cash(D(str(mult)) * D(str(r["rate"])))
        r["issue"] = " / ".join(
            filter(
                None,
                [
                    "待补单价" if r["paid"] is None else "",
                    "待补货件号" if not r.get("fba") else "",
                ],
            )
        )
    if kind == "product":
        must(
            txt(r.get("sku")) or (r.get("pendingSku") and r.get("fnsku")), "请填写 SKU"
        )
    if kind in ("payout", "expense", "invoice", "payment", "card", "charge"):
        must(r.get("amount") is not None and r["amount"] > 0, "请填写正数金额")
    if kind == "invoice":
        must(0 <= (r.get("alloc") or 0) <= r["amount"], "核销金额超出开票金额")
