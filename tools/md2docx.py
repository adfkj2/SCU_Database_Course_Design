#!/usr/bin/env python
# -*- coding: utf-8 -*-
"""
把 docs/*.md 转换成符合《数据库系统课程设计报告》格式规范的 .docx。

格式规范（提取自模板 数据库系统课程设计报告.doc）：
  一级标题：黑体加粗，小三(15pt)，居中，段前段后 0.5 行，单倍行距
  二级标题：宋体加粗，四号(14pt)，左对齐，段后 0.5 行
  三级标题：宋体不加粗，小四(12pt)，左对齐，段前段后 0 行
  正文    ：小四(12pt)，中文宋体 / 西文 Times New Roman，段前段后 0，固定行距 20 磅，首行缩进 2 字符
  图/表名称：五号(10.5pt) 居中，单倍行距
  表格内容：五号(10.5pt)

Markdown 层级映射： # -> 文档标题(黑体二号居中)   ## -> 一级   ### -> 二级   #### -> 三级
"""

import os
import io
import re
import sys
import time
import base64
import urllib.request

sys.path.insert(0, r"C:\Users\Li peng\WorkBuddy\Claw\.pylibs")

from PIL import Image
from docx import Document
from docx.shared import Pt, Cm, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH, WD_LINE_SPACING
from docx.enum.table import WD_TABLE_ALIGNMENT
from docx.enum.section import WD_SECTION
from docx.oxml.ns import qn
from docx.oxml import OxmlElement

BASE = r"C:\Users\Li peng\Desktop\数据库课程设计"
DOCS = os.path.join(BASE, "docs")
FIGS = os.path.join(DOCS, "figures")
OUT = os.path.join(BASE, "输出-规范文档")

SONG, HEI, TNR, KAI = "宋体", "黑体", "Times New Roman", "楷体"
USABLE_WIDTH_CM = 14.6
MAX_HEIGHT_CM = 22.5


def fit_size(png_path):
    """等比缩放到 A4 版心内：宽度不超过版心宽，高度不超过 MAX_HEIGHT_CM，
    且不超过 150dpi 下的原始尺寸（避免小图被放大后发虚）。"""
    with Image.open(png_path) as im:
        w, h = im.size
    ratio = h / w
    width_cm = min(USABLE_WIDTH_CM, w / 150 * 2.54)
    if width_cm * ratio > MAX_HEIGHT_CM:
        width_cm = MAX_HEIGHT_CM / ratio
    return Cm(width_cm)


# ----------------------------------------------------------------------------- 字体与段落
def set_run_font(run, cn=SONG, en=TNR, size=12, bold=False, color=None):
    run.font.name = en
    run.font.size = Pt(size)
    run.font.bold = bold
    if color:
        run.font.color.rgb = color
    rpr = run._element.get_or_add_rPr()
    rfonts = rpr.find(qn("w:rFonts"))
    if rfonts is None:
        rfonts = OxmlElement("w:rFonts")
        rpr.append(rfonts)
    rfonts.set(qn("w:ascii"), en)
    rfonts.set(qn("w:hAnsi"), en)
    rfonts.set(qn("w:eastAsia"), cn)
    rfonts.set(qn("w:cs"), en)


def _spacing(p, before_lines=None, after_lines=None, exact_pt=None, single=False):
    pf = p.paragraph_format
    pPr = p._p.get_or_add_pPr()
    spacing = pPr.find(qn("w:spacing"))
    if spacing is None:
        spacing = OxmlElement("w:spacing")
        pPr.append(spacing)
    if before_lines is not None:
        spacing.set(qn("w:beforeLines"), str(before_lines))
        pf.space_before = Pt(before_lines / 100 * 12)
    if after_lines is not None:
        spacing.set(qn("w:afterLines"), str(after_lines))
        pf.space_after = Pt(after_lines / 100 * 12)
    if exact_pt is not None:
        pf.line_spacing_rule = WD_LINE_SPACING.EXACTLY
        pf.line_spacing = Pt(exact_pt)
        spacing.set(qn("w:line"), str(int(exact_pt * 20)))
        spacing.set(qn("w:lineRule"), "exact")
    if single:
        pf.line_spacing_rule = WD_LINE_SPACING.SINGLE
        spacing.set(qn("w:line"), "240")
        spacing.set(qn("w:lineRule"), "auto")


