#!/usr/bin/env python3
"""Build the NiConn user manual PDF (cover + TOC + chapters + figures).

Pipeline:
  1. USER_MANUAL.md -> HTML (python-markdown)
  2. headless Chrome (CDP Page.printToPDF) renders body + cover
  3. two-pass TOC page numbers via pdftotext
  4. pdfunite merges cover + body -> docs/NiConn_User_Manual_v2.2.6.pdf
"""
from __future__ import annotations

import base64
import html
import json
import re
import shutil
import socket
import subprocess
import sys
import tempfile
import time
import urllib.request
from pathlib import Path

import markdown
import websocket

HERE = Path(__file__).resolve().parent
DOCS = HERE.parent
MD_PATH = DOCS / "USER_MANUAL.md"
BUILD = HERE / "build"
OUT_PDF = DOCS / "NiConn_User_Manual_v2.2.6.pdf"
CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"

HEADER_TEMPLATE = """
<div style="width:100%; font-family:'PingFang SC','Hiragino Sans GB',sans-serif; font-size:7.5px; color:#8a8e95; padding:0 0.62in; display:flex; justify-content:space-between; align-items:center;">
  <span style="letter-spacing:.08em;">NiConn 使用手册 · v2.2.6</span>
  <span>尼康 Z50II 无线控制 · 连接 / 取景 / 工具 / 相册 / 水印</span>
</div>"""

FOOTER_TEMPLATE = """
<div style="width:100%; font-family:'PingFang SC','Hiragino Sans GB',sans-serif; font-size:7.5px; color:#8a8e95; padding:0 0.62in; display:flex; justify-content:space-between; align-items:center;">
  <span>界面图片均为浅色主题模拟示意图，请以真机实际显示为准</span>
  <span>第 <span class="pageNumber"></span> / <span class="totalPages"></span> 页</span>
</div>"""


# --------------------------------------------------------------------------- #
# Minimal Chrome DevTools Protocol client
# --------------------------------------------------------------------------- #
class ChromeCdp:
    def __init__(self) -> None:
        self.tmp = Path(tempfile.mkdtemp(prefix="niconn-pdf-"))
        s = socket.socket()
        s.bind(("127.0.0.1", 0))
        self.port = s.getsockname()[1]
        s.close()
        self.proc = subprocess.Popen(
            [
                CHROME, "--headless=new", "--disable-gpu", "--hide-scrollbars",
                f"--remote-debugging-port={self.port}", "--remote-allow-origins=*",
                f"--user-data-dir={self.tmp}", "--allow-file-access-from-files",
                "--no-first-run", "--no-default-browser-check", "about:blank",
            ],
            stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
        )
        self.ws = None
        self._next_id = 0
        self._connect()

    def _connect(self) -> None:
        deadline = time.time() + 20
        page = None
        while time.time() < deadline:
            try:
                with urllib.request.urlopen(f"http://127.0.0.1:{self.port}/json/list", timeout=2) as r:
                    targets = json.load(r)
                pages = [t for t in targets if t.get("type") == "page"]
                if pages:
                    page = pages[0]
                    break
            except Exception:
                time.sleep(0.25)
        if page is None:
            raise RuntimeError("Chrome did not expose a page target")
        self.ws = websocket.create_connection(page["webSocketDebuggerUrl"], timeout=60, suppress_origin=True)
        self.ws.settimeout(60)

    def cmd(self, method: str, params: dict | None = None) -> dict:
        self._next_id += 1
        mid = self._next_id
        self.ws.send(json.dumps({"id": mid, "method": method, "params": params or {}}))
        while True:
            msg = json.loads(self.ws.recv())
            if msg.get("id") == mid:
                if "error" in msg:
                    raise RuntimeError(f"{method} failed: {msg['error']}")
                return msg.get("result", {})

    def render_pdf(
        self,
        html_path: Path,
        pdf_path: Path,
        *,
        display_header_footer: bool,
        prefer_css_page_size: bool = False,
        margin: dict | None = None,
    ) -> None:
        self.cmd("Page.enable")
        self.cmd("Page.navigate", {"url": html_path.as_uri()})
        deadline = time.time() + 30
        while time.time() < deadline:
            r = self.cmd(
                "Runtime.evaluate",
                {"expression": "document.readyState", "returnByValue": True},
            )
            if r.get("result", {}).get("value") == "complete":
                break
            time.sleep(0.15)
        # wait for fonts and images
        self.cmd(
            "Runtime.evaluate",
            {
                "expression": (
                    "Promise.all([document.fonts.ready, ...Array.from(document.images).map(img => "
                    "img.complete ? Promise.resolve() : new Promise(r => { img.onload = img.onerror = r; }))])"
                    ".then(() => true)"
                ),
                "awaitPromise": True,
                "returnByValue": True,
            },
        )
        time.sleep(0.35)
        params = {
            "printBackground": True,
            "displayHeaderFooter": display_header_footer,
            "preferCSSPageSize": prefer_css_page_size,
            "paperWidth": 8.27,
            "paperHeight": 11.69,
            "scale": 1.0,
        }
        if display_header_footer:
            params["headerTemplate"] = HEADER_TEMPLATE
            params["footerTemplate"] = FOOTER_TEMPLATE
        if margin:
            params["marginTop"] = margin["top"]
            params["marginBottom"] = margin["bottom"]
            params["marginLeft"] = margin["left"]
            params["marginRight"] = margin["right"]
        else:
            params.update({"marginTop": 0, "marginBottom": 0, "marginLeft": 0, "marginRight": 0})
        result = self.cmd("Page.printToPDF", params)
        pdf_path.write_bytes(base64.b64decode(result["data"]))

    def close(self) -> None:
        try:
            if self.ws:
                try:
                    self.cmd("Browser.close")
                except Exception:
                    pass
                self.ws.close()
        finally:
            try:
                self.proc.wait(timeout=5)
            except Exception:
                self.proc.kill()
            shutil.rmtree(self.tmp, ignore_errors=True)


