"""本地报表读取。只取缓存值，不执行工作簿公式或宏。"""

import csv
import datetime as dt
import hashlib
import io
import re
import unicodedata
import zipfile
from decimal import ROUND_HALF_UP
from decimal import Decimal as D

import openpyxl
import xlrd


def txt(v):
    return (
        ""
        if v is None
        else str(int(v))
        if isinstance(v, float) and v.is_integer()
        else str(v).strip()
    )


def num(x):
    try:
        a = D(txt(x).replace(",", "").replace("￥", "").replace("¥", ""))
        return float(a) if a.is_finite() and abs(a) < 10**12 else None
    except (ArithmeticError, ValueError, TypeError):
        return None


def cash(x):
    return float(D(str(x)).quantize(D(".01"), rounding=ROUND_HALF_UP))


def day(v):
    if isinstance(v, dt.datetime):
        return v.date().isoformat()
    if isinstance(v, dt.date):
        return v.isoformat()
    if isinstance(v, (float, int)) and 30000 < v < 80000:
        return openpyxl.utils.datetime.from_excel(v).date().isoformat()
    a = txt(v).replace("/", "-").replace(".", "-")[:10]
    for fmt in ("%Y-%m-%d", "%m-%d-%Y"):
        try:
            return dt.datetime.strptime(a, fmt).date().isoformat()
        except ValueError:
            pass
    return ""


def norm(t):
    return re.sub(r"[\s:：#()/_.-]", "", unicodedata.normalize("NFKC", txt(t)).lower())


def key(*v):
    """用来源信息生成可重复计算的标识，以便同一单据再次导入时查重。"""
    return hashlib.sha256("|".join(map(str, v)).encode()).hexdigest()[:24]