def first_line_indent_chars(p, chars=2):
    """真正按"字符"设置首行缩进（w:firstLineChars=200 即 2 字符）。"""
    pPr = p._p.get_or_add_pPr()
    ind = pPr.find(qn("w:ind"))
    if ind is None:
        ind = OxmlElement("w:ind")
        pPr.append(ind)
    ind.set(qn("w:firstLineChars"), str(chars * 100))
    ind.set(qn("w:firstLine"), str(int(chars * 12 * 20)))


def h_doc_title(doc, text):
    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    _spacing(p, before_lines=50, after_lines=50, single=True)
    r = p.add_run(text)
    set_run_font(r, cn=HEI, en=TNR, size=22, bold=True)
    return p


def h1(doc, text):
    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    _spacing(p, before_lines=50, after_lines=50, single=True)
    p.paragraph_format.keep_with_next = True
    r = p.add_run(text)
    set_run_font(r, cn=HEI, en=TNR, size=15, bold=True)
    p.style = doc.styles["Heading 1"]
    for r in p.runs:
        set_run_font(r, cn=HEI, en=TNR, size=15, bold=True)
    return p


def h2(doc, text):
    p = doc.add_paragraph(style="Heading 2")
    p.alignment = WD_ALIGN_PARAGRAPH.LEFT
    _spacing(p, after_lines=50, single=True)
    p.paragraph_format.keep_with_next = True
    r = p.add_run(text)
    set_run_font(r, cn=SONG, en=TNR, size=14, bold=True)
    return p


def h3(doc, text):
    p = doc.add_paragraph(style="Heading 3")
    p.alignment = WD_ALIGN_PARAGRAPH.LEFT
    _spacing(p, before_lines=0, after_lines=0, single=True)
    p.paragraph_format.keep_with_next = True
    r = p.add_run(text)
    set_run_font(r, cn=SONG, en=TNR, size=12, bold=False)
    return p


def body(doc, text, indent=True):
    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.JUSTIFY
    _spacing(p, before_lines=0, after_lines=0, exact_pt=20)
    if indent:
        first_line_indent_chars(p, 2)
    add_inline(p, text, size=12)
    return p


def caption(doc, text):
    p = doc.add_paragraph()
    p.alignment = WD_ALIGN_PARAGRAPH.CENTER
    _spacing(p, before_lines=0, after_lines=50, single=True)
    r = p.add_run(text)
    set_run_font(r, cn=SONG, en=TNR, size=10.5, bold=False)
    return p


def bullet(doc, text, level=0, ordered=False, number=None):
    p = doc.add_paragraph()
    _spacing(p, before_lines=0, after_lines=0, exact_pt=20)
    p.paragraph_format.left_indent = Cm(0.74 + 0.74 * level)
    p.paragraph_format.first_line_indent = Cm(-0.37)
    mark = f"{number}. " if ordered else "· "
    r = p.add_run(mark)
    set_run_font(r, cn=SONG, en=TNR, size=12)
    add_inline(p, text, size=12)
    return p


def code_block(doc, text):
    for line in text.rstrip("\n").split("\n"):
        p = doc.add_paragraph()
        _spacing(p, before_lines=0, after_lines=0, exact_pt=16)
        p.paragraph_format.left_indent = Cm(0.5)
        r = p.add_run(line if line else " ")
        set_run_font(r, cn="Consolas", en="Consolas", size=9)
        r.font.color.rgb = RGBColor(0x33, 0x33, 0x33)


# ----------------------------------------------------------------------------- 行内格式
INLINE = re.compile(r"(\*\*[^*]+\*\*|`[^`]+`|\*[^*]+\*)")


def add_inline(p, text, size=12, cn=SONG, base_bold=False):
    """支持 **粗体**、`代码`、*斜体*。"""
    for seg in INLINE.split(text):
        if not seg:
            continue
        if seg.startswith("**") and seg.endswith("**") and len(seg) > 4:
            r = p.add_run(seg[2:-2])
            set_run_font(r, cn=cn, en=TNR, size=size, bold=True)
        elif seg.startswith("`") and seg.endswith("`") and len(seg) > 2:
            r = p.add_run(seg[1:-1])
            set_run_font(r, cn="Consolas", en="Consolas", size=size - 1)
        elif seg.startswith("*") and seg.endswith("*") and len(seg) > 2:
            r = p.add_run(seg[1:-1])
            set_run_font(r, cn=cn, en=TNR, size=size, bold=base_bold)
            r.font.italic = True
        else:
            r = p.add_run(seg)
            set_run_font(r, cn=cn, en=TNR, size=size, bold=base_bold)