# --------------------------------------------------------------------------- #
# Markdown / TOC
# --------------------------------------------------------------------------- #
HEADING_RE = re.compile(r"^(#{1,2})\s+(.+?)\s+\{#([\w-]+)\}\s*$")
CLEAN_RE = re.compile(r"\*\*|`")


def parse_headings(md_text: str) -> list[tuple[int, str, str]]:
    out = []
    for line in md_text.splitlines():
        m = HEADING_RE.match(line)
        if m:
            title = CLEAN_RE.sub("", m.group(2)).strip()
            out.append((len(m.group(1)), title, m.group(3)))
    return out


def norm(s: str) -> str:
    return re.sub(r"\s+", "", s)


def build_toc_html(headings: list[tuple[int, str, str]], pages: dict[str, int | None]) -> str:
    groups: list[list[str]] = []
    for level, title, anchor in headings:
        pg = pages.get(anchor)
        pg_txt = str(pg) if pg is not None else "—"
        cls = "l1" if level == 1 else "l2"
        row = (
            f'<a class="toc-row {cls}" href="#{anchor}">'
            f'<span class="tt">{html.escape(title)}</span>'
            f'<span class="dots"></span><span class="pg">{pg_txt}</span></a>'
        )
        if level == 1 or not groups:
            groups.append([row])
        else:
            groups[-1].append(row)
    groups_html = "".join(f'<div class="toc-group">{"".join(g)}</div>' for g in groups)
    return f"""
<section class="toc-page">
  <div class="toc-top">
    <h1>目录</h1>
    <span class="sub">CONTENTS</span>
  </div>
  <p class="toc-lead">NiConn v2.2.6 完整操作指南：每个功能有什么用 + 怎么用，技术实现统一收入附录；覆盖 5 个功能 Tab、9 个工具、41 项参数设置与 17 张模拟流程图。</p>
  <div class="toc-cols">{groups_html}</div>
  <div class="toc-note">
    <b>阅读提示</b>　本手册插图均为浅色主题的<b>模拟示意图</b>，图中数值为演示数据；实际界面与可用项会因相机型号、固件版本、拍摄模式、语言与主题设置不同而略有差异。带「提示 / 注意」的引用块给出了建议、限制与风险说明；手势操作可快速查阅附录 A。
  </div>
  <div class="toc-meta">
    <span>NiConn v2.2.6（versionCode 35） · Android 8.0+</span>
    <span>尼康 Z50II（固件 V1.04 实测） · 更新 2027-01-03</span>
  </div>
</section>"""