def read(raw, name):
    """根据表头和工作表内容区分历史账本、货代下单、结算及通用表格，保留来源行号。"""
    out = []
    warnings = []
    snapshot = {}

    def add(kind, ident, source, **r):
        out.append(dict(kind=kind, id=key(kind, ident), source=source, **r))

    def line(s, i):
        return f"{s} · {i} 行"

    def ledger(w):
        sheets = sorted(
            (s for s in w if s.title.startswith("总账")),
            key=lambda x: x.title,
            reverse=True,
        )
        for s in sheets:
            title = s.title
            year = title[-4:]
            grid = list(s.values)
            merged = {
                (m.min_col, j): m.min_row
                for m in s.merged_cells.ranges
                if m.min_col in (2, 8, 9, 15)
                for j in range(m.min_row, m.max_row + 1)
            }

            def get(i, col, grid=grid, merged=merged):
                return grid[merged.get((col, i), i) - 1][col - 1]

            for i, r in enumerate(grid[1:], 2):
                src = line(title, i)
                date = day(get(i, 2))
                sku = txt(r[2])
                product = txt(r[4])
                qty = num(r[5])
                unit = num(r[6])
                price = num(r[7])
                freight = num(r[8])
                special = num(r[10])
                pay = num(r[15])
                pday = day(get(i, 15))
                note = txt(r[11])
                if product or qty or price or freight or num(r[9]):
                    issue = []
                    if not date:
                        issue.append("缺日期")
                    elif date[:4] != year:
                        issue.append("跨年，请核重")
                    if not sku:
                        issue.append("缺 SKU")
                    if not qty or unit is None:
                        issue.append("核对数量或单价")
                    if (
                        qty
                        and unit is not None
                        and price is not None
                        and abs(qty * unit - price) > 0.011
                    ):
                        issue.append("账面货款与数量×单价不同")
                    if (8, i) in merged:
                        issue.append("合并货款")
                    if not product:
                        issue.append("未发或缺品名")
                    if txt(r[10]) in ("未结", "未发"):
                        issue.append(txt(r[10]))
                    anchor = merged.get((9, i), i)
                    if anchor != i or merged.get((9, i + 1)) == i:
                        note += f" 共用第{anchor}行运费"
                    add(
                        "stock",
                        src,
                        src,
                        date=date,
                        sku=sku,
                        name=product,
                        qty=qty,
                        unit=unit,
                        paid=price
                        if price is not None
                        else (
                            None
                            if (8, i) in merged
                            else cash(qty * unit)
                            if qty and unit
                            else None
                        ),
                        freight=freight,
                        recorded=num(r[9]),
                        note=note,
                        issue=" / ".join(issue),
                        year=year,
                        track="",
                        fba="",
                        historical=True,
                        hold=bool(
                            year != "2026"
                            and (
                                (date and date[:4] > "2025")
                                or i >= 63
                                and any(z.title == "总账2026" for z in sheets)
                            )
                        ),
                    )
                    if (
                        year == "2026"
                        and sku
                        and unit is not None
                        and sku.casefold() not in snapshot
                    ) or (
                        year == "2026"
                        and sku
                        and unit is not None
                        and date >= snapshot[sku.casefold()][0]
                    ):
                        snapshot[sku.casefold()] = (date, unit, product, sku, src)
                if special or (txt(r[10]) and "*" in txt(r[10])):
                    add(
                        "expense",
                        src,
                        src,
                        date=date,
                        amount=special,
                        name=txt(r[11]),
                        year=year,
                        hold=special is None or (year == "2025" and i >= 63),
                        note=txt(r[10]) if special is None else "",
                    )
                if pay is not None and pay != 0:
                    add(
                        "payout",
                        src,
                        src,
                        date=pday,
                        amount=pay,
                        name="亚马逊提现",
                        year=year,
                        hold=year == "2025" and pday.startswith("2026"),
                        note="" if pday else txt(get(i, 15)),
                    )
                if title == sheets[0].title and txt(r[17]):
                    add(
                        "pack",
                        src,
                        src,
                        name=txt(r[17]),
                        size=txt(r[18]),
                        carton=txt(r[19]),
                        weight=txt(r[20]),
                        units=num(r[21]),
                        note=txt(r[22]) if len(r) > 22 else "",
                    )
            add(
                "control",
                title,
                title,
                year=year,
                spent=num(grid[1][12]),
                income=num(grid[1][16]),
            )
        for sk, (date, unit, prod, sku, src) in snapshot.items():
            add(
                "product",
                sk,
                src,
                sku=sku,
                name=prod,
                unit=unit,
                note="取自最近一笔可读单价，可修改",
                supplier="",
                units=None,
            )
        warnings.append(
            "按总账页归档。合并货款、运费仅记首行，跨年重叠候选单独保留。提现按回款列取值，不计为销售。"
        )

    def forward(s):
        for i, r in enumerate(
            s.iter_rows(min_row=12, max_col=26, values_only=True), 12
        ):
            if not txt(r[0]).upper().startswith("FBA") or not num(r[11]):
                continue
            fba = txt(r[0])
            sku = txt(r[24])
            add(
                "shipment",
                (fba, i),
                line(s.title, i),
                fba=fba,
                track=txt(r[1]),
                sku=sku,
                name=txt(r[4]),
                date=day(s["C8"].value),
                warehouse=txt(s["C4"].value).replace("AMAZON-", ""),
                channel=txt(s["C6"].value),
                boxes=num(r[10]),
                qty=num(r[11]),
                weight=num(r[12]),
                volume=num(r[13]),
                carton="×".join(map(txt, r[6:9])),
                note="货代下单明细，不自动新增采购",
            )

    def table(title, rows):
        if not rows:
            return
        meta = " ".join(txt(x) for r in rows[:10] for x in r[:4])
        fbas = set(re.findall(r"FBA[A-Z0-9]{7,}", (name + " " + meta).upper()))
        default = next(iter(fbas)) if len(fbas) == 1 else ""
        fields = {
            "sku": [
                "sku",
                "msku",
                "卖家sku",
                "商家sku",
                "sellersku",
                "merchantsku",
                "卖家编码",
                "卖家sku编号",
                "sku编号",
                "sku no.",
                "merchant sku",
            ],
            "qty": [
                "数量",
                "进货(件)",
                "发货数量",
                "已发货数量",
                "预计数量",
                "计划发货数量",
                "预期数量",
                "发货量",
                "总数量",
                "quantity",
                "quantityshipped",
                "shipmentquantity",
                "unitsshipped",
                "expectedquantity",
                "shipped",
                "units",
                "units expected",
                "quantity expected",
                "shipped quantity",
                "数量已发货",
                "预期商品数量",
            ],
            "name": [
                "商品名",
                "名称",
                "产品名称",
                "品名",
                "商品名称",
                "商品标题",
                "title",
                "productname",
                "producttitle",
                "name",
                "产品名",
                "产品",
            ],
            "fba": [
                "货件编号",
                "货件id",
                "shipmentid",
                "FBA单号",
                "fba",
                "货件名称",
                "亚马逊货件编号",
            ],
            "track": [
                "运单号",
                "物流单号",
                "跟踪编号",
                "跟踪号",
                "追踪号",
                "trackingnumber",
                "trackingid",
                "trackingno",
                "快递单号",
                "单号",
            ],
            "warehouse": [
                "目的地",
                "仓库",
                "配送中心",
                "warehouse",
                "destination",
                "shipto",
                "目的仓",
                "目的仓库",
            ],
            "unit": ["单价", "采购单价", "单价(元)", "固定单价", "采购价", "unitprice"],
            "date": ["日期", "发货日期", "创建日期", "date", "shipmentdate"],
            "supplier": ["供应商", "supplier"],
            "units": ["件/箱", "每箱件数", "unitsperbox"],
            "asin": ["asin"],
            "term": ["关键词", "核心精准关键词", "keyword"],
            "memo": ["备注", "note"],
        }
        alias = {norm(k): field for field, ks in fields.items() for k in ks}
        for pos, head in enumerate(rows[:60]):
            hs = [norm(t) for t in head]
            idx = {alias[t]: j for j, t in enumerate(hs) if t in alias}
            if "应收金额元" in hs and "运单号" in hs:
                bn = next(
                    (
                        txt(x)
                        for row in rows[:pos]
                        for x in row
                        if re.fullmatch(r"ZD[\dA-Za-z-]+", txt(x))
                    ),
                    key(name),
                )
                amount = 0
                control = None
                seq = {}
                for n, r in enumerate(rows[pos + 1 :], pos + 2):

                    def pick(k, r=r, hs=hs):
                        return (
                            r[hs.index(norm(k))]
                            if norm(k) in hs and len(r) > hs.index(norm(k))
                            else ""
                        )

                    if "合计" in "".join(map(txt, r)):
                        control = num(pick("应收金额元"))
                        break
                    way = txt(pick("运单号"))
                    amt = num(pick("应收金额元"))
                    if not way and amt is None:
                        continue
                    if amt is None:
                        raise ValueError(f"账单第{n}行缺应收金额")
                    amount += amt
                    fee = txt(pick("费用明细"))
                    serial = (way, fee, txt(pick("FBA单号")))
                    seq[serial] = seq.get(serial, 0) + 1
                    weight = num(pick("计费重"))
                    rate = num(pick("单价"))
                    currency = txt(pick("币别"))
                    exchange = num(pick("汇率"))
                    base = num(pick("金额"))
                    alerts = []
                    if (
                        base is not None
                        and exchange is not None
                        and abs(cash(base * exchange) - amt) > 0.01
                    ):
                        alerts.append("金额与汇率不符")
                    if (
                        fee == "运费"
                        and rate
                        and weight
                        and base is not None
                        and abs(cash(weight * rate) - base) > 0.01
                    ):
                        alerts.append("核对计价方式")
                    add(
                        "bill",
                        (bn, serial, seq[serial]),
                        line(title, n),
                        batch=bn,
                        way=way,
                        fba=txt(pick("FBA单号")),
                        date=day(pick("开航日期")),
                        arrival=day(pick("入库时间")),
                        name=txt(pick("品名")),
                        warehouse=txt(pick("目的地")),
                        channel=txt(pick("运输渠道")),
                        boxes=num(pick("件数")),
                        weight=weight,
                        volume=num(pick("体积")),
                        rate=rate,
                        amount=amt,
                        fee=fee,
                        currency=currency,
                        exchange=exchange,
                        base=base,
                        note=" / ".join(alerts),
                        provider=txt(rows[0][0]),
                    )
                if control is not None and abs(control - cash(amount)) > 0.01:
                    raise ValueError("账单合计与应收明细不符，请核对原文件")
                warnings.append(
                    f"结算应收 ¥{amount:.2f}，"
                    + (
                        "已核对表尾合计"
                        if control != None
                        else "未找到表尾合计，请人工核对"
                    )
                )
                return
            if not (
                "sku" in idx
                and ("qty" in idx or "unit" in idx)
                or "track" in idx
                and "fba" in idx
                or "asin" in idx
                and "name" in idx
            ):
                continue
            seq = {}
            for n, row in enumerate(rows[pos + 1 :], pos + 2):

                def cell(k, row=row, idx=idx):
                    return row[idx[k]] if k in idx and idx[k] < len(row) else ""

                sku = txt(cell("sku"))
                fba = txt(cell("fba")) or default
                track = txt(cell("track"))
                qty = num(cell("qty"))
                source = line(title, n)
                unit = num(cell("unit"))
                prod = txt(cell("name"))
                if sku in ["总计", "合计", "Total"]:
                    continue
                if "qty" in idx and sku:
                    if qty is None or qty < 0 or qty % 1:
                        warnings.append(f"{source} 数量异常，已跳过")
                        continue
                    if not qty:
                        continue
                    tag = (fba or name, sku)
                    seq[tag] = seq.get(tag, 0) + 1
                    add(
                        "stock",
                        (tag, seq[tag]),
                        source,
                        sku=sku,
                        fba=fba,
                        qty=qty,
                        name=prod,
                        unit=unit,
                        track=track,
                        warehouse=txt(cell("warehouse")),
                        date=day(cell("date")),
                        note=txt(cell("memo")),
                        issue="" if fba else "待补货件号",
                    )
                elif "unit" in idx and sku and unit is not None:
                    add(
                        "product",
                        sku.casefold(),
                        source,
                        sku=sku,
                        name=prod,
                        unit=unit,
                        units=num(cell("units")),
                        supplier=txt(cell("supplier")),
                        note=txt(cell("memo")),
                    )
                elif fba and track:
                    add("tracking", (fba, track), source, fba=fba, track=track)
                elif txt(cell("asin")) and prod:
                    add(
                        "pick",
                        txt(cell("asin")),
                        source,
                        asin=txt(cell("asin")),
                        name=prod,
                        term=txt(cell("term")),
                        note=txt(cell("memo")),
                    )
            return

    if raw[:2] == b"PK":
        with zipfile.ZipFile(io.BytesIO(raw)) as z:
            if sum(p.file_size for p in z.infolist()) > 100_000_000:
                raise ValueError("请拆分过大的工作簿")
        w = openpyxl.load_workbook(io.BytesIO(raw), data_only=True, keep_links=False)
        if any(
            s.title.startswith("总账")
            and s["C1"].value
            and norm(s["C1"].value) == "sku"
            for s in w
        ):
            ledger(w)
        else:
            for s in w:
                if s.sheet_state != "visible":
                    continue
                if s.max_column * s.max_row > 1500000:
                    raise ValueError("请精简工作表空行和列")
                if "货件" in txt(s["A11"].value) and "装箱单" in txt(s["A1"].value):
                    forward(s)
                elif "选品分析表" in w.sheetnames and s.title != "选品分析表":
                    continue
                else:
                    table(s.title, list(s.values))
    elif raw[:4] == bytes.fromhex("d0cf11e0"):
        w = xlrd.open_workbook(
            file_contents=raw, ignore_workbook_corruption=True, logfile=io.StringIO()
        )
        for s in w.sheets():
            table(s.name, [s.row_values(i) for i in range(s.nrows)])
    else:
        for enc in (
            ("utf-8-sig", "utf-16", "gb18030")
            if b"\x00" in raw[:80]
            else ("utf-8-sig", "gb18030")
        ):
            try:
                st = raw.decode(enc)
                break
            except UnicodeError:
                continue
        else:
            raise ValueError("编码无法识别，请另存为 UTF-8 CSV")
        sep = max(["\t", ",", ";"], key=lambda k: st[:6000].count(k))
        table("明细", list(csv.reader(io.StringIO(st), delimiter=sep)))
    if not out:
        raise ValueError(
            "未找到有效明细。请检查 SKU、数量或货件编号列，公式文件请先保存计算结果。"
        )
    if len(out) > 8000:
        raise ValueError("请分批导入，每次最多 8000 条")
    return out, warnings
