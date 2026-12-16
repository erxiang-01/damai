"""从本地发票中提取候选金额。结果仅供用户核对，不自动记账。"""

import base64
import io
import re
import unicodedata
import zipfile
from pathlib import Path

from .labels import check as must
from .spreadsheets import num, txt

LABELS = (
    r"价税合计|小写|grandtotal|invoicetotal|amountdue|应收总金额|应付总金额",
    r"应收金额|应付金额|总金额|合计金额|总计|(?<![a-z])total(?![a-z])|(?<![小分])合计",
)
VALUE = r"[:\s]*(?:\(小写\))?[:\s]*(?:人民币|rmb|cny)?[¥\s]*([0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)((?:\.\d{1,2})?)(?![\d.,%])"


def parse_total(text):
    """优先识别价税合计等明确字段。出现多笔相互冲突的候选金额时交由用户确认。"""
    text = unicodedata.normalize("NFKC", text).lower()
    text = re.sub(r"(?<=[\u4e00-\u9fff]) +(?=[\u4e00-\u9fff])", "", text)
    text = re.sub(r"(?<=[a-z]) +(?=[a-z])", "", text)
    text = text.replace("(小写)", "小写")
    for labels in LABELS:
        amounts = set()
        for match in re.finditer("(?:" + labels + ")" + VALUE, text):
            tail = text[match.end() :].split("\n", 1)[0]
            if re.match(r"^[ \t]*[¥\d]", tail):
                continue
            amount = num("".join(match.groups()))
            if amount and amount > 0:
                amounts.add(amount)
        if amounts:
            return amounts.pop() if len(amounts) == 1 else None
    return None


def read_text(raw, ext):
    """根据文件类型读取票面文本，图片在本机具备识别工具时才尝试识别。"""
    stream = io.BytesIO(raw)
    if ext == ".pdf":
        from pypdf import PdfReader

        pdf = PdfReader(stream)
        if len(pdf.pages) > 30:
            return ""
        return "\n".join(page.extract_text() or "" for page in pdf.pages)
    if ext in (".jpg", ".jpeg", ".png"):
        import shutil
        import subprocess

        exe = shutil.which("tesseract")
        if not exe:
            return ""
        for lang in ("chi_sim+eng", "eng"):
            result = subprocess.run(
                [exe, "stdin", "stdout", "-l", lang],
                input=raw,
                capture_output=True,
                check=False,
                timeout=12,
            )
            if result.returncode == 0:
                return result.stdout.decode("utf8")
        return ""
    lines = []

    def collect(row):
        lines.append(" ".join(txt(c) for c in row if c is not None))
        if len(lines) > 20000:
            raise ValueError("Too many rows")

    if ext == ".xlsx":
        import openpyxl

        with zipfile.ZipFile(stream) as z:
            if sum(f.file_size for f in z.infolist()) > 80 * 1024**2:
                return ""
        book = openpyxl.load_workbook(
            stream, read_only=True, data_only=True, keep_links=False
        )
        try:
            for sheet in book:
                for row in sheet.iter_rows(
                    values_only=True, max_col=min(sheet.max_column or 150, 150)
                ):
                    collect(row)
        finally:
            book.close()
    elif ext == ".xls":
        import xlrd

        with xlrd.open_workbook(file_contents=raw, on_demand=True) as book:
            for sheet in book.sheets():
                for i in range(sheet.nrows):
                    collect(sheet.row_values(i, 0, 150))
    return "\n".join(lines)


def suggest_amount(payload):
    """读取失败返回空值，保留上传原件与手填金额的入口。"""
    raw = base64.b64decode(payload["data"], validate=True)
    must(0 < len(raw) <= 20 * 1024**2, "文件最大 20 MB")
    try:
        return parse_total(read_text(raw, Path(payload["filename"]).suffix.lower()))
    except Exception:  # noqa: BLE001 识别是辅助建议，第三方解析失败仍应允许手工录入
        return None