def markdown_to_html(md_text: str, toc_html: str) -> str:
    # Drop the Markdown front-matter (title + metadata) — the PDF uses the cover
    # page and the TOC page instead, so chapters start right after the TOC.
    idx = md_text.index("<!-- TOC -->")
    md_work = md_text[idx:].replace("<!-- TOC -->", "\n\n@@TOC@@\n\n")
    body = markdown.markdown(
        md_work,
        extensions=["tables", "attr_list", "fenced_code", "sane_lists", "md_in_html"],
    )
    body = body.replace("<p>@@TOC@@</p>", toc_html).replace("@@TOC@@", toc_html)
    # Use JPEG copies of the figures in the PDF (much smaller than lossless PNG).
    body = re.sub(
        r'src="manual/figures/([^"]+)\.png"',
        r'src="manual/build/figjpg/\1.jpg"',
        body,
    )

    # Keep small tables on one page (long tables are allowed to split with repeated headers).
    def mark_table(m: re.Match) -> str:
        table = m.group(0)
        rows = table.count("<tr")
        return table.replace("<table>", '<table class="keep-table">', 1) if rows <= 13 else table

    body = re.sub(r"<table>.*?</table>", mark_table, body, flags=re.S)
    base = DOCS.as_uri() + "/"
    return f"""<!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
<base href="{base}">
<link rel="stylesheet" href="manual/manual_print.css">
</head><body>{body}</body></html>"""


def pdf_page_texts(pdf: Path) -> list[str]:
    out = subprocess.check_output(["pdftotext", "-layout", str(pdf), "-"]).decode("utf-8", "replace")
    pages = out.split("\f")
    if pages and not pages[-1].strip():
        pages.pop()
    return pages


def map_headings_to_pages(pages: list[str], headings: list[tuple[int, str, str]]) -> dict[str, int | None]:
    norm_pages = [norm(p) for p in pages]
    result: dict[str, int | None] = {}
    for level, title, anchor in headings:
        target = norm(title)
        found = None
        # skip page 0 (TOC page); body page number = index + 1
        for idx in range(1, len(norm_pages)):
            if target in norm_pages[idx]:
                found = idx + 1
                break
        result[anchor] = found
        if found is None:
            print(f"  [warn] heading not located in PDF: {title} (#{anchor})", file=sys.stderr)
    return result


