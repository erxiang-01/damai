"""读取亚马逊外箱标，按货件归并仓库地址、箱数和已识别的商品数量。"""

import base64
import io
import re

from pypdf import PdfReader

from .spreadsheets import txt


def check(ok, msg):
    if not ok:
        raise ValueError(msg)


def labels(files):
    """按唯一箱号去重，同一货件的目的地必须一致。不能识别单品件数的箱子另行计数。"""
    routes = {}
    seen = set()
    for file in files:
        data = base64.b64decode(file["data"], validate=True)
        check(data.startswith(b"%PDF-"), "请上传 PDF 格式的亚马逊外箱标")
        pdf = PdfReader(io.BytesIO(data))
        check(0 < len(pdf.pages) <= 600, "单份 PDF 请控制在 600 页以内")
        for page in pdf.pages:
            t = page.extract_text().replace("\r", "")
            ident = re.search(r"\b(FBA[A-Z0-9]{7,16}?)U(\d{6})\b", t)
            check(ident, "未找到 FBA 箱号，请使用原始文字版外箱标，或手动添加目的仓")
            fba = ident.group(1)
            if ident.group() in seen:
                continue
            seen.add(ident.group())
            dest = re.search(
                r"(?:目的地|Ship to)\s*[:：]?(.*?)(?:发货地|Ship from|Created:)",
                t,
                re.DOTALL | re.IGNORECASE,
            )
            parts = (
                [
                    v.strip()
                    for v in dest[1].splitlines()
                    if v.strip() and not v.strip().startswith("FBA:")
                ]
                if dest
                else []
            )
            label = re.search(r"[-－]\s*([A-Z]{3}\d)\s*Created", t)
            wh = (
                label[1]
                if label
                else next((p for p in parts if re.fullmatch("[A-Z]{3}[0-9]", p)), "")
            )
            address = " ".join(p for p in parts if p != wh)
            info = routes.setdefault(
                fba,
                {
                    "fba": fba,
                    "warehouse": wh,
                    "address": address,
                    "boxes": 0,
                    "contents": {},
                    "unknown": 0,
                    "declared": 0,
                    "filename": txt(file.get("filename")),
                },
            )
            check(
                wh == info["warehouse"] and address == info["address"],
                "同一货件目的地冲突，请核对 " + fba,
            )
            info["boxes"] += 1
            total = re.search(r"共\s*(\d+)\s*个纸箱", t)
            if total:
                info["declared"] = int(total[1])
            item = re.search(
                r"Single SKU\s*\n([^\n]+)\n\s*(?:数量|Qty|Quantity)\s*[:：]?\s*(\d+)",
                t,
                re.IGNORECASE,
            )
            if item:
                sku = txt(item[1])
                info["contents"][sku] = info["contents"].get(sku, 0) + int(item[2])
            else:
                info["unknown"] += 1
    check(routes, "未找到可导入的目的仓")
    return list(routes.values())
