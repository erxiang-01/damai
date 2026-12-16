"""仅解析主图和产品标签。原件、缩略图及其存储位置由 Java 管理。"""

import base64
import io
from pathlib import Path

from .labels import check as must


def validate_label(file):
    """验证小标签的页数或实际图片格式，保留文件名供下载时展示。"""
    name = Path(file.get("filename", "")).name
    ext = Path(name).suffix.lower()
    must(ext in (".pdf", ".jpg", ".jpeg", ".png"), "产品小标签仅支持 PDF、JPG、PNG")
    raw = base64.b64decode(file.get("data", ""), validate=True)
    must(0 < len(raw) <= 20 * 1024 * 1024, "标签大小不能超过 20 MB")
    try:
        if ext == ".pdf":
            from pypdf import PdfReader

            doc = PdfReader(io.BytesIO(raw))
            must(
                not doc.is_encrypted and len(doc.pages) > 0,
                "请使用未加密且有内容的 PDF",
            )
        else:
            from PIL import Image

            with Image.open(io.BytesIO(raw)) as im:
                must(im.format == ("PNG" if ext == ".png" else "JPEG"), "文件类型不符")
                im.verify()
    except Exception as exc:
        raise ValueError("标签文件无效，请上传未加密的 PDF 或有效图片") from exc


def picture(data):
    """生成经过方向校正的缩略图，返回缩略图和原图媒体类型。"""
    from PIL import Image, ImageOps

    raw = base64.b64decode(data, validate=True)
    must(0 < len(raw) <= 20 * 1024 * 1024, "主图最大 20 MB")
    try:
        with Image.open(io.BytesIO(raw)) as im:
            must(
                im.format in ("JPEG", "PNG", "WEBP")
                and im.width * im.height <= 40000000,
                "请选择 JPG、PNG 或 WebP 主图，像素不超过 4000 万",
            )
            fmt = Image.MIME[im.format]
            im.thumbnail((220, 220))
            thumb = io.BytesIO()
            ImageOps.exif_transpose(im).convert("RGBA").save(thumb, "PNG")
    except ValueError:
        raise
    except Exception as exc:
        raise ValueError("主图无法读取，请检查图片") from exc
    return base64.b64encode(thumb.getvalue()).decode("ascii"), fmt