# --------------------------------------------------------------------------- #
# Cover page
# --------------------------------------------------------------------------- #
def cover_html() -> str:
    cover_img = (DOCS / "manual" / "figures" / "fig-00-cover.png").as_uri()
    icon_img = (DOCS / "manual" / "assets" / "icon.png").as_uri()
    return f"""<!doctype html><html lang="zh-CN"><head><meta charset="utf-8"><style>
@page {{ size: A4; margin: 0; }}
* {{ box-sizing: border-box; margin: 0; padding: 0; }}
html, body {{ width: 210mm; height: 297mm; overflow: hidden; }}
body {{
  font-family: "PingFang SC", "Hiragino Sans GB", "Noto Sans SC", "Helvetica Neue", sans-serif;
  color: #1b1c1e; background: #f2f1ee; -webkit-print-color-adjust: exact; print-color-adjust: exact;
}}
.cover {{
  position: relative; width: 210mm; height: 297mm; overflow: hidden;
  background:
    radial-gradient(120mm 90mm at 100% 0%, rgba(224,160,48,.2), transparent 65%),
    radial-gradient(110mm 90mm at 0% 100%, rgba(224,160,48,.10), transparent 65%),
    #f2f1ee;
}}
.cover::before {{
  content: ""; position: absolute; inset: 0; pointer-events: none;
  background-image:
    linear-gradient(rgba(27,28,30,.045) 1px, transparent 1px),
    linear-gradient(90deg, rgba(27,28,30,.045) 1px, transparent 1px);
  background-size: 12mm 12mm;
  -webkit-mask-image: radial-gradient(circle at 50% 40%, #000 0%, transparent 78%);
          mask-image: radial-gradient(circle at 50% 40%, #000 0%, transparent 78%);
}}
.topbar {{
  position: absolute; left: 16mm; right: 16mm; top: 12.5mm; z-index: 3;
  display: flex; justify-content: space-between; align-items: center;
}}
.brand {{ display: flex; align-items: center; gap: 3mm; font-family: "SF Mono","Menlo",monospace; font-size: 8pt; letter-spacing: .16em; color: #5f636a; }}
.brand img {{ width: 8mm; height: 8mm; border-radius: 2.2mm; box-shadow: 0 2mm 4mm -1.5mm rgba(0,0,0,.35); }}
.brand b {{ color: #a8690b; font-weight: 700; }}
.vpill {{ font-family: "SF Mono","Menlo",monospace; font-size: 7.4pt; letter-spacing: .16em; color: #555a61; background: rgba(255,255,255,.82); border: .5pt solid #e0dbd0; border-radius: 99px; padding: 2mm 3.6mm; }}
.hero {{ position: absolute; left: 0; top: 27mm; width: 210mm; height: 95.7mm; overflow: hidden; }}
.hero img {{ width: 100%; height: 100%; object-fit: cover; display: block; }}
.hero-line {{ position: absolute; left: 16mm; right: 16mm; top: 122.7mm; height: .6pt; background: #e0dbd0; }}
.content {{ position: absolute; left: 16mm; right: 16mm; top: 131mm; bottom: 14mm; display: flex; flex-direction: column; }}
.eyebrow {{ font-family: "SF Mono","Menlo",monospace; font-size: 8pt; letter-spacing: .22em; color: #a8690b; font-weight: 700; }}
h1 {{ font-size: 26pt; font-weight: 800; letter-spacing: -.6pt; line-height: 1.25; margin-top: 3.6mm; color: #1b1c1e; }}
h1 .hl {{ color: #a8690b; }}
.lead {{ margin-top: 3.4mm; font-size: 10.2pt; line-height: 1.72; color: #555a61; max-width: 172mm; }}
.pills {{ display: flex; flex-wrap: wrap; gap: 2.2mm; margin-top: 5mm; }}
.pill2 {{ font-size: 8.2pt; font-weight: 600; color: #3b3e43; background: rgba(255,255,255,.86); border: .5pt solid #e2ded5; border-radius: 99px; padding: 1.7mm 3.6mm; }}
.pill2.hot {{ background: #e0a030; color: #1a1305; border-color: #e0a030; }}
.features {{ display: grid; grid-template-columns: 1fr 1fr; gap: 2.6mm 7mm; margin-top: 6.2mm; }}
.feat {{ display: flex; gap: 2.4mm; align-items: flex-start; }}
.feat .num {{ font-family: "SF Mono","Menlo",monospace; font-size: 7.4pt; font-weight: 700; color: #a8690b; padding-top: .7mm; flex-shrink: 0; }}
.feat .ft {{ font-size: 9pt; font-weight: 700; color: #1b1c1e; }}
.feat .fd {{ font-size: 8pt; line-height: 1.55; color: #6c7077; margin-top: .4mm; }}
.meta-grid {{
  margin-top: auto; display: grid; grid-template-columns: 1fr 1.1fr 1.25fr; padding: 3.8mm 0;
  border-top: .8pt solid #ddd7cb; border-bottom: .8pt solid #ddd7cb; margin-bottom: 4mm; background: rgba(255,255,255,.45);
}}
.meta-cell {{ padding: 0 4mm; border-left: .5pt solid #e1dcd2; }}
.meta-cell:first-child {{ padding-left: 0; border-left: none; }}
.meta-cell .k {{ font-family: "SF Mono","Menlo",monospace; font-size: 7pt; letter-spacing: .14em; color: #8a8e95; }}
.meta-cell .v {{ font-size: 9.8pt; font-weight: 700; margin-top: 1.2mm; color: #1b1c1e; }}
.meta-cell .v small {{ font-weight: 500; color: #5f636a; font-size: 8.4pt; }}
.legal {{ font-size: 7.4pt; line-height: 1.65; color: #7a7f87; }}
.legal b {{ color: #5f636a; font-weight: 600; }}
</style></head><body>
<div class="cover">
  <div class="topbar">
    <div class="brand"><img src="{icon_img}" alt=""><span><b>Ni</b>Conn&nbsp;&nbsp;·&nbsp;&nbsp;用户使用手册&nbsp;&nbsp;·&nbsp;&nbsp;USER MANUAL</span></div>
    <div class="vpill">VERSION 2.2.6&nbsp;&nbsp;·&nbsp;&nbsp;2027-01</div>
  </div>
  <div class="hero"><img src="{cover_img}" alt=""></div>
  <div class="hero-line"></div>
  <div class="content">
    <div class="eyebrow">NIKON Z50II · WIRELESS CONTROL APP</div>
    <h1>连接 · 取景 · 工具 · 相册 · <span class="hl">水印</span></h1>
    <div class="lead">一本写给尼康 Z50II 用户与摄影爱好者的完整使用指南：每个功能先讲清楚「有什么用、适合什么场景」，再手把手说明「怎么用」。从热点配对与相机信息、实时取景与对焦，到 41 项参数设置与优化校准、自动包围、双模式间隔拍摄、B 门计时与水平仪、四个离线计算工具、相册与照片水印。</div>
    <div class="pills">
      <span class="pill2 hot">v2.2.6</span>
      <span class="pill2">Android 8.0+</span>
      <span class="pill2">浅色主题模拟界面图</span>
      <span class="pill2">17 张流程插图</span>
      <span class="pill2">常见问题与手势速查</span>
    </div>
    <div class="features">
      <div class="feat"><span class="num">01</span><div><div class="ft">连接与相机信息</div><div class="fd">热点 / STA 三步配对、快速重连；型号、固件、镜头、快门次数、电量、SD 卡与后台保活</div></div></div>
      <div class="feat"><span class="num">02</span><div><div class="ft">实时取景与对焦</div><div class="fd">点按对焦、对焦模式胶囊、五参数内联滚轮、0.8s 实时同步、电子快门与横屏网格线</div></div></div>
      <div class="feat"><span class="num">03</span><div><div class="ft">41 项参数设置与优化校准</div><div class="fd">曝光 / 曝光辅助 / 色彩与测光 / 画质 / 镜头校正 / HDR / 对焦 / 闪光灯 8 组参数；内置 / 创意 / 自定义优化校准实时查询与微调</div></div></div>
      <div class="feat"><span class="num">04</span><div><div class="ft">自动包围、间隔拍摄与电子快门</div><div class="fd">曝光 / 白平衡 / ADL 包围、双模式间隔拍摄、B 门计时与相机水平仪；参数页持久电子快门与拍摄临时电子快门</div></div></div>
      <div class="feat"><span class="num">05</span><div><div class="ft">实用计算工具</div><div class="fd">ND 长曝光、景深 / 超焦距、等效焦距 / 视角、存储 / 续航估算，四个工具均可离线使用</div></div></div>
      <div class="feat"><span class="num">06</span><div><div class="ft">相册与照片水印</div><div class="fd">JPG / NEF 筛选、大图与 EXIF、滑动多选、批量下载删除；经典 / 艺术水印本地渲染</div></div></div>
    </div>
    <div class="meta-grid">
      <div class="meta-cell"><div class="k">VERSION</div><div class="v">v2.2.6 <small>versionCode 35</small></div></div>
      <div class="meta-cell"><div class="k">UPDATED</div><div class="v">2027-01-03</div></div>
      <div class="meta-cell"><div class="k">TESTED WITH</div><div class="v">Nikon Z50II <small>固件 V1.04 · 小米 15</small></div></div>
    </div>
    <div class="legal"><b>声明</b>　本手册对应独立第三方兼容工具 NiConn（与 Nikon Corporation 无隶属、合作或授权关系）。手册中的界面图片均为浅色主题模拟示意图，图中数值为演示数据，请以真机实际显示为准。项目采用 PolyForm Noncommercial License 1.0.0（非商用）并附加相关排除条款，详见项目 LICENSE。</div>
  </div>
</div>
</body></html>"""