# ----------------------------------------------------------------------------- 表格
def add_table(doc, rows):
    header, data = rows[0], rows[1:]
    ncol = len(header)
    # 列数多时降一档字号，避免单元格被挤成竖排单字
    fs = 9.0 if ncol >= 7 else 10.5
    t = doc.add_table(rows=1, cols=ncol)
    t.style = "Table Grid"
    t.alignment = WD_TABLE_ALIGNMENT.CENTER
    t.autofit = True

    def fill(cell, text, bold=False, align=WD_ALIGN_PARAGRAPH.LEFT):
        cell.text = ""
        p = cell.paragraphs[0]
        p.alignment = align
        _spacing(p, before_lines=0, after_lines=0, single=True)
        add_inline(p, text.strip(), size=fs, cn=SONG, base_bold=bold)

    for i, h in enumerate(header):
        fill(t.rows[0].cells[i], h, bold=True)
        shade = OxmlElement("w:shd")
        shade.set(qn("w:fill"), "F2F2F2")
        t.rows[0].cells[i]._tc.get_or_add_tcPr().append(shade)

    for row in data:
        cells = t.add_row().cells
        for i in range(ncol):
            fill(cells[i], row[i] if i < len(row) else "")

    return t


# ----------------------------------------------------------------------------- Mermaid 渲染
def render_mermaid(src, out_path, retries=3):
    if os.path.exists(out_path) and os.path.getsize(out_path) > 1000:
        return out_path
    data = base64.urlsafe_b64encode(src.encode("utf-8")).decode().rstrip("=")

    def fetch(width=None):
        url = f"https://mermaid.ink/img/{data}?type=png&bgColor=FFFFFF"
        if width:
            url += f"&width={width}"
        req = urllib.request.Request(url, headers={"User-Agent": "Mozilla/5.0"})
        with urllib.request.urlopen(req, timeout=45) as resp:
            return resp.read()

    for attempt in range(retries):
        try:
            blob = fetch()
            if len(blob) < 800:
                raise RuntimeError(f"payload too small: {len(blob)}")
            # 窄图放大后会模糊：像素宽度不足时按 1200px 重新渲染一次
            with Image.open(io.BytesIO(blob)) as im:
                if im.size[0] < 1100:
                    try:
                        blob = fetch(1200)
                    except Exception:
                        pass
            with open(out_path, "wb") as f:
                f.write(blob)
            print(f"  [fig] {os.path.basename(out_path)}  {len(blob)} bytes")
            return out_path
        except Exception as e:
            print(f"  [fig] retry {attempt+1} {os.path.basename(out_path)}: {e}")
            time.sleep(1.5)
    return None