def prepare_jpg_figures() -> None:
    from PIL import Image
    out_dir = BUILD / "figjpg"
    out_dir.mkdir(parents=True, exist_ok=True)
    for src in sorted((HERE / "figures").glob("fig-*.png")):
        im = Image.open(src).convert("RGB")
        im.save(out_dir / f"{src.stem}.jpg", "JPEG", quality=88, optimize=True, progressive=True)


def main() -> None:
    BUILD.mkdir(parents=True, exist_ok=True)
    prepare_jpg_figures()
    md_text = MD_PATH.read_text(encoding="utf-8")
    headings = parse_headings(md_text)
    print(f"headings: {len(headings)} ({sum(1 for h in headings if h[0] == 1)} chapters)")

    cdp = ChromeCdp()
    try:
        # ---------- cover ----------
        cover = BUILD / "cover.html"
        cover.write_text(cover_html(), encoding="utf-8")
        cdp.render_pdf(cover, BUILD / "cover.pdf", display_header_footer=False, prefer_css_page_size=True)

        # ---------- body pass 1 (placeholder page numbers) ----------
        pages1: dict[str, int | None] = {a: None for _, _, a in headings}
        body1_html = BUILD / "body_pass1.html"
        body1_html.write_text(markdown_to_html(md_text, build_toc_html(headings, pages1)), encoding="utf-8")
        body1_pdf = BUILD / "body_pass1.pdf"
        margin = {"top": 0.62, "bottom": 0.6, "left": 0.64, "right": 0.64}
        cdp.render_pdf(
            body1_html, body1_pdf, display_header_footer=True, prefer_css_page_size=False, margin=margin,
        )
        texts = pdf_page_texts(body1_pdf)
        # sanity: TOC must fit on body page 1 (PDF page index 0), chapter 1 starts page 2
        toc_ok = norm("附录 D 术语表") in norm(texts[0]) and "1.快速开始" in norm(texts[1])
        print(f"TOC fits single page: {toc_ok}; body pages: {len(texts)}")
        page_map = map_headings_to_pages(texts, headings)
        for lvl, title, anchor in headings:
            if lvl == 1:
                print(f"  {title} -> p.{page_map.get(anchor)}")

        # ---------- body pass 2 (TOC with page numbers) ----------
        body_html = BUILD / "body.html"
        body_html.write_text(markdown_to_html(md_text, build_toc_html(headings, page_map)), encoding="utf-8")
        body_pdf = BUILD / "body.pdf"
        cdp.render_pdf(
            body_html, body_pdf, display_header_footer=True, prefer_css_page_size=False, margin=margin,
        )
        texts2 = pdf_page_texts(body_pdf)
        page_map2 = map_headings_to_pages(texts2, headings)
        if page_map2 != page_map:
            print("page map shifted after TOC fill, rebuilding once more ...")
            page_map = page_map2
            body_html.write_text(markdown_to_html(md_text, build_toc_html(headings, page_map)), encoding="utf-8")
            cdp.render_pdf(
                body_html, body_pdf, display_header_footer=True, prefer_css_page_size=False, margin=margin,
            )
            texts2 = pdf_page_texts(body_pdf)
            print("final body pages:", len(texts2))
        if page_map2 != page_map:
            print("  [warn] page map still unstable; continue anyway", file=sys.stderr)
    finally:
        cdp.close()

    # ---------- merge ----------
    if OUT_PDF.exists():
        OUT_PDF.unlink()
    subprocess.run(["pdfunite", str(BUILD / "cover.pdf"), str(BUILD / "body.pdf"), str(OUT_PDF)], check=True)
    info = subprocess.check_output(["pdfinfo", str(OUT_PDF)]).decode("utf-8", "replace")
    pages_line = next((l for l in info.splitlines() if l.startswith("Pages:")), "?")
    print(f"written: {OUT_PDF}")
    print(f"  {pages_line}")
    print(f"  size: {OUT_PDF.stat().st_size / 1024 / 1024:.2f} MB")


if __name__ == "__main__":
    main()