# ----------------------------------------------------------------------------- 主转换
def convert(md_path, docx_path):
    with open(md_path, encoding="utf-8") as f:
        lines = f.read().split("\n")

    stem = os.path.splitext(os.path.basename(md_path))[0]
    doc = Document()

    # 页面设置 A4 + Word 默认页边距
    sec = doc.sections[0]
    sec.page_width, sec.page_height = Cm(21), Cm(29.7)
    sec.top_margin = sec.bottom_margin = Cm(2.54)
    sec.left_margin = sec.right_margin = Cm(3.17)

    # 正文默认样式
    normal = doc.styles["Normal"]
    normal.font.name = TNR
    normal.font.size = Pt(12)
    normal.element.rPr.rFonts.set(qn("w:eastAsia"), SONG)

    # 标题样式去掉内置蓝色与间距
    for name, size in (("Heading 1", 15), ("Heading 2", 14), ("Heading 3", 12)):
        st = doc.styles[name]
        st.font.color.rgb = RGBColor(0, 0, 0)
        st.font.size = Pt(size)

    fig_no = {}
    heading_for_caption = ""
    i = 0
    in_fence = False
    fence_buf, fence_lang = [], ""
    table_buf = []

    def flush_table():
        nonlocal table_buf
        if table_buf:
            rows = []
            for ln in table_buf:
                cells = [c.strip() for c in ln.strip().strip("|").split("|")]
                if all(re.fullmatch(r":?-{2,}:?", c) for c in cells if c):
                    continue
                rows.append(cells)
            if rows:
                add_table(doc, rows)
                doc.add_paragraph()
            table_buf = []

    while i < len(lines):
        line = lines[i]
        stripped = line.strip()

        # 代码围栏
        if stripped.startswith("```"):
            if not in_fence:
                in_fence, fence_lang, fence_buf = True, stripped[3:].strip(), []
                i += 1
                continue
            else:
                in_fence = False
                src = "\n".join(fence_buf)
                if fence_lang == "mermaid":
                    ch = re.match(r"(\d+)", re.sub(r"^#+\s*", "", heading_for_caption))
                    chap = ch.group(1).split(".")[0] if ch else "0"
                    fig_no[chap] = fig_no.get(chap, 0) + 1
                    label = f"图 {chap}-{fig_no[chap]}"
                    png = os.path.join(FIGS, f"{stem}-{chap}-{fig_no[chap]}.png")
                    ok = render_mermaid(src, png)
                    if ok:
                        p = doc.add_paragraph()
                        p.alignment = WD_ALIGN_PARAGRAPH.CENTER
                        _spacing(p, before_lines=0, after_lines=0, single=True)
                        p.add_run().add_picture(ok, width=fit_size(ok))
                        cap = re.sub(r"^[#\s]*[\d.]+\s*", "", heading_for_caption).strip()
                        if src.lstrip().startswith("erDiagram") and not cap.endswith("图"):
                            cap = f"{cap} E-R 图"
                        caption(doc, f"{label}　{cap}" if cap else label)
                    else:
                        code_block(doc, src)
                        caption(doc, f"{label}（渲染失败，见 Markdown 源文件）")
                else:
                    code_block(doc, src)
                    doc.add_paragraph()
                fence_buf = []
                i += 1
                continue

        if in_fence:
            fence_buf.append(line)
            i += 1
            continue

        # 表格
        if stripped.startswith("|") and stripped.endswith("|"):
            table_buf.append(stripped)
            i += 1
            continue
        else:
            flush_table()

        # 空行
        if not stripped:
            i += 1
            continue

        # 水平线
        if re.fullmatch(r"-{3,}|\*{3,}", stripped):
            i += 1
            continue

        # 标题
        m = re.match(r"^(#{1,4})\s+(.*)$", stripped)
        if m:
            level, text = len(m.group(1)), m.group(2).strip()
            text = re.sub(r"\s*\{#.*\}$", "", text)
            heading_for_caption = text
            if level == 1:
                h_doc_title(doc, text)
            elif level == 2:
                h1(doc, text)
            elif level == 3:
                h2(doc, text)
            else:
                h3(doc, text)
            i += 1
            continue

        # 引用块
        if stripped.startswith(">"):
            body(doc, stripped.lstrip("> ").strip(), indent=False)
            i += 1
            continue

        # 有序列表
        m = re.match(r"^(\s*)(\d+)\.\s+(.*)$", line)
        if m:
            level = len(m.group(1)) // 2
            bullet(doc, m.group(3), level=level, ordered=True, number=m.group(2))
            i += 1
            continue

        # 无序列表
        m = re.match(r"^(\s*)[-*+]\s+(.*)$", line)
        if m:
            level = len(m.group(1)) // 2
            bullet(doc, m.group(2), level=level)
            i += 1
            continue

        body(doc, stripped)
        i += 1

    flush_table()
    os.makedirs(os.path.dirname(docx_path), exist_ok=True)
    doc.save(docx_path)
    print(f"[docx] {docx_path}")


def main():
    os.makedirs(FIGS, exist_ok=True)
    os.makedirs(OUT, exist_ok=True)
    targets = [
        ("01-PRD.md", "01-需求规格说明书(PRD).docx"),
        ("02-设计文档.md", "02-系统设计文档.docx"),
        ("03-测试文档.md", "03-测试文档.docx"),
    ]
    for src, dst in targets:
        print(f"\n=== {src} ===")
        convert(os.path.join(DOCS, src), os.path.join(OUT, dst))


if __name__ == "__main__":
    main()
