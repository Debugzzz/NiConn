#!/usr/bin/env python3
"""Generate simulated UI figures for the NiConn user manual.

All figures are hand-built HTML/CSS mockups (not real device screenshots),
rendered to PNG with headless Chrome. Output:
  docs/manual/figures/fig-*.png
  docs/manual/html/fig-*.html
"""
from __future__ import annotations

import subprocess
from pathlib import Path

HERE = Path(__file__).resolve().parent
ASSETS = HERE / "assets"
HTML_DIR = HERE / "html"
FIG_DIR = HERE / "figures"
CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
SCALE = "1.5"

# --------------------------------------------------------------------------- #
# Icons (24x24 stroke icons, consistent with Material outlined style)
# --------------------------------------------------------------------------- #
ICON_PATHS = {
    "wifi": '<path d="M2.5 8.8a14 14 0 0 1 19 0"/><path d="M5.8 12.2a9.2 9.2 0 0 1 12.4 0"/><path d="M9.1 15.6a4.5 4.5 0 0 1 5.8 0"/><circle cx="12" cy="19" r="1" fill="currentColor" stroke="none"/>',
    "camera": '<path d="M3 8.5A2.5 2.5 0 0 1 5.5 6h1.6l1.2-2h7.4l1.2 2h1.6A2.5 2.5 0 0 1 21 8.5v8A2.5 2.5 0 0 1 18.5 19h-13A2.5 2.5 0 0 1 3 16.5z"/><circle cx="12" cy="12.3" r="3.6"/>',
    "tools": '<path d="M4 7h9M17 7h3M4 17h3M11 17h9"/><circle cx="15" cy="7" r="2"/><circle cx="8" cy="17" r="2"/>',
    "gallery": '<rect x="3" y="4" width="18" height="16" rx="2.5"/><circle cx="8.5" cy="9.5" r="1.7"/><path d="M4 17l5-5 4 4 2.5-2.5L20 17"/>',
    "brush": '<path d="M14.5 4.5l5 5L10 19H5v-5z"/><path d="M12.5 6.5l5 5"/><path d="M5 19c1.5 1.5 4 1.2 4.5-.8"/>',
    "gear": '<circle cx="12" cy="12" r="3"/><path d="M19.4 15a1.7 1.7 0 0 0 .3 1.9l.1.1a2 2 0 1 1-2.8 2.8l-.1-.1a1.7 1.7 0 0 0-1.9-.3 1.7 1.7 0 0 0-1 1.5V21a2 2 0 1 1-4 0v-.1a1.7 1.7 0 0 0-1.1-1.5 1.7 1.7 0 0 0-1.9.3l-.1.1a2 2 0 1 1-2.8-2.8l.1-.1a1.7 1.7 0 0 0 .3-1.9 1.7 1.7 0 0 0-1.5-1H3a2 2 0 1 1 0-4h.1a1.7 1.7 0 0 0 1.5-1.1 1.7 1.7 0 0 0-.3-1.9l-.1-.1a2 2 0 1 1 2.8-2.8l.1.1a1.7 1.7 0 0 0 1.9.3h.1a1.7 1.7 0 0 0 1-1.5V3a2 2 0 1 1 4 0v.1a1.7 1.7 0 0 0 1 1.5 1.7 1.7 0 0 0 1.9-.3l.1-.1a2 2 0 1 1 2.8 2.8l-.1.1a1.7 1.7 0 0 0-.3 1.9v.1a1.7 1.7 0 0 0 1.5 1H21a2 2 0 1 1 0 4h-.1a1.7 1.7 0 0 0-1.5 1z"/>',
    "chevL": '<path d="M15 5l-7 7 7 7"/>',
    "chevR": '<path d="M9 5l7 7-7 7"/>',
    "chevD": '<path d="M5 9l7 7 7-7"/>',
    "check": '<path d="M5 12.5l4.5 4.5L19 7.5"/>',
    "refresh": '<path d="M20 11a8 8 0 0 0-14.5-4"/><path d="M4 4v4h4"/><path d="M4 13a8 8 0 0 0 14.5 4"/><path d="M20 20v-4h-4"/>',
    "folder": '<path d="M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z"/>',
    "selectAll": '<rect x="4" y="4" width="16" height="16" rx="3"/><path d="M8 12l3 3 5-6"/>',
    "download": '<path d="M12 4v11"/><path d="M7 10l5 5 5-5"/><path d="M4 20h16"/>',
    "trash": '<path d="M4 7h16"/><path d="M9 7V4h6v3"/><path d="M6 7l1 13h10l1-13"/>',
    "info": '<circle cx="12" cy="12" r="9"/><path d="M12 11v5"/><circle cx="12" cy="8" r="1" fill="currentColor" stroke="none"/>',
    "rotate": '<path d="M4 7h11a4 4 0 0 1 4 4v1"/><path d="M7 4L4 7l3 3"/><path d="M20 17H9a4 4 0 0 1-4-4v-1"/><path d="M17 20l3-3-3-3"/>',
    "close": '<path d="M6 6l12 12M18 6L6 18"/>',
    "play": '<path d="M7 5l12 7-12 7z" fill="currentColor" stroke="none"/>',
    "pause": '<rect x="6" y="5" width="4" height="14" rx="1" fill="currentColor" stroke="none"/><rect x="14" y="5" width="4" height="14" rx="1" fill="currentColor" stroke="none"/>',
    "stop": '<rect x="6" y="6" width="12" height="12" rx="2" fill="currentColor" stroke="none"/>',
    "rotateScreen": '<rect x="4" y="7" width="12" height="10" rx="2"/><path d="M19 8a7 7 0 0 1 0 8"/>',
    "clock": '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
    "sd": '<path d="M7 3h8l3 3v15H7z"/><path d="M10 3v4M13 3v4M16 3v4"/>',
    "addPhoto": '<rect x="3" y="4" width="18" height="16" rx="2.5"/><circle cx="8.5" cy="9.5" r="1.5"/><path d="M4 17l5-5 4 4 2-2 5 5"/><path d="M18 4v4M16 6h4"/>',
    "save": '<path d="M5 4h11l3 3v13H5z"/><path d="M8 4v5h7V4M8 20v-6h8v6"/>',
    "swap": '<path d="M7 4L3 8l4 4M3 8h14a3 3 0 0 1 3 3v1"/><path d="M17 20l4-4-4-4M21 16H7a3 3 0 0 1-3-3v-1"/>',
    "timer": '<circle cx="12" cy="13" r="8"/><path d="M12 9v4l2.5 1.5"/><path d="M9 2h6"/>',
    "arrowDown": '<path d="M12 4v14"/><path d="M6 12l6 6 6-6"/>',
    "stack": '<rect x="4" y="4" width="16" height="12" rx="2"/><path d="M6 20h12"/>',
    "grid": '<rect x="4" y="4" width="7" height="7" rx="1.5"/><rect x="13" y="4" width="7" height="7" rx="1.5"/><rect x="4" y="13" width="7" height="7" rx="1.5"/><rect x="13" y="13" width="7" height="7" rx="1.5"/>',
    "preview": '<path d="M2 12s3.5-6 10-6 10 6 10 6-3.5 6-10 6-10-6-10-6z"/><circle cx="12" cy="12" r="2.8"/>',
    "focus": '<circle cx="12" cy="12" r="6.2"/><path d="M12 2.5v4M12 17.5v4M2.5 12h4M17.5 12h4"/><circle cx="12" cy="12" r="1.4" fill="currentColor" stroke="none"/>',
    "bolt": '<path d="M13 2L5 13.5h5.4L9.5 22 19 10.2h-5.6z" fill="currentColor" stroke="none"/>',
    "bracket": '<path d="M5 18V10"/><path d="M12 18V5"/><path d="M19 18v-6"/><path d="M3 20h18"/>',
    "lock": '<rect x="5" y="10" width="14" height="10" rx="2.5"/><path d="M8 10V7a4 4 0 0 1 8 0v3"/>',
    "level": '<rect x="3" y="8" width="18" height="8" rx="3"/><path d="M7 12h10"/><circle cx="12" cy="12" r="1.8" fill="currentColor" stroke="none"/>',
    "slider": '<path d="M4 7h16M4 17h16"/><circle cx="9" cy="7" r="2.2" fill="#fff"/><circle cx="15" cy="17" r="2.2" fill="#fff"/>',
}
TAB_ICONS = ["wifi", "camera", "tools", "gallery", "brush"]
TAB_LABELS = ["连接", "取景", "工具", "相册", "水印"]


def ic(name: str, size: float = 18, sw: float = 1.8, cls: str = "") -> str:
    return (
        f'<svg class="{cls}" width="{size}" height="{size}" viewBox="0 0 24 24" fill="none" '
        f'stroke="currentColor" stroke-width="{sw}" stroke-linecap="round" stroke-linejoin="round">'
        f"{ICON_PATHS[name]}</svg>"
    )


# --------------------------------------------------------------------------- #
# Shared styles
# --------------------------------------------------------------------------- #
CSS = (HERE / "manual_light.css").read_text(encoding="utf-8")


# --------------------------------------------------------------------------- #
# Phone chrome helpers
# --------------------------------------------------------------------------- #
def statusbar(time: str = "9:41", battery: str = "86") -> str:
    return f"""
    <div class="statusbar">
      <span class="time">{time}</span>
      <span class="notch"></span>
      <span class="status-icons">
        <span class="sig"><i></i><i></i><i></i><i></i></span>
        {ic('wifi', 13, 1.9)}
        <span class="bat"><b style="width:{battery}%"></b></span>
      </span>
    </div>"""


def tabbar(active: int) -> str:
    items = []
    for i, (name, label) in enumerate(zip(TAB_ICONS, TAB_LABELS)):
        on = " on" if i == active else ""
        items.append(f'<div class="tab{on}"><span class="tic">{ic(name, 20, 1.75)}</span><span>{label}</span></div>')
    return f'<div class="tabbar">{"".join(items)}<div class="homebar"></div></div>'


def phone(body: str, tab: int | None = None, time: str = "9:41", battery: str = "86", screen_extra: str = "") -> str:
    chrome = tabbar(tab) if tab is not None else '<div class="homebar"></div>'
    return f"""
    <div class="phone">
      <div class="screen">
        {statusbar(time, battery)}
        {body}
        {screen_extra}
        {chrome}
      </div>
    </div>"""


def pcol(phone_html: str, num: str, title: str, sub: str = "") -> str:
    sub_html = f'<span class="sub">· {sub}</span>' if sub else ""
    return f'<div class="pcol">{phone_html}<div class="pcap"><b>{num}</b>{title}{sub_html}</div></div>'


# --------------------------------------------------------------------------- #
# Screen: connection
# --------------------------------------------------------------------------- #
def connect_idle_body(include_padding: bool = True) -> str:
    return f"""
    <div class="body conn-body">
      <div class="conn-top">
        <div class="wordmark"><span>Ni</span>Conn</div>
        <div class="icon-circle">{ic('gear', 18)}</div>
      </div>
      <div class="hero-ready">
        <div class="radar"><div class="radar-core">{ic('camera', 18)}</div></div>
        <div>
          <div class="chip-line"><span class="dot"></span>READY</div>
          <div class="hero-title">连接你的相机</div>
          <div class="hero-sub">通过手机热点与 PTP/IP 无线连接，无需数据线</div>
        </div>
      </div>
      <div class="steps">
        <div class="step"><span class="n">01</span><p>手机开启<b>移动热点</b>即可</p></div>
        <div class="step"><span class="n">02</span><p>相机：网络菜单 → 连接至智能设备 → Wi-Fi 连接 (STA 模式) → 创建配置文件并连接热点，停留在配对界面</p></div>
        <div class="step"><span class="n">03</span><p>回到 App，点击「开始发现」，选择相机完成配对</p></div>
      </div>
      <div class="card saved-card">
        <div class="saved-ico">{ic('camera', 19)}</div>
        <div class="saved-meta">
          <div class="tiny-label">连接过的相机</div>
          <div class="saved-name">Z50_2_8095684</div>
          <div class="saved-ip">192.168.43.1 · 上次连接</div>
        </div>
        <div class="pill-amber">连接</div>
        <div class="icon-ghost">{ic('trash', 16)}</div>
      </div>
      <div class="btn-primary">{ic('wifi', 17)} 开始发现</div>
    </div>"""


def pairing_body() -> str:
    return f"""
    <div class="body">
      <div class="conn-top" style="padding: 2px 22px 0;">
        <div class="wordmark"><span>Ni</span>Conn</div>
        <div class="icon-circle">{ic('gear', 18)}</div>
      </div>
      <div class="pair-wrap">
        <div class="card pair-card">
          <div class="pair-ok">{ic('check', 30, 2.2)}</div>
          <div class="pair-title">配对成功</div>
          <div class="pair-code">4821</div>
          <div class="pair-hint">请在相机上按 OK，等待相机显示「正在连接」，然后点击重新连接。</div>
        </div>
        <div class="btn-primary" style="margin-top: 4px;">重新连接</div>
        <div class="btn-ghost">取消</div>
      </div>
    </div>"""


def connected_body() -> str:
    return f"""
    <div class="body" style="padding: 0 18px;">
      <div class="conn-top" style="padding: 2px 0 0;">
        <div class="wordmark"><span>Ni</span>Conn</div>
        <div class="icon-circle">{ic('gear', 18)}</div>
      </div>
      <div class="conn-hero">
        <div class="cam-img"><img src="../assets/z50ii.webp" alt="Nikon Z50II"></div>
        <div class="cam-model">Nikon Z50II</div>
        <div class="cam-fw">Ver. 1.04</div>
        <div class="cam-wifi">
          {ic('wifi', 21, 1.8)}
          <div class="cam-wifi-row"><span>已通过热点连接</span><span class="dis">断开</span></div>
        </div>
        <div class="hero-stats">
          <div class="hstat">{ic('clock', 21, 1.9)} 18,426 次</div>
          <div class="hstat"><span class="battery-glyph"><i style="width:86%"></i></span> 86%</div>
        </div>
        <div class="sd-block">
          <div class="sd-row">{ic('sd', 20, 1.8)}<span class="lb">SD</span><span>1,284 张</span></div>
          <div class="sd-detail">已用 42.6 GB / 64 GB</div>
          <div class="sd-bar"><i></i></div>
        </div>
        <div class="lens-row">
          <div class="l">镜头</div>
          <div class="v">NIKKOR Z DX 16-50mm f/3.5-6.3 VR</div>
        </div>
      </div>
    </div>"""


# --------------------------------------------------------------------------- #
# Screen: settings drawer
# --------------------------------------------------------------------------- #
def settings_screen() -> str:
    def seg(labels, on=0):
        s = "".join(f'<div class="s{" on" if i == on else ""}">{x}</div>' for i, x in enumerate(labels))
        return f'<div class="seg">{s}</div>'

    def switch_row(t, s, on):
        return f'<div class="drow"><div class="txt"><div class="t">{t}</div><div class="s">{s}</div></div><div class="switch sm{" on" if on else ""}"><i></i></div></div>'

    drawer = f"""
    <div class="drawer">
      <div class="drawer-head">
        <div>
          <div class="wordmark"><span>Ni</span>Conn</div>
          <div class="drawer-sub">设置</div>
        </div>
        <div class="icon-circle" style="width:32px;height:32px;">{ic('close', 16)}</div>
      </div>
      <div class="dsec" style="margin-top:10px;">主题</div>
      <div class="dcard">{seg(["跟随系统", "浅色", "深色"], 0)}</div>
      <div class="dsec">语言</div>
      <div class="dcard">{seg(["跟随系统", "中文", "English"], 1)}</div>
      <div class="dsec">实时取景</div>
      <div class="dcard">
        <div style="padding: 3px 4px 0;">
          <div class="drow" style="padding:2px 4px 4px;"><div class="txt"><div class="t">帧率</div></div></div>
          {seg(["省电", "均衡", "流畅"], 2)}
          <div class="s" style="font-size:8.4px;padding:6px 4px 2px;color:#70747b;">省电约 5fps · 均衡约 12fps · 流畅最高约 60fps</div>
        </div>
        <div class="divider" style="margin:4px 0 0;"></div>
        {switch_row("默认横屏", "进入取景页时自动旋转为横屏", False)}
        <div class="divider"></div>
        {switch_row("屏幕常亮", "取景页保持屏幕不锁定", True)}
      </div>
      <div class="dsec">连接</div>
      <div class="dcard">
        {switch_row("后台保活", "连接相机后保持 Wi‑Fi 与相机会话（显示常驻通知；锁屏或切到后台不轻易断开）", True)}
      </div>
      <div class="dsec">相册</div>
      <div class="dcard">
        <div class="drow" style="padding: 4px 4px 2px;"><div class="txt"><div class="t">缩略图列数</div></div></div>
        {seg(["3", "4", "5"], 1)}
      </div>
      <div class="dsec">诊断</div>
      <div class="dcard flush">
        <div class="drow"><div class="txt"><div class="t">导出日志</div></div><span class="chev">{ic('chevR', 14)}</span></div>
        <div class="divider" style="margin:0 8px;"></div>
        <div class="drow"><div class="txt"><div class="t">清空日志</div></div><span class="chev">{ic('chevR', 14)}</span></div>
      </div>
      <div class="dsec">关于</div>
      <div class="dcard flush">
        <div class="drow"><div class="txt"><div class="t" style="font-weight:500;color:#3b3e43;">版本</div></div><span class="val">2.0.1</span></div>
        <div class="divider" style="margin:0 8px;"></div>
        <div class="drow"><div class="txt"><div class="t" style="font-weight:500;color:#3b3e43;">检查更新</div></div><span class="chev">{ic('chevR', 14)}</span></div>
        <div class="divider" style="margin:0 8px;"></div>
        <div class="drow"><div class="txt"><div class="t" style="font-weight:500;color:#3b3e43;">GitHub 仓库</div></div><span class="chev">{ic('chevR', 14)}</span></div>
      </div>
    </div>"""

    return f"""
    <div class="drawer-bg">
      {connect_idle_body()}
    </div>
    <div class="scrim"></div>
    {drawer}"""


# --------------------------------------------------------------------------- #
# Screen: live view
# --------------------------------------------------------------------------- #
def liveview_screen(wheel: bool = True, eshutter_on: bool = False, wheel_key: str = "ISO", focus: str = "AF-S") -> str:
    tiles = [
        ("曝光", "+0.0", False),
        ("白平衡", "日光", False),
        ("ISO", "400", wheel),
        ("快门", "1/250s", False),
        ("光圈", "f/2.8", False),
    ]
    if not wheel:
        tiles[2] = ("ISO", "400", False)
    tiles_html = "".join(
        f'<div class="ptile{" active" if active else ""}"><span class="pl">{l}</span><span class="pv">{v}</span></div>'
        for l, v, active in tiles
    )
    wheel_html = ""
    if wheel:
        wheel_html = f"""
        <div class="wheel">
          <div class="wtitle">{wheel_key}</div>
          <div class="wvals">
            <span class="wv">200</span><span class="wv">320</span><span class="wv sel">400</span><span class="wv">640</span><span class="wv">800</span><span class="wv">1250</span>
          </div>
          <div class="wclose">{ic('close', 15)}</div>
        </div>"""
    focus_html = f"""
      <div class="capbtn">{ic('focus', 11, 2)} 对焦 {focus}</div>"""
    eshut_html = f"""
      <div class="capbtn{" on" if eshutter_on else ""}">{ic('bolt', 11)} 使用电子快门</div>"""
    return f"""
    <div class="lv-body">
      <div class="viewfinder">
        <img class="vf-photo" src="../assets/photo.jpg" alt="">
        <div class="vf-photo-haze"></div>
        <div class="vf-grid"><i class="v1"></i><i class="v2"></i><i class="h1"></i><i class="h2"></i></div>
        <div class="vf-br tl"></div><div class="vf-br tr"></div><div class="vf-br bl"></div><div class="vf-br brr"></div>
        <div class="af-box" style="left: 47%; top: 43%;"></div>
        <div class="vf-chip"><span class="dot"></span>已连接</div>
        <div class="vf-rotate">{ic('rotateScreen', 18)}</div>
        <div class="vf-readout">LIVE · MJPEG 640×424</div>
      </div>
      <div class="controls">
        {wheel_html}
        <div class="ptiles">{tiles_html}</div>
        <div class="shutter-row">
          {focus_html}
          <div class="shutter-btn"><i></i></div>
          {eshut_html}
        </div>
      </div>
    </div>"""


def liveview_landscape() -> str:
    # Portrait-style controls block (430x220) rotated 90° into the right-side panel,
    # viewfinder stays upright on the left — mirroring the app's "controls rotate in place".
    controls = f"""
      <div class="controls">
        <div class="wheel">
          <div class="wtitle">ISO</div>
          <div class="wvals"><span class="wv">200</span><span class="wv">320</span><span class="wv sel">400</span><span class="wv">640</span><span class="wv">800</span><span class="wv">1250</span></div>
          <div class="wclose">{ic('close', 15)}</div>
        </div>
        <div class="ptiles">
          <div class="ptile"><span class="pl">光圈</span><span class="pv">f/2.8</span></div>
          <div class="ptile"><span class="pl">快门</span><span class="pv">1/250s</span></div>
          <div class="ptile active"><span class="pl">ISO</span><span class="pv">400</span></div>
          <div class="ptile"><span class="pl">白平衡</span><span class="pv">日光</span></div>
          <div class="ptile"><span class="pl">曝光</span><span class="pv">+0.0</span></div>
        </div>
        <div class="shutter-row">
          <div class="capbtn">{ic('focus', 11, 2)} 对焦 AF-S</div>
          <div class="shutter-btn"><i></i></div>
          <div class="capbtn">{ic('bolt', 11)} 使用电子快门</div>
        </div>
      </div>"""
    return f"""
    <div class="lphone">
      <div class="lscreen">
        <div class="land-left">
          <img class="vf-photo" src="../assets/photo.jpg" alt="">
          <div class="vf-photo-haze"></div>
          <div class="vf-grid"><i class="v1"></i><i class="v2"></i><i class="h1"></i><i class="h2"></i></div>
          <div class="vf-br tl"></div><div class="vf-br tr"></div><div class="vf-br bl"></div><div class="vf-br brr"></div>
          <div class="af-box" style="left: 46%; top: 42%;"></div>
          <div class="vf-chip"><span class="dot"></span>已连接</div>
          <div class="vf-rotate">{ic('rotateScreen', 18)}</div>
          <div class="vf-readout">LIVE · MJPEG 640×424</div>
        </div>
        <div class="land-right">
          <div class="land-rot">{controls}</div>
        </div>
      </div>
    </div>"""


# --------------------------------------------------------------------------- #
# Screens: tools home
# --------------------------------------------------------------------------- #
def tools_home_body() -> str:
    return f"""
    <div class="body tools-body">
      <div class="tools-head">
        <div class="eyebrow-mono">TOOLBOX&nbsp;&nbsp;/&nbsp;&nbsp;NIKON Z50II</div>
        <div class="tools-title-row">
          <h2>实用功能</h2>
          <span class="pill-good"><span class="dot" style="width:5px;height:5px;"></span>Z50II 已连接</span>
        </div>
        <div class="tools-sub">把参数算清楚，把时间拍下来</div>
      </div>
      <div style="height:9px;"></div>
      <div class="hubcard">
        <div class="hub-head">
          <div class="hub-icon">A</div>
          <div class="hub-meta">
            <div class="hub-eyebrow">当前模式</div>
            <div class="hub-title">光圈优先 <small style="font-size:8.6px;color:#70747b;font-weight:500;margin-left:5px;">快门由相机匹配</small></div>
          </div>
          <div class="hub-go">{ic('chevR', 15, 2.1)}</div>
        </div>
        <div class="hub-div"></div>
        <div class="hub-readouts">
          <div class="hub-ro"><div class="l">光圈</div><div class="v">f/2.8</div></div>
          <div class="hub-sep"></div>
          <div class="hub-ro"><div class="l">快门</div><div class="v">1/250s</div></div>
          <div class="hub-sep"></div>
          <div class="hub-ro"><div class="l">ISO</div><div class="v">400</div></div>
          <div class="hub-sep"></div>
          <div class="hub-ro"><div class="l">曝光</div><div class="v">+0.0</div></div>
        </div>
        <div class="hub-pills">
          <div class="hub-pill"><span>WB</span>日光</div>
          <div class="hub-pill"><span>AF</span>AF-S</div>
          <div class="hub-pill"><span>测光</span>矩阵</div>
        </div>
      </div>
      <div class="hubcard interval">
        <div class="hub-head">
          <div class="hub-icon">{ic('timer', 22, 2)}</div>
          <div class="hub-meta">
            <div class="hub-eyebrow">双模式</div>
            <div class="hub-title">间隔拍摄</div>
            <div class="hub-sub">App 控制 / 相机内置</div>
          </div>
          <div class="hub-go">{ic('chevR', 15, 2.1)}</div>
        </div>
        <div class="hub-div"></div>
        <div class="hub-summary">{ic('timer', 12, 2)} App 设置或读取相机设置 · 一键间隔拍摄</div>
        <div class="hub-pills">
          <div class="hub-pill">App 控制</div>
          <div class="hub-pill">相机内置</div>
          <div class="hub-pill">双模式</div>
        </div>
      </div>
      <div class="hubcard">
        <div class="hub-head">
          <div class="hub-icon">{ic('bracket', 22, 2.1)}</div>
          <div class="hub-meta">
            <div class="hub-eyebrow">相机当前包围</div>
            <div class="hub-title">自动包围</div>
            <div class="hub-sub">相机原生包围 · 曝光 / 白平衡 / ADL</div>
          </div>
          <div class="hub-go">{ic('chevR', 15, 2.1)}</div>
        </div>
        <div class="hub-div"></div>
        <div class="hub-readouts">
          <div class="hub-ro"><div class="l">当前模式</div><div class="v">A</div></div>
          <div class="hub-sep"></div>
          <div class="hub-ro"><div class="l">原包围</div><div class="v">OFF</div></div>
          <div class="hub-sep"></div>
          <div class="hub-ro"><div class="l">HDR</div><div class="v">OFF</div></div>
          <div class="hub-sep"></div>
          <div class="hub-ro"><div class="l">曝光步长</div><div class="v">1/3 档</div></div>
        </div>
        <div class="hub-pills">
          <div class="hub-pill"><span>AE</span>曝光</div>
          <div class="hub-pill"><span>WB</span>白平衡</div>
          <div class="hub-pill"><span>ADL</span>动态 D-Lighting</div>
        </div>
      </div>
      <div class="tsection"><span class="t">计算与参考</span></div>
      <div class="tgrid">
        <div class="tcard"><span class="badge">ND</span><div><div class="tt">ND 长曝光</div><div class="ts">减光镜下的快门换算</div></div></div>
        <div class="tcard"><span class="badge">DOF</span><div><div class="tt">景深 / 超焦距</div><div class="ts">对焦范围与超焦距</div></div></div>
        <div class="tcard"><span class="badge">1.5×</span><div><div class="tt">等效焦距 / 视角</div><div class="ts">DX ↔ FX 与视场角</div></div></div>
        <div class="tcard"><span class="badge">{ic('sd', 16, 1.9)}</span><div><div class="tt">存储 / 续航估算</div><div class="ts">按格式预估可拍张数</div></div></div>
      </div>
      <div class="tsection"><span class="t">拍摄辅助</span></div>
      <div style="display:flex;flex-direction:column;gap:6px;">
        <div class="trow"><span class="badge">{ic('timer', 16, 1.9)}</span><div><div class="tt">B 门 / 长曝光计时</div><div class="ts">读取相机快门，倒计时与 B 门控制</div></div><span class="arr">{ic('chevR', 15, 2)}</span></div>
        <div class="trow"><span class="badge">{ic('level', 16, 1.9)}</span><div><div class="tt">水平仪</div><div class="ts">相机水平、俯仰与竖拍参考</div></div><span class="arr">{ic('chevR', 15, 2)}</span></div>
      </div>
    </div>"""


# --------------------------------------------------------------------------- #
# Screens: interval shooting (App controlled)
# --------------------------------------------------------------------------- #
def interval_app_setup_screen() -> str:
    interval_chips = ["1 秒", "2 秒", "3 秒", "5 秒", "10 秒", "15 秒", "30 秒", "1 分", "2 分", "5 分", "10 分"]
    chips_html = "".join(f'<span class="chip{" on" if c == "5 秒" else ""}">{c}</span>' for c in interval_chips)

    def opt(title, sub, on):
        return f'<div class="opt-row"><div class="txt"><div class="ot">{title}</div><div class="os">{sub}</div></div><div class="switch sm{" on" if on else ""}"><i></i></div></div>'

    options = (
        opt("首张自动对焦", "开拍前单次对焦，减少失焦风险", True)
        + opt("熄屏守护", "锁屏后继续拍摄，显示常驻通知", True)
        + opt("拍摄提示音", "每张拍摄完成后轻提示", True)
        + opt("使用电子快门", "开始前开启静音模式，结束后恢复原设置", False)
    )
    return f"""
    <div class="subpage">
      <div class="topbar">
        <div class="back">{ic('chevL', 19)}</div>
        <div class="tb-text">
          <div class="crumb">实用功能&nbsp;&nbsp;/&nbsp;&nbsp;间隔拍摄</div>
          <div class="ttl">间隔拍摄</div>
        </div>
        <span class="pill-good"><span class="dot" style="width:5px;height:5px;"></span>Z50II 已连接</span>
      </div>
      <div class="sub-body" style="gap:7px;">
        <div class="mode-row">
          <div class="mode-card on">
            <div class="mt">App 控制 <span class="mode-check">{ic('check', 10, 3)}</span></div>
            <div class="ms">在 App 设置间隔与张数，按计划逐张触发相机拍摄</div>
          </div>
          <div class="mode-card">
            <div class="mt">相机内置</div>
            <div class="ms">在相机菜单设好间隔拍摄，App 读取配置并直接启停</div>
          </div>
        </div>
        <div class="navy-hero" style="height:142px;">
          <div class="chips">
            <span class="glasschip">{ic('play', 9)} 预计成片</span>
            <span class="glasschip mono">30 fps</span>
          </div>
          <div class="htitle" style="bottom:48px;">间隔拍摄</div>
          <div class="hsub" style="bottom:32px;">间隔拍摄 · 自动成片</div>
          <div class="hright" style="bottom:30px;"><div class="l">成片时长</div><div class="v">24.0 秒</div></div>
        </div>
        <div class="stat-overlap" style="margin-top:-12px; height:54px;">
          <div class="stat-cell"><div class="l">拍摄张数</div><div class="v">720<small>张</small></div></div>
          <div class="stat-sep"></div>
          <div class="stat-cell"><div class="l">拍摄时长</div><div class="v">01:00:00</div></div>
          <div class="stat-sep"></div>
          <div class="stat-cell"><div class="l">预计结束</div><div class="v">18:42</div></div>
        </div>
        <div class="sec-head" style="margin-top:1px;"><span class="t">拍摄计划</span><span class="r">自动换算</span></div>
        <div style="display:flex;justify-content:space-between;padding:0 2px;margin-top:-3px;">
          <span style="font-size:9.5px;color:#70747b;">拍摄间隔</span>
          <span style="font-size:9.5px;color:#9a630b;font-weight:600;">每 5 秒拍 1 张</span>
        </div>
        <div class="chips-scroll">{chips_html}</div>
        <div class="plan-card">
          <div class="plan-cell"><div><div class="pl">拍摄张数</div><div class="pv">720</div></div><span class="chev">{ic('chevD', 15)}</span></div>
          <div class="plan-sep"></div>
          <div class="plan-cell"><div><div class="pl">拍摄时长（点击切换）</div><div class="pv">01:00:00</div></div><span class="chev">{ic('chevD', 15)}</span></div>
        </div>
        <div class="clip-row">
          <span class="cl">成片时长 · 30 fps</span>
          <div class="seg"><span class="s">24</span><span class="s on">30</span><span class="s">60</span></div>
          <span class="cv">24.0 秒</span>
        </div>
        <div class="sec-head" style="margin-top:1px;"><span class="t">拍摄选项</span></div>
        <div class="opt-card">{options}</div>
        <div class="btn-primary sm" style="margin-top:2px;">{ic('play', 15)} 开始间隔拍摄</div>
        <div class="start-foot">预计 18:42 结束 · 约占 21.1 GB（按 RAW+JPG 估算）</div>
      </div>
    </div>"""


def interval_app_running_screen() -> str:
    return f"""
    <div class="subpage">
      <div class="topbar">
        <div class="back">{ic('chevL', 19)}</div>
        <div class="tb-text">
          <div class="crumb">APP&nbsp;·&nbsp;NIKON Z50II</div>
          <div class="ttl">间隔拍摄</div>
        </div>
        <span class="pill-good"><span class="dot" style="width:5px;height:5px;"></span>已连接</span>
      </div>
      <div class="run-body">
        <div class="progress-card">
          <div class="ptop">
            <div class="pbig">第 128 张 <small>/ 共 720 张</small></div>
            <div class="pct">18%</div>
          </div>
          <div class="pbar"><i style="width:18%"></i></div>
          <div class="ptimes"><span>开始 17:42</span><span>预计结束 18:42</span></div>
          <div class="pmetrics">
            <div class="pmetric"><div class="l">已用时间</div><div class="v">00:12:40</div></div>
            <div class="pmetric"><div class="l">剩余时间</div><div class="v">00:47:20</div></div>
            <div class="pmetric"><div class="l">已拍摄</div><div class="v">128/720</div></div>
          </div>
        </div>
        <div class="countdown-wrap">
          <div class="phase-chip" style="margin-bottom:16px;"><span class="dot" style="width:5px;height:5px;background:#e0a030;"></span>等待拍摄 · 拍摄中自动写卡</div>
          <div class="ring" style="background: conic-gradient(#e0a030 0deg 216deg, #e3e0d8 216deg 360deg);">
            <div class="inner"><div class="num">3</div><div class="unit">秒</div></div>
          </div>
          <div class="ring-cap">下一张倒计时</div>
          <div class="ring-sub">每 5 秒 / 张 · 按 start-to-start 节奏调度</div>
        </div>
        <div class="run-actions">
          <div class="run-actions-row">
            <div class="btn-ghost" style="color:#9a630b;gap:6px;">{ic('pause', 14)} 暂停拍摄</div>
            <div class="btn-danger">{ic('stop', 13)} 结束</div>
          </div>
        </div>
        <div class="run-foot">锁屏后继续拍摄，请保持相机连接 · 照片保存在相机存储卡</div>
      </div>
    </div>"""


# --------------------------------------------------------------------------- #
# Screens: interval shooting (camera built-in)
# --------------------------------------------------------------------------- #
def interval_builtin_setup_screen() -> str:
    return f"""
    <div class="subpage">
      <div class="topbar">
        <div class="back">{ic('chevL', 19)}</div>
        <div class="tb-text">
          <div class="crumb">实用功能&nbsp;&nbsp;/&nbsp;&nbsp;间隔拍摄</div>
          <div class="ttl">间隔拍摄</div>
        </div>
        <span class="pill-good"><span class="dot" style="width:5px;height:5px;"></span>Z50II 已连接</span>
      </div>
      <div class="sub-body" style="gap:7px;">
        <div class="mode-row">
          <div class="mode-card">
            <div class="mt">App 控制</div>
            <div class="ms">在 App 设置间隔与张数，按计划逐张触发相机拍摄</div>
          </div>
          <div class="mode-card on">
            <div class="mt">相机内置 <span class="mode-check">{ic('check', 10, 3)}</span></div>
            <div class="ms">在相机菜单设好间隔拍摄，App 读取配置并直接启停</div>
          </div>
        </div>
        <div class="navy-hero builtin-hero" style="height:112px;">
          <div class="chips">
            <span class="glasschip">相机内置</span>
            <span class="glasschip">一键启停</span>
          </div>
          <div class="htitle">相机内置间隔拍摄</div>
          <div class="hsub">原厂间隔 · 一键启停</div>
        </div>
        <div class="sec-head" style="margin-top:2px;"><span class="t">使用步骤</span></div>
        <div class="guide-card">
          <div class="guide-row"><span class="guide-num">1</span><div><div class="gt">先在相机菜单打开「间隔拍摄」</div><div class="gs">设置间隔、张数 / 次数、曝光平滑等；是否生成延时视频也由相机菜单决定。App 不能直接修改这些菜单参数。</div></div></div>
          <div class="guide-row"><span class="guide-num">2</span><div><div class="gt">连接相机后读取当前配置</div><div class="gs">连接后自动读取（也可点「重新读取」）。若连接后相机菜单不可用，请先在相机菜单设置好再连接。</div></div></div>
          <div class="guide-row"><span class="guide-num">3</span><div><div class="gt">点「开始间隔拍摄」启动并监控</div><div class="gs">直接启动相机内置间隔拍摄并监控进度，可随时停止；照片保存在相机存储卡。</div></div></div>
        </div>
        <div class="config-card">
          <div class="config-top">
            <span class="ct">相机当前配置</span>
            <span class="reload">{ic('refresh', 11)} 重新读取</span>
          </div>
          <div class="config-grid">
            <div class="config-stat"><div class="l">总张数</div><div class="v">300<small>张</small></div></div>
            <div class="config-stat"><div class="l">总时长</div><div class="v">04:59:03</div></div>
          </div>
          <div class="config-interval">约每 1 分钟 1 张（以相机菜单为准）</div>
          <div class="config-note">读取自相机菜单；App 无法修改，请到相机菜单调整。</div>
        </div>
        <div class="shotopt-card">
          <div class="so-title">拍摄选项</div>
          <div class="so-row">
            <div class="txt">
              <div class="ot">使用电子快门</div>
              <div class="os">开始前开启相机静音模式（电子快门），结束或停止后恢复原设置</div>
            </div>
            <div class="switch sm"><i></i></div>
          </div>
        </div>
        <div class="btn-primary sm" style="margin-top:2px;">{ic('play', 15)} 开始间隔拍摄</div>
        <div class="start-foot">App 直接调用相机内置间隔拍摄；照片保留在相机存储卡，可在相册查看</div>
      </div>
    </div>"""


def interval_builtin_running_screen() -> str:
    return f"""
    <div class="subpage">
      <div class="topbar">
        <div class="back">{ic('chevL', 19)}</div>
        <div class="tb-text">
          <div class="crumb">相机内置&nbsp;·&nbsp;NIKON Z50II</div>
          <div class="ttl">间隔拍摄</div>
        </div>
        <span class="pill-good"><span class="dot" style="width:5px;height:5px;"></span>已连接</span>
      </div>
      <div class="run-body">
        <div class="progress-card">
          <div style="display:flex;align-items:center;justify-content:space-between;">
            <span class="phase-chip"><span class="dot" style="width:5px;height:5px;background:#e0a030;"></span>间隔拍摄中</span>
            <span style="font-size:9px;color:#70747b;">相机独立拍摄</span>
          </div>
          <div style="font-size:10px;color:#70747b;margin-top:7px;">相机正在按机内菜单设置间隔拍摄</div>
          <div style="display:flex;justify-content:space-between;align-items:baseline;margin-top:11px;">
            <span style="font-size:9.5px;color:#70747b;letter-spacing:.06em;">拍摄进度</span>
            <span class="pct" style="font-size:15px;">14%</span>
          </div>
          <div style="font-size:14px;font-weight:800;margin-top:2px;">已拍摄 42 <span style="font-weight:500;font-size:11px;color:#70747b;">/ 总张数 300 张</span></div>
          <div class="pbar"><i style="width:14%"></i></div>
          <div class="ptimes"><span>开始于 17:42</span><span>预计结束 22:41</span></div>
          <div class="pmetrics">
            <div class="pmetric"><div class="l">已用时间</div><div class="v">00:07:00</div></div>
            <div class="pmetric"><div class="l">预计剩余</div><div class="v">04:16:00</div></div>
            <div class="pmetric"><div class="l">相机总时长</div><div class="v">04:59:03</div></div>
          </div>
        </div>
        <div class="countdown-wrap">
          <div class="ring" style="width:176px;height:176px;background: conic-gradient(#e0a030 0deg 50deg, #e3e0d8 50deg 360deg);">
            <div class="inner"><div class="num" style="font-size:48px;">42<span style="font-size:16px;color:#70747b;letter-spacing:0;font-weight:600;">/300</span></div><div class="unit">已拍摄张数</div></div>
          </div>
          <div class="ring-cap">相机内置 · 间隔拍摄中</div>
          <div class="ring-sub">由相机按机内菜单设置自动逐张拍摄</div>
        </div>
        <div class="builtin-running-note">相机正在按机内菜单设置间隔拍摄；手机断连不影响拍摄，照片保存在相机存储卡。</div>
        <div class="run-actions" style="margin-top:2px;">
          <div class="btn-danger">{ic('stop', 13)} 停止拍摄</div>
        </div>
        <div class="run-foot">保持相机连接以发送停止指令；照片保存在相机存储卡</div>
      </div>
    </div>"""


# --------------------------------------------------------------------------- #
# Screens: ND long exposure / depth of field
# --------------------------------------------------------------------------- #
def nd_screen() -> str:
    nd_cells = "".join(
        f'<div class="nd-cell{" on" if n == "ND1000" else ""}">{n}</div>'
        for n in ["ND2", "ND4", "ND8", "ND16", "ND32", "ND64", "ND128", "ND256", "ND512", "ND1000"]
    )
    return f"""
    <div class="subpage">
      <div class="topbar">
        <div class="back">{ic('chevL', 19)}</div>
        <div class="tb-text">
          <div class="crumb">实用功能&nbsp;&nbsp;/&nbsp;&nbsp;ND 长曝光</div>
          <div class="ttl">ND 长曝光</div>
        </div>
      </div>
      <div class="tool-body">
        <div class="result-card">
          <div class="res-top">
            <div class="res-label"><i></i>加镜后快门</div>
            <span class="pill-tag">可直接拨盘</span>
          </div>
          <div class="res-big">8s</div>
          <div class="formula">1/125s × ND1000（9.97 档）= 8s</div>
          <div class="res-stats">
            <div class="res-stat"><div class="l">最接近标准快门</div><div class="v amber mono">8s</div></div>
            <div class="res-stat"><div class="l">减光档数</div><div class="v">9.97 档</div></div>
          </div>
        </div>
        <div class="tool-card">
          <div class="tc-top">
            <div><div class="tc-title">原始快门</div><div class="tc-sub">未加镜时的测光快门</div></div>
            <div class="tool-val">1/125s</div>
          </div>
          <div class="slider"><i style="width:62%"></i></div>
          <div style="display:flex;justify-content:space-between;margin-top:7px;font-size:8px;color:#70747b;"><span>1/8000s</span><span>1s</span><span>30s</span></div>
        </div>
        <div class="tool-card">
          <div class="tc-top">
            <div><div class="tc-title">ND 减光镜</div><div class="tc-sub mono">减光档数 = log₂(倍率)</div></div>
            <div class="tool-val">ND1000</div>
          </div>
          <div class="nd-grid" style="margin-top:9px;">{nd_cells}</div>
          <div class="nd-custom">
            <div class="txt"><div class="t">自定义 ND 倍率</div><div class="s">输入大于 0 的倍率，自动计入计算</div></div>
            <div class="nd-input">倍率</div>
          </div>
        </div>
        <div class="start-foot" style="padding: 4px 6px 0;">新快门 = 原始快门 × ND 倍率。结果超过 30 秒时请改用 B 门并手动计时。</div>
      </div>
    </div>"""


def dof_screen() -> str:
    focal = ["16", "24", "35", "50", "85", "135", "200", "300"]
    focal_chips = "".join(f'<span class="chip{" on" if x == "50" else ""}">{x}</span>' for x in focal)
    ap = ["1.4", "2", "2.8", "4", "5.6", "8", "11", "16", "22"]
    ap_chips = "".join(f'<span class="chip{" on" if x == "8" else ""}">{x}</span>' for x in ap)
    focus = ["0.3", "0.5", "1", "2", "3", "5", "10", "30", "100"]
    focus_chips = "".join(f'<span class="chip{" on" if x == "3" else ""}">{x}m</span>' for x in focus)
    return f"""
    <div class="subpage">
      <div class="topbar">
        <div class="back">{ic('chevL', 19)}</div>
        <div class="tb-text">
          <div class="crumb">实用功能&nbsp;&nbsp;/&nbsp;&nbsp;景深计算</div>
          <div class="ttl">景深计算</div>
        </div>
      </div>
      <div class="tool-body">
        <div class="result-card">
          <div class="res-top">
            <div class="res-label"><i></i>景深范围</div>
            <span class="pill-tag">FX 全画幅 · 50mm · f/8 · 3.0m</span>
          </div>
          <div class="dof-diagram">
            <div class="track"></div>
            <div class="range"></div>
            <div class="focus"></div>
            <div class="lb" style="left:25%;color:#8a5a0a;">近界 2.34m</div>
            <div class="lb" style="left:53%;color:#8a5a0a;">远界 4.19m</div>
            <div class="lb top" style="left:50%;transform:translateX(-50%);color:#70747b;">对焦 3.0m</div>
          </div>
          <div class="dof-grid">
            <div class="res-stat"><div class="l">近界</div><div class="v">2.34 m</div></div>
            <div class="res-stat"><div class="l">远界</div><div class="v">4.19 m</div></div>
            <div class="res-stat"><div class="l">总景深</div><div class="v">1.85 m</div></div>
            <div class="res-stat"><div class="l">超焦距 H</div><div class="v amber">10.47 m</div></div>
          </div>
          <div class="hf-note">对焦在 <b>10.47 m</b> 处，约 <b>5.23 m</b> 至 ∞ 均清晰（超焦距 H = f² / (N × c) + f）。</div>
        </div>
        <div class="tool-card">
          <div style="display:flex;align-items:center;gap:8px;">
            <span style="font-size:11px;font-weight:700;color:#3b3e43;">画幅</span>
            <div class="seg" style="flex:1;padding:2px;"><span class="s on">FX 全画幅</span><span class="s">DX 半画幅 1.5×</span></div>
          </div>
          <div style="font-size:8.5px;color:#70747b;margin-top:6px;">弥散圆 c = 0.030 mm（FX）</div>
        </div>
        <div class="tool-card" style="padding-top:4px;padding-bottom:4px;">
          <div class="param-group">
            <div class="param-head"><span class="pn">焦距</span><span class="pv">50 mm</span></div>
            <div class="preset-chips" style="margin-top:6px;">{focal_chips}</div>
          </div>
          <div class="param-group">
            <div class="param-head"><span class="pn">光圈</span><span class="pv">f/8</span></div>
            <div class="preset-chips" style="margin-top:6px;">{ap_chips}</div>
          </div>
          <div class="param-group">
            <div class="param-head"><span class="pn">对焦距离</span><span class="pv">3.0 m</span></div>
            <div class="slider" style="margin-top:8px;"><i style="width:52%"></i></div>
            <div class="preset-chips" style="margin-top:8px;flex-wrap:nowrap;overflow:hidden;">{focus_chips}</div>
          </div>
        </div>
        <div class="note-card">
          <div class="nt">计算说明</div>
          <p>近界 = s(H − f) / (H + s − 2f)；远界 = s(H − f) / (H − s)。远界为 ∞ 表示景深延伸到无穷远；结果按薄透镜公式估算，未计入镜头呼吸与像差，仅供拍摄参考。</p>
        </div>
      </div>
    </div>"""


# --------------------------------------------------------------------------- #
# Screens: field of view / storage estimator
# --------------------------------------------------------------------------- #
def fov_screen() -> str:
    chips = "".join(f'<span class="chip{" on" if x == "16" else ""}">{x}mm</span>' for x in ["16", "18", "24", "35", "50", "85", "135"])
    return f"""
    <div class="subpage">
      <div class="topbar">
        <div class="back">{ic('chevL', 19)}</div>
        <div class="tb-text">
          <div class="crumb">实用功能&nbsp;&nbsp;/&nbsp;&nbsp;视角换算</div>
          <div class="ttl">等效焦距 / 视角</div>
        </div>
      </div>
      <div class="tool-body">
        <div class="result-card">
          <div class="res-top">
            <div class="res-label"><i></i>35mm 等效焦距</div>
            <span class="pill-tag hot">广角</span>
          </div>
          <div class="res-big">24mm<small>&nbsp;等效</small></div>
          <div class="fov-hint">DX 16mm ≈ FX 24mm · 视场角按几何光学计算</div>
          <div class="fov-visual">
            <div class="fov-apex"></div>
            <div class="fov-ray" style="transform: rotate(-36.3deg);"></div>
            <div class="fov-ray" style="transform: rotate(36.3deg);"></div>
            <div class="fov-arc"></div>
            <div class="fov-deg">水平视角 72.6°</div>
          </div>
          <div class="res-stats">
            <div class="res-stat"><div class="l">水平</div><div class="v">72.6°</div></div>
            <div class="res-stat"><div class="l">垂直</div><div class="v">52.3°</div></div>
            <div class="res-stat"><div class="l">对角线</div><div class="v">82.9°</div></div>
          </div>
        </div>
        <div class="tool-card">
          <div style="display:flex;align-items:center;gap:8px;">
            <span style="font-size:11px;font-weight:700;color:#3b3e43;">画幅</span>
            <div class="seg" style="flex:1;padding:2px;"><span class="s">FX 全画幅</span><span class="s on">DX 1.5×</span></div>
          </div>
        </div>
        <div class="tool-card">
          <div class="tc-top">
            <div><div class="tc-title">物理焦距</div><div class="tc-sub">滑动微调或点选常用焦段</div></div>
            <div class="tool-val">16 mm</div>
          </div>
          <div class="preset-chips">{chips}</div>
        </div>
        <div class="note-card">
          <div class="nt">换算说明</div>
          <p>等效焦距 = 物理焦距 × 裁切系数（DX 1.5×）。视场角 = 2 × atan(传感器尺寸 ÷ (2 × 焦距))；DX 画幅 23.5 × 15.7 mm，FX 画幅 36 × 24 mm。</p>
        </div>
      </div>
    </div>"""


def storage_screen() -> str:
    return f"""
    <div class="subpage">
      <div class="topbar">
        <div class="back">{ic('chevL', 19)}</div>
        <div class="tb-text">
          <div class="crumb">实用功能&nbsp;&nbsp;/&nbsp;&nbsp;存储估算</div>
          <div class="ttl">存储 / 续航估算</div>
        </div>
      </div>
      <div class="tool-body">
        <div class="conn-state">
          <div class="ico">{ic('camera', 17)}</div>
          <div><div class="t">Nikon Z50II 已连接</div><div class="s">SD 可用 21.4 GB · 电量 86%</div></div>
          <span class="src">已从相机读取</span>
        </div>
        <div class="storage-hero">
          <div class="res-label"><i></i>预计可拍张数</div>
          <div class="storage-big"><span class="n">730</span><span class="u">张</span></div>
          <div class="storage-sub">按 RAW+JPG · 30 MB/张 · 已用 21.4 GB / 可用 21.4 GB</div>
          <div class="storage-bars">
            <div class="sb"><div class="l">可拍时长（每 5 秒 1 张）</div><div class="v">1 小时 0 分</div></div>
            <div class="sb"><div class="l">续航估算 · 按当前电量粗算</div><div class="v">约 258 张 <small>估算</small></div></div>
          </div>
          <div class="storage-hint">电量估算张数少于存储可拍张数，实际可能先受电量限制（估算）。</div>
        </div>
        <div class="tool-card">
          <div class="tc-title" style="margin-bottom:7px;">图像格式</div>
          <div class="seg"><span class="s on">RAW+JPG</span><span class="s">RAW</span><span class="s">JPG</span></div>
          <div style="font-size:8.8px;color:#70747b;margin-top:6px;">该格式参考约 30 MB/张，可在下方微调</div>
        </div>
        <div class="tool-card" style="padding-top:5px;padding-bottom:5px;">
          <div class="field-line"><span class="fl">单张大小</span><span class="stepper"><span class="sbtn">−</span><span class="sv">30 MB</span><span class="sbtn">＋</span></span></div>
          <div class="field-line"><span class="fl">可用容量</span><span class="mini-input">21.4 <span>GB</span></span></div>
          <div class="param-group" style="border-top:1px solid rgba(255,255,255,.055);padding-bottom:4px;">
            <div class="param-head"><span class="pn" style="font-size:11px;">拍摄间隔</span><span class="pv" style="font-size:10px;">每 5 秒拍 1 张</span></div>
            <div class="inline-chips"><span class="chip">1 秒</span><span class="chip">2 秒</span><span class="chip on">5 秒</span><span class="chip">10 秒</span><span class="chip">30 秒</span><span class="chip">1 分</span></div>
          </div>
        </div>
        <div class="note-card">
          <div class="nt">估算说明</div>
          <p>容量按 1024 进制换算；可拍张数 = 可用容量 ÷ 单张大小（向下取整）。续航按每 1% 电量约 3 张（满电约 300 张）粗算，实际受取景、回放、Wi-Fi 传输与温度影响，仅作量级参考。</p>
        </div>
      </div>
    </div>"""


# --------------------------------------------------------------------------- #
# Screens: gallery
# --------------------------------------------------------------------------- #
GPHOTO_STYLES = [
    ("50% 42%", "saturate(1.08) contrast(1.02)"),
    ("22% 32%", "sepia(.22) saturate(1.22) brightness(1.03)"),
    ("78% 58%", "hue-rotate(-14deg) saturate(1.25) brightness(.97)"),
    ("34% 72%", "brightness(.92) saturate(1.28)"),
    ("68% 28%", "hue-rotate(16deg) saturate(1.08) brightness(1.02)"),
    ("16% 56%", "sepia(.28) contrast(1.05)"),
    ("84% 38%", "hue-rotate(28deg) saturate(1.05) brightness(.96)"),
    ("46% 80%", "saturate(1.25) contrast(1.04)"),
    ("28% 22%", "sepia(.16) saturate(1.15)"),
    ("74% 74%", "hue-rotate(-24deg) saturate(1.15) brightness(.95)"),
    ("58% 36%", "saturate(1.18) brightness(1.03)"),
    ("36% 52%", "sepia(.32) saturate(1.12)"),
    ("44% 28%", "hue-rotate(10deg) brightness(.97)"),
    ("64% 62%", "saturate(1.3) brightness(1.01)"),
    ("26% 66%", "sepia(.2) hue-rotate(-8deg)"),
    ("80% 22%", "hue-rotate(-18deg) saturate(1.1)"),
    ("54% 56%", "brightness(.93) sepia(.15)"),
    ("48% 74%", "saturate(1.15) contrast(1.03)"),
]
GPHOTO_FORMATS = ["JPG", "NEF", "JPG", "JPG", "NEF", "JPG", "NEF", "JPG", "JPG", "NEF", "JPG", "NEF", "JPG", "JPG", "NEF", "JPG", "NEF", "JPG"]


def gallery_cells(selection=None, count=18) -> str:
    """selection=None -> normal grid (no badges); selection=set() -> selection mode."""
    out = []
    for i in range(count):
        fmt = GPHOTO_FORMATS[i % len(GPHOTO_FORMATS)]
        pos, filt = GPHOTO_STYLES[i % len(GPHOTO_STYLES)]
        selected = selection is not None and i in selection
        cls = "gcell selected" if selected else "gcell"
        img = f'<img src="../assets/photo.jpg" style="object-position:{pos}; filter:{filt};" alt="">'
        fmt_html = f'<span class="fmt{" nef" if fmt == "NEF" else ""}">{fmt}</span>'
        badge = ""
        if selection is not None:
            check = ic("check", 12, 3.2) if selected else ""
            badge = f'<span class="sel-badge">{check}</span>'
        out.append(f'<div class="{cls}">{img}{fmt_html}{badge}</div>')
    return "".join(out)


def gallery_grid_screen() -> str:
    return f"""
    <div class="body">
      <div class="gal-head">
        <h2>照片</h2><span class="gal-count">共 80 张</span>
        <div class="seg"><span class="s on">ALL</span><span class="s">JPG</span><span class="s">NEF</span></div>
        <div class="icbtn">{ic('refresh', 14)}</div>
        <div class="icbtn">{ic('folder', 14)}</div>
        <div class="icbtn">{ic('selectAll', 14)}</div>
      </div>
      <div class="gal-body">
        <div class="gal-grid">{gallery_cells(None, 18)}</div>
      </div>
    </div>"""


def gallery_select_screen() -> str:
    selected = {1, 2, 4, 5, 8, 11}
    return f"""
    <div class="body">
      <div class="gal-head">
        <h2>照片</h2><span class="gal-count">共 80 张</span>
        <div class="seg"><span class="s on">ALL</span><span class="s">JPG</span><span class="s">NEF</span></div>
        <div class="icbtn">{ic('refresh', 14)}</div>
        <div class="icbtn">{ic('folder', 14)}</div>
        <div class="icbtn" style="color:#9a630b;">{ic('selectAll', 14)}</div>
      </div>
      <div class="gal-body">
        <div class="dl-banner">
          <div class="dl-top">
            <span>正在下载 3/6</span>
            <span style="display:flex;align-items:center;"><b>48%</b><span class="dl-cancel">取消</span></span>
          </div>
          <div class="dl-bar"><i></i></div>
        </div>
        <div class="gal-grid" style="margin-bottom:46px;">{gallery_cells(selected, 15)}</div>
        <div class="selbar">
          <span class="sc">已选 6 张</span>
          <span class="dlbtn"><span class="spinner"></span> 下载中…</span>
          <span class="delbtn">{ic('trash', 12)} 删除</span>
        </div>
      </div>
    </div>"""


def gallery_viewer_screen(show_info: bool = False) -> str:
    info = ""
    if show_info:
        rows = [
            ("文件名", "DSC_1284.JPG"),
            ("格式", "JPEG"),
            ("大小", "9.18 MB"),
            ("分辨率", "5568 × 3712"),
            ("ISO", "200"),
            ("快门", "1/250s"),
            ("光圈", "f/5.6"),
            ("焦距", "100mm"),
            ("镜头", "NIKKOR Z DX 50-250mm f/4.5-6.3 VR"),
            ("机型", "NIKON Z50_2"),
            ("拍摄日期", "2026-12-26 16:03:50"),
        ]
        rows_html = "".join(f'<div class="info-row"><span class="il">{l}</span><span class="iv">{v}</span></div>' for l, v in rows)
        info = f"""
        <div class="modal-scrim"></div>
        <div class="modal">
          <h3>照片信息</h3>
          {rows_html}
          <div class="modal-close">关闭</div>
        </div>"""
    return f"""
    <div class="body">
      <div class="viewer">
        <img class="vphoto" src="../assets/photo.jpg" alt="">
        <div class="viewer-top">
          <div class="vbtn">{ic('info', 16)}</div>
          <div class="vbtn">{ic('rotate', 16)}</div>
          <div class="vbtn">{ic('close', 16)}</div>
        </div>
        <div class="viewer-hint">双指缩放 · 拖动平移 · 双击复位 · 放大后按需加载全分辨率</div>
      </div>
      {info}
    </div>"""


# --------------------------------------------------------------------------- #
# Screens: watermark
# --------------------------------------------------------------------------- #
def watermark_classic_screen() -> str:
    def toggle_row(label, on=True, bt=False):
        return f'<div class="wm-row{" bt" if bt else ""}"><span>{label}</span><div class="switch sm{" on" if on else ""}"><i></i></div></div>'

    toggles = (
        toggle_row("型号") + toggle_row("镜头")
        + toggle_row("焦距", True, True) + toggle_row("光圈", True, True)
        + toggle_row("快门", True, True) + toggle_row("ISO", True, True)
        + toggle_row("时间", True, True) + '<div class="wm-row bt"></div>'
    )
    return f"""
    <div class="body">
      <div class="wm-body">
        <div class="wm-head">
          <h2>水印</h2>
          <p>为照片添加专业水印 · 经典 / 艺术两种版式</p>
        </div>
        <div class="seg"><span class="s on">经典版式</span><span class="s">艺术版式</span></div>
        <div class="wm-preview">
          <img src="../assets/photo.jpg" alt="">
          <div class="wm-classic-bar">
            <div class="wm-cb-left">
              <div class="wm-cb-title">NIKON Z50II</div>
              <div class="wm-cb-lens">NIKKOR Z DX 16-50mm f/3.5-6.3 VR</div>
            </div>
            <div class="wm-cb-mid">16mm&nbsp; f/5.6&nbsp; 1/250s&nbsp; ISO200<br>2026-12-26&nbsp; 17:42</div>
            <img src="../assets/nikon.png" style="width:29px;height:29px;object-fit:contain;flex-shrink:0;" alt="">
          </div>
        </div>
        <div class="wm-exif">
          <div class="et">照片信息</div>
          <div class="eline"><span>相机</span><b>NIKON Z50II</b></div>
          <div class="eline"><span>镜头</span><b>NIKKOR Z DX 16-50mm f/3.5-6.3 VR</b></div>
          <div class="eline"><span>参数</span><b>16mm · f/5.6 · 1/250s · ISO200</b></div>
        </div>
        <div class="wm-card" style="padding-top:1px;padding-bottom:2px;">
          <div class="wm-card-title">显示内容</div>
          <div class="wm-toggles">{toggles}</div>
        </div>
        <div class="wm-card" style="padding-top:1px;">
          <div class="wm-card-title">经典版式设置</div>
          <div class="wm-row" style="padding-top:4px;padding-bottom:5px;"><span>右侧品牌 Logo</span><div class="switch sm on"><i></i></div></div>
        </div>
        <div class="wm-btns" style="padding-bottom:0;">
          <div class="btn-primary">{ic('save', 15)} 保存图片</div>
          <div class="wm-iconbtn">{ic('addPhoto', 19)}</div>
        </div>
        <div class="wm-open">{ic('folder', 14)} 打开保存文件夹</div>
      </div>
    </div>"""


def watermark_art_screen() -> str:
    def toggle_row(label, on=True, bt=False):
        return f'<div class="wm-row{" bt" if bt else ""}"><span>{label}</span><div class="switch sm{" on" if on else ""}"><i></i></div></div>'

    toggles = (
        toggle_row("型号") + toggle_row("镜头")
        + toggle_row("焦距", True, True) + toggle_row("光圈", True, True)
        + toggle_row("快门", True, True) + toggle_row("ISO", True, True)
        + toggle_row("时间", True, True) + '<div class="wm-row bt"></div>'
    )
    return f"""
    <div class="body">
      <div class="wm-body">
        <div class="wm-head">
          <h2>水印</h2>
          <p>为照片添加专业水印 · 经典 / 艺术两种版式</p>
        </div>
        <div class="seg"><span class="s">经典版式</span><span class="s on">艺术版式</span></div>
        <div class="wm-art-preview" style="height:216px;">
          <div class="wm-art-bg"></div>
          <div class="wm-art-card" style="height:132px;"><img src="../assets/photo.jpg" alt=""></div>
          <div class="wm-art-text">
            <div class="a1">NIKON Z50II</div>
            <div class="a2">16mm&nbsp; f/5.6&nbsp; 1/250s&nbsp; ISO200&nbsp; ·&nbsp; 2026-12-26 17:42</div>
          </div>
        </div>
        <div class="wm-card" style="padding-top:1px;padding-bottom:2px;">
          <div class="wm-card-title">显示内容</div>
          <div class="wm-toggles">{toggles}</div>
        </div>
        <div class="wm-card" style="padding-top:1px;padding-bottom:4px;">
          <div class="wm-card-title">艺术版式设置</div>
          <div class="wm-slider-row">
            <div class="sl-top"><span>主图边距</span><span>12%</span></div>
            <div class="slider"><i style="width:46%"></i></div>
          </div>
          <div class="wm-slider-row">
            <div class="sl-top"><span>背景模糊</span><span>5%</span></div>
            <div class="slider"><i style="width:30%"></i></div>
          </div>
        </div>
        <div class="wm-btns" style="padding-bottom:0;">
          <div class="btn-primary">{ic('save', 15)} 保存图片</div>
          <div class="wm-iconbtn">{ic('addPhoto', 19)}</div>
        </div>
        <div class="wm-open">{ic('folder', 14)} 打开保存文件夹</div>
      </div>
    </div>"""



# --------------------------------------------------------------------------- #
# Screens: parameter settings (v2.0.0+)
# --------------------------------------------------------------------------- #
def picture_control_sheet_html() -> str:
    def slider_field(label, value, pos, auto=True):
        auto_html = '<span class="pf-auto">自动</span>' if auto else ""
        return (
            f'<div class="pcs-field"><div class="pf-top"><span class="pf-label">{label}</span>'
            f'<span class="pf-val">{value}</span>{auto_html}</div>'
            f'<div class="pcs-slider" style="--pos:{pos}%;"><i style="width:{pos}%;"></i></div></div>'
        )

    def switch_field(label, value, on=False):
        return (
            f'<div class="pcs-field sw"><div class="pf-top"><span class="pf-label">{label}</span>'
            f'<span class="pf-val">{value}</span>'
            f'<div class="switch sm{" on" if on else ""}"><i></i></div></div></div>'
        )

    styles = ["标准", "自然", "鲜艳", "单色", "人像", "风景", "平面", "自动", "梦幻"]
    chips = "".join(f'<span class="pc-chip{" on" if s == "标准" else ""}">{s}</span>' for s in styles)
    fields = (
        slider_field("效果级别", "50", 50)
        + switch_field("快速锐化", "关闭", False)
        + slider_field("快速锐化等级", "+1", 75)
        + slider_field("锐化", "+1.0", 33.3)
        + slider_field("中等范围锐化", "+0.25", 52.5)
        + slider_field("清晰度", "0.0", 50)
        + slider_field("对比度", "+0.5", 58.3)
        + slider_field("亮度", "0.0", 50)
        + slider_field("饱和度", "+0.5", 58.3)
        + slider_field("色相", "0.0", 50)
    )
    return f"""
        <div class="pc-sheet-scrim"></div>
        <div class="pc-sheet">
          <div class="grab"></div>
          <div class="pcs-head">
            <div class="pcs-head-txt">
              <div class="pcs-eyebrow">优化校准</div>
              <div class="pcs-title">标准</div>
            </div>
            <div class="pcs-reset">恢复默认</div>
            <div class="pcs-close">{ic('close', 14)}</div>
          </div>
          <div class="pcs-sec"><span class="t">风格</span><span class="retry">{ic('refresh', 11)} 重新查询</span></div>
          <div class="pcs-styles">{chips}</div>
          <div class="pcs-divider"></div>
          <div class="pcs-fields">{fields}</div>
          <div class="pcs-foot">
            <div class="pcs-hint">调整后自动写入相机 · 自动同步</div>
            <div class="pcs-done">{ic('check', 16, 2.8)} 完成</div>
          </div>
        </div>"""


def params_screen(sheet: bool = False, highlight_pc: bool = False, pc_sheet: bool = False) -> str:
    def tile(label, value, hint, locked=False, small=False, mark=True):
        cls = "ptile2 locked" if locked else "ptile2"
        right = f'<span class="lock">{ic("lock", 11)}</span>' if locked else (f'<span class="mark"><i></i></span>' if mark else "")
        val_cls = "val sm" if small else "val"
        return (
            f'<div class="{cls}"><div class="top"><span class="lbl">{label}</span>{right}</div>'
            f'<div class="{val_cls}">{value}</div><div class="hint">{hint}</div></div>'
        )

    exposure = (
        tile("光圈", "f/2.8", "点击调整")
        + tile("快门", "1/250s", "A 模式自动匹配", locked=True)
        + tile("ISO", "400", "点击调整")
        + tile("曝光补偿", "+0.0", "点击调整")
    )
    color = tile("白平衡", "日光", "点击调整") + tile("测光", "矩阵测光", "点击调整", small=True)
    focus = tile("对焦模式", "AF-S", "点击调整") + tile("对焦区域", "单点 AF", "点击调整", small=True)
    pc_cls = "pc-wide hl" if highlight_pc else "pc-wide"
    picture_control = f"""
        <div class="pgroup-head" style="margin-top:4px;"><span class="t">优化校准</span><span class="c">标准</span></div>
        <div class="{pc_cls}">
          <div class="pc-label">优化校准</div>
          <div class="pc-val">标准</div>
          <div class="pc-sub">效果级别 +1.0 · 点击调整</div>
          <span class="pc-mark"><i></i></span>
        </div>"""

    sheet_html = ""
    if sheet:
        sheet_html = f"""
        <div class="sheet-scrim"></div>
        <div class="picker-sheet">
          <div class="grab"></div>
          <div class="ps-head">
            <div class="txt">
              <div class="ps-eyebrow">调整 · 光圈</div>
              <div class="ps-value-row"><span class="ps-value">f/2.8</span><span class="ps-cur">当前值</span></div>
            </div>
            <div class="ps-close">{ic('close', 14)}</div>
          </div>
          <div class="ps-wheel">
            <div class="ps-slot"></div>
            <div class="ps-vals">
              <span>f/2.2</span><span>f/2.5</span><span class="sel">f/2.8</span><span>f/3.2</span><span>f/3.5</span>
            </div>
          </div>
          <div class="ps-hint">左右拖动或点选 · 写入后立即同步到相机</div>
          <div class="ps-done">{ic('check', 16, 2.8)} 完成</div>
        </div>"""
    if pc_sheet:
        sheet_html = picture_control_sheet_html()

    body = f"""
    <div class="subpage" style="position: relative;">
      <div class="topbar">
        <div class="back">{ic('chevL', 19)}</div>
        <div class="tb-text">
          <div class="crumb">TOOLBOX&nbsp;&nbsp;/&nbsp;&nbsp;CAMERA</div>
          <div class="ttl">参数设置</div>
        </div>
      </div>
      <div class="params-body">
        <div class="pmode-card">
          <div class="pmode-glyph">A</div>
          <div class="pmode-info">
            <div class="pmode-eyebrow">相机当前模式</div>
            <div class="pmode-title">光圈优先 A</div>
            <div class="pmode-desc">你决定光圈，相机会匹配快门</div>
          </div>
          <div class="sync-capsule"><span class="dot"></span>自动同步</div>
        </div>
        <div class="pgroup-head" style="margin-top:4px;"><span class="t">曝光</span><span class="c">3 项可调 · 1 项不可调</span></div>
        <div class="pgrid">{exposure}</div>
        <div class="pgroup-head"><span class="t">色彩与测光</span><span class="c">2 项可调</span></div>
        <div class="pgrid">{color}</div>
        {picture_control}
        <div class="pgroup-head"><span class="t">对焦</span><span class="c">2 项可调</span></div>
        <div class="pgrid">{focus}</div>
        <div class="pfoot" style="margin-top:4px;"><span class="dot" style="width:5px;height:5px;"></span>相机参数实时回传 · 置灰项为当前模式不可调</div>
      </div>
      {sheet_html}
    </div>"""
    return body


def phone_params(sheet: bool = False) -> str:
    return f"""
    <div class="phone"><div class="screen">
      {statusbar()}
      {params_screen(sheet)}
      <div class="homebar"></div>
    </div></div>"""


def _param_tile(label, value, hint, locked=False, small=False, compact=True, mark=True):
    cls = "ptile2 compact" if compact else "ptile2"
    if locked:
        cls += " locked"
    right = f'<span class="lock">{ic("lock", 11)}</span>' if locked else (f'<span class="mark"><i></i></span>' if mark else "")
    val_cls = "val sm" if small else "val"
    return (
        f'<div class="{cls}"><div class="top"><span class="lbl">{label}</span>{right}</div>'
        f'<div class="{val_cls}">{value}</div><div class="hint">{hint}</div></div>'
    )


def params_extended_screen() -> str:
    """参数设置页中部：v2.2.6 新增的曝光辅助 / 画质 / 镜头校正分组（紧凑两列）。"""
    t = lambda label, value, hint="点击调整", **kw: _param_tile(label, value, hint, **kw)
    exposure_aid = (
        t("曝光步长", "1/3 档")
        + t("ISO 步长", "1/3 档")
        + t("曝光延迟", "关闭")
        + t("闪烁减少", "开启")
        + t("闪烁频率", "自动")
    )
    quality = (
        t("图像尺寸", "大")
        + t("图像品质", "RAW+JPEG 精细", small=True)
        + t("RAW 压缩", "无损压缩")
        + t("长曝光降噪", "开启")
        + t("高 ISO 降噪", "标准")
    )
    lens = (
        t("暗角控制", "标准")
        + t("自动失真控制", "开启")
        + t("衍射补偿", "开启")
        + t("减震", "标准")
    )
    return f"""
    <div class="subpage" style="position: relative;">
      <div class="topbar">
        <div class="back">{ic('chevL', 19)}</div>
        <div class="tb-text">
          <div class="crumb">TOOLBOX&nbsp;&nbsp;/&nbsp;&nbsp;CAMERA</div>
          <div class="ttl">参数设置</div>
        </div>
      </div>
      <div class="params-body adv-groups">
        <div class="pmode-card">
          <div class="pmode-glyph">A</div>
          <div class="pmode-info">
            <div class="pmode-eyebrow">相机当前模式</div>
            <div class="pmode-title">光圈优先 A</div>
            <div class="pmode-desc">你决定光圈，相机会匹配快门</div>
          </div>
          <div class="sync-capsule"><span class="dot"></span>自动同步</div>
        </div>
        <div class="pgroup-head compact"><span class="t">曝光辅助</span><span class="c">5 项可调</span></div>
        <div class="pgrid compact">{exposure_aid}</div>
        <div class="pgroup-head compact"><span class="t">画质</span><span class="c">5 项可调</span></div>
        <div class="pgrid compact">{quality}</div>
        <div class="pgroup-head compact"><span class="t">镜头校正</span><span class="c">4 项可调</span></div>
        <div class="pgrid compact">{lens}</div>
      </div>
      <div class="fade-bottom"></div>
    </div>"""


def params_bottom_screen() -> str:
    """参数设置页底部：对焦 / 闪光灯分组末尾 + 拍摄选项（持久电子快门开关）。"""
    t = lambda label, value, hint="点击调整", **kw: _param_tile(label, value, hint, **kw)
    focus = (
        t("对焦模式", "AF-S")
        + t("对焦区域", "单点 AF", small=True)
        + t("对象侦测", "人物")
        + t("AF-C 优先级", "释放")
        + t("AF-S 优先级", "对焦")
        + t("对焦锁定", "标准")
        + t("宽区域 AF C1", "3 × 3", small=True)
        + t("宽区域 AF C2", "3 × 3", small=True)
    )
    flash = (
        t("内置闪光模式", "TTL 闪光", small=True)
        + t("闪光补偿", "0.0 EV", "相机只读", locked=True)
        + t("闪光同步速度", "1/200s")
        + t("慢速闪光下限", "1/60s")
    )
    return f"""
    <div class="subpage" style="position: relative;">
      <div class="topbar">
        <div class="back">{ic('chevL', 19)}</div>
        <div class="tb-text">
          <div class="crumb">TOOLBOX&nbsp;&nbsp;/&nbsp;&nbsp;CAMERA</div>
          <div class="ttl">参数设置</div>
        </div>
      </div>
      <div class="params-body bottom-view">
        <div class="pmode-card">
          <div class="pmode-glyph">A</div>
          <div class="pmode-info">
            <div class="pmode-eyebrow">相机当前模式</div>
            <div class="pmode-title">光圈优先 A</div>
            <div class="pmode-desc">你决定光圈，相机会匹配快门</div>
          </div>
          <div class="sync-capsule"><span class="dot"></span>自动同步</div>
        </div>
        <div class="pgroup-head compact"><span class="t">对焦</span><span class="c">8 项可调</span></div>
        <div class="pgrid compact">{focus}</div>
        <div class="pgroup-head compact"><span class="t">闪光灯</span><span class="c">3 项可调 · 1 项不可调</span></div>
        <div class="pgrid compact">{flash}</div>
        <div class="pgroup-head compact"><span class="t">拍摄选项</span></div>
        <div class="popt-card">
          <div class="txt">
            <div class="ot">使用电子快门</div>
            <div class="os">当前：机械快门</div>
          </div>
          <div class="switch"><i></i></div>
        </div>
        <div class="pfoot" style="margin-top: auto;"><span class="dot" style="width:5px;height:5px;"></span>相机参数实时回传 · 置灰项为当前模式不可调</div>
      </div>
    </div>"""


# --------------------------------------------------------------------------- #
# Screens: auto bracketing (v2.0.0+)
# --------------------------------------------------------------------------- #
def bracket_setup_screen() -> str:
    return f"""
    <div class="subpage">
      <div class="topbar">
        <div class="back">{ic('chevL', 19)}</div>
        <div class="tb-text">
          <div class="crumb">实用功能&nbsp;&nbsp;/&nbsp;&nbsp;自动包围</div>
          <div class="ttl">自动包围</div>
        </div>
        <span class="pill-good"><span class="dot" style="width:5px;height:5px;"></span>Z50II 已连接</span>
      </div>
      <div class="b-body">
        <div class="b-mode-card">
          <div class="b-mode-top">
            <div class="b-glyph">A</div>
            <div class="b-mode-info">
              <div class="pmode-eyebrow">相机当前模式</div>
              <div class="pmode-title" style="font-size:16px;">光圈优先 A</div>
              <div class="pmode-desc">你决定光圈，相机匹配快门</div>
            </div>
            <div class="b-sync"><div class="l1"><span class="dot" style="width:5px;height:5px;"></span>自动同步</div></div>
          </div>
          <div class="b-meta-row">
            <div class="meta-chip"><div class="k">原包围</div><div class="v">OFF</div></div>
            <div class="meta-chip"><div class="k">HDR</div><div class="v">OFF</div></div>
            <div class="meta-chip"><div class="k">曝光步长</div><div class="v">1/3 档</div></div>
          </div>
        </div>
        <div class="bsection-head"><span class="t">包围类型</span><span class="r">相机原生 · AE ONLY</span></div>
        <div class="type-seg"><span class="s on">曝光</span><span class="s">白平衡</span><span class="s">动态 D-Lighting</span></div>
        <div class="b-preview">
          <div class="b-preview-head"><span class="t">曝光序列</span><span class="s">5 张 · 步长 ±1.0 EV</span></div>
          <div class="b-frames">
            <div class="bframe"><i style="filter:brightness(.34) saturate(.8);"></i><span>-2.0</span></div>
            <div class="bframe"><i style="filter:brightness(.62);"></i><span>-1.0</span></div>
            <div class="bframe base"><i></i><span>0.0</span></div>
            <div class="bframe"><i style="filter:brightness(1.28) saturate(1.05);"></i><span>+1.0</span></div>
            <div class="bframe"><i style="filter:brightness(1.6) saturate(1.12);"></i><span>+2.0</span></div>
          </div>
          <div class="b-preview-foot"><span>欠曝 ←</span><span class="mid">基准 0.0 EV · 顺序 0 → - → +</span><span>→ 过曝</span></div>
        </div>
        <div class="b-params">
          <div class="b-params-head"><span class="t">包围参数</span><span class="r">3 项可调 · 1 项不可调</span></div>
          <div class="b-param-grid">
            <div class="bptile"><div class="l">张数</div><div class="v">5 张</div><div class="h">点击调整</div></div>
            <div class="bptile"><div class="l">步长</div><div class="v">±1.0 EV</div><div class="h">点击调整</div></div>
            <div class="bptile"><div class="l">拍摄顺序</div><div class="v" style="font-size:13px;">0 → - → +</div><div class="h">点击调整</div></div>
            <div class="bptile locked"><div class="l">M 模式变化量</div><div class="v">--</div><div class="h">仅 M 档生效</div></div>
          </div>
        </div>
        <div class="shotopt-card">
          <div class="so-title">拍摄选项</div>
          <div class="so-row">
            <div class="txt">
              <div class="ot">使用电子快门</div>
              <div class="os">开始前开启相机静音模式（电子快门），结束后恢复原设置</div>
            </div>
            <div class="switch sm"><i></i></div>
          </div>
        </div>
        <div class="b-foot">使用相机原生包围 · 结束或取消后恢复原设置</div>
        <div class="btn-primary sm">{ic('play', 15)} 开始包围拍摄</div>
        <div class="b-cta-meta">共 5 张 · 约 5 秒</div>
      </div>
    </div>"""


def bracket_running_screen() -> str:
    seq = [
        ("0.0", "done", "filter:brightness(.56);"),
        ("-1.0", "done", "filter:brightness(.72);"),
        ("+1.0", "active", "filter:brightness(1.26) saturate(1.06);"),
        ("-2.0", "pending", "filter:brightness(.36) saturate(.85);"),
        ("+2.0", "pending", "filter:brightness(1.55) saturate(1.12);"),
    ]
    film = "".join(
        f'<div class="bfilm {cls}"><i style="{filt}"></i><span>{label}</span></div>'
        for label, cls, filt in seq
    )
    return f"""
    <div class="subpage">
      <div class="brun-scroll">
        <div class="brun-hero">
          <div class="brun-top">
            <div class="brun-back">{ic('chevL', 18)}</div>
            <div class="brun-pill"><span class="dot"></span>包围拍摄中</div>
          </div>
          <div>
            <div class="brun-title">包围拍摄中</div>
            <div class="brun-sub">NIKON Z50II · AE ONLY · 5 张 · 步长 ±1.0 EV</div>
          </div>
        </div>
        <div class="brun-body">
          <div class="brun-progress">
            <div class="brun-ring"><div class="ri"><div class="rn">3/5</div><div class="rl">已拍摄</div></div></div>
            <div class="brun-pmain">
              <div class="brun-ptitle">第 3 张 / 共 5 张</div>
              <div class="brun-psub">正在拍摄 +1.0 EV</div>
              <div class="brun-pbar"><i></i></div>
              <div class="brun-times"><span>17:42:10 开始</span><span>预计结束 17:42:20</span></div>
              <div class="brun-metrics">
                <div class="brun-metric"><div class="l">已用时间</div><div class="v">00:06</div></div>
                <div class="brun-metric"><div class="l">预计剩余</div><div class="v">00:04</div></div>
                <div class="brun-metric"><div class="l">已拍摄</div><div class="v amber">3/5</div></div>
              </div>
            </div>
          </div>
          <div class="brun-seq">
            <div class="brun-seq-head"><span class="t">曝光序列</span><span class="s">顺序 0 → - → +</span></div>
            <div class="brun-film">{film}</div>
            <div class="brun-seq-hint">下一张 -2.0 EV · 相机就绪后自动继续</div>
          </div>
          <div class="brun-restore">
            <div class="ico">{ic('refresh', 15)}</div>
            <div class="txt"><div class="t">结束后自动恢复相机原设置</div><div class="s">原包围 OFF · HDR OFF · 曝光步长 1/3 档</div></div>
            <span class="pill">已快照</span>
          </div>
          <div class="brun-foot" style="margin-top:6px;">相机原生包围 · 请保持 App 在前台与相机连接</div>
          <div class="brun-actions"><div class="btn-danger">{ic('stop', 13)} 停止拍摄</div></div>
        </div>
      </div>
    </div>"""


# --------------------------------------------------------------------------- #
# Screens: bulb timer & camera level (v1.1.1+)
# --------------------------------------------------------------------------- #
def bulb_screen() -> str:
    return f"""
    <div class="subpage">
      <div class="topbar">
        <div class="back">{ic('chevL', 19)}</div>
        <div class="tb-text">
          <div class="crumb">实用功能&nbsp;&nbsp;/&nbsp;&nbsp;B 门 · 长曝光</div>
          <div class="ttl">长曝光计时</div>
        </div>
        <span class="pill-good"><span class="dot" style="width:5px;height:5px;"></span>已连接</span>
      </div>
      <div class="bulb-body">
        <div class="bcard">
          <div class="bcard-head"><span class="bnum">01</span><span class="bt">相机状态</span><span class="bs">当前曝光参数</span><span class="br">同步相机</span></div>
          <div class="cam-tiles">
            <div class="cam-tile"><div class="l">拍摄模式</div><div class="v">手动 M</div></div>
            <div class="cam-tile"><div class="l">快门速度</div><div class="v">Bulb</div></div>
          </div>
          <div class="cam-remain">相机曝光中 · 剩余 18 s</div>
        </div>
        <div class="timer-card">
          <div class="tring"><div class="ti"><div class="tn">00:12</div><div class="tl">已曝光 · 目标 30 秒</div></div></div>
          <div class="timer-sub">B 门曝光中 · 计时结束后自动松开快门</div>
          <div class="timer-btns">
            <div class="tbtn danger">{ic('stop', 12)} 停止</div>
            <div class="tbtn" style="opacity:.55;">{ic('refresh', 12)} 重置</div>
          </div>
        </div>
        <div class="bcard">
          <div class="bcard-head"><span class="bnum">02</span><span class="bt">时长设置</span><span class="bs">倒计时或 B 门曝光时长</span></div>
          <div class="preset-row">
            <span class="chip">5s</span><span class="chip">10s</span><span class="chip">15s</span><span class="chip on">30s</span><span class="chip">60s</span><span class="chip">120s</span><span class="chip">300s</span>
          </div>
          <div class="stepper-row">
            <span class="stepbtn">-5s</span><span class="stepbtn">-1s</span><span class="target-val">30 s</span><span class="stepbtn">+1s</span><span class="stepbtn">+5s</span>
          </div>
        </div>
        <div class="bcard">
          <div class="bcard-head"><span class="bnum">03</span><span class="bt">由相机 B 门控制</span><span class="bs">自动按下与松开快门</span><span style="margin-left:auto;"><span class="switch sm on"><i></i></span></span></div>
          <div class="remote-row">
            <div class="txt">正在曝光 · 计时结束后自动松开快门；结束后自动恢复原拍摄模式与快门设置。</div>
          </div>
        </div>
        <div class="bcard">
          <div class="bcard-head"><span class="bnum">04</span><span class="bt">曝光记录</span><span class="bs">最近 30 条保存在本机</span><span class="br" style="background:#eae8e2;color:#5b6068;">清空</span></div>
          <div class="rec-list">
            <div class="rec-row"><b>17:41</b><span>30.0 s · M · Bulb</span><span class="rec-badge remote" style="margin-left:auto;">远程 B 门</span></div>
            <div class="rec-row"><b>17:36</b><span>15.0 s · M · Bulb</span><span class="rec-badge local" style="margin-left:auto;">本地计时</span></div>
          </div>
        </div>
      </div>
    </div>"""


def level_screen() -> str:
    def tilt_ticks():
        return "".join('<i class="mid"></i>' if i == 6 else "<i></i>" for i in range(13))

    return f"""
    <div class="subpage">
      <div class="topbar">
        <div class="back">{ic('chevL', 19)}</div>
        <div class="tb-text">
          <div class="crumb">实用功能&nbsp;&nbsp;/&nbsp;&nbsp;水平仪</div>
          <div class="ttl">水平仪</div>
        </div>
        <span class="pill-good"><span class="dot" style="width:5px;height:5px;"></span>相机已连接</span>
      </div>
      <div class="level-body">
        <div class="lvcard">
          <div class="lvcard-head">
            <div><div class="t">横滚 Roll</div><div class="s">相机绕镜头轴倾斜</div></div>
            <span class="lv-status">水平</span>
          </div>
          <div class="roll-wrap">
            <div class="roll-gauge">
              <span class="tick top"></span><span class="tick bottom"></span><span class="tick left"></span><span class="tick right"></span>
              <span class="horizon"></span><span class="sub-line"></span><span class="center-ring"></span>
            </div>
            <div class="roll-read">0.0°</div>
            <div class="roll-hint">0° 水平 · 90° 竖拍</div>
          </div>
        </div>
        <div class="lvcard">
          <div class="lvcard-head">
            <div><div class="t">俯仰 Pitch</div><div class="s">上仰 / 下俯角度</div></div>
            <span class="lv-status">水平</span>
          </div>
          <div class="tilt-track">
            <div class="line"></div><div class="ticks">{tilt_ticks()}</div><div class="dot"></div>
          </div>
          <div class="tilt-labels"><span>下俯</span><span>0°</span><span>上仰</span></div>
        </div>
        <div class="lvcard">
          <div class="lvcard-head">
            <div><div class="t">竖拍 Yaw</div><div class="s">竖拍握持侧朝上或朝下时的水平参考</div></div>
            <span class="lv-status">水平</span>
          </div>
          <div class="tilt-track">
            <div class="line"></div><div class="ticks">{tilt_ticks()}</div><div class="dot"></div>
          </div>
          <div class="tilt-labels"><span>-30°</span><span>0°</span><span>+30°</span></div>
        </div>
        <div class="lvcard">
          <div class="lvcard-head"><div><div class="t">传感器读数</div><div class="s">来自相机水平传感器</div></div></div>
          <div style="margin-top:3px;">
            <div class="lv-sum-line"><span class="k">横滚 Roll</span><span class="v">0.0°</span><span class="st">水平</span></div>
            <div class="lv-sum-line"><span class="k">俯仰 Pitch</span><span class="v">0.0°</span><span class="st">水平</span></div>
            <div class="lv-sum-line"><span class="k">竖拍 Yaw</span><span class="v">0.0°</span><span class="st">水平</span></div>
          </div>
        </div>
        <div class="lv-foot">数据来自相机水平传感器实时轮询（不会主动推送）</div>
      </div>
    </div>"""


# --------------------------------------------------------------------------- #
# Board builders
# --------------------------------------------------------------------------- #
def board_html(width: int, height: int, title_html: str, sub: str, stage_html: str,
               fig_label: str, foot: str = "", stage_top: int = 182) -> str:
    foot_html = f'<div class="fn">{foot}</div>' if foot else ""
    sub_html = f'<div class="bsub">{sub}</div>' if sub else ""
    return f"""<!doctype html><html lang="zh-CN"><head><meta charset="utf-8"><style>
html, body {{ width: {width}px; height: {height}px; overflow: hidden; }}
{CSS}
.board {{ width: {width}px; height: {height}px; }}
.stage {{ top: {stage_top}px; }}
</style></head><body>
<div class="board">
  <div class="bhead">
    <div>
      <div class="brandline"><img src="../assets/icon.png" alt=""><b>Ni</b>Conn&nbsp;&nbsp;·&nbsp;&nbsp;用户手册 &nbsp;·&nbsp; 模拟界面图</div>
      <h1>{title_html}</h1>
      {sub_html}
    </div>
    <div class="fig-chip">{fig_label}</div>
  </div>
  <div class="stage">{stage_html}</div>
  {foot_html}
</div>
</body></html>"""


# --------------------------------------------------------------------------- #
# Figure 00: manual cover
# --------------------------------------------------------------------------- #
def fig_00_cover() -> str:
    cover_phones = f"""
      <div class="cover-phones">
        <div class="p1">{phone(params_screen(False), tab=None)}</div>
        <div class="p2">{phone(tools_home_body(), tab=2)}</div>
        <div class="p3">{phone(liveview_screen(wheel=True), tab=1)}</div>
      </div>"""
    return f"""<!doctype html><html lang="zh-CN"><head><meta charset="utf-8"><style>
html, body {{ width: 1800px; height: 820px; overflow: hidden; }}
{CSS}
.board {{ width: 1800px; height: 820px; }}
</style></head><body>
<div class="board">
  <div class="cover-glow"></div>
  <div class="cover-wrap">
    <div class="cover-left">
      <div class="brandline"><img src="../assets/icon.png" alt=""><b>Ni</b>Conn&nbsp;&nbsp;·&nbsp;&nbsp;用户使用手册&nbsp;&nbsp;·&nbsp;&nbsp;USER MANUAL</div>
      <h1>NiConn<br><span class="hl">使用手册</span></h1>
      <div class="csub">尼康 Z50II 无线控制 · 连接 / 取景 / 工具 / 相册 / 水印<br>41 项参数设置、优化校准、自动包围、间隔拍摄、相册与水印的完整指南。</div>
      <div class="cover-pills">
        <span class="cp hot">v2.2.6</span>
        <span class="cp">Android 8.0+</span>
        <span class="cp">浅色模拟界面</span>
        <span class="cp">17 张流程插图</span>
      </div>
      <div class="cover-meta">
        <span>VERSION 2.2.6</span><span>2027-01-03</span><span>适用：Nikon Z50II（实测）</span>
      </div>
    </div>
    {cover_phones}
  </div>
</div>
</body></html>"""


# --------------------------------------------------------------------------- #
# Figure definitions
# --------------------------------------------------------------------------- #
def fig_01_connect() -> str:
    stage = f"""
    <div class="parrow">
      {pcol(phone(connect_idle_body(), tab=0), "1", "待机页", "开始发现")}
      {pcol(phone(pairing_body(), tab=0), "2", "配对成功", "输入验证码后重新连接")}
      {pcol(phone(connected_body(), tab=0), "3", "已连接", "相机信息自动读取")}
    </div>"""
    return board_html(
        1780, 1160,
        '从手机热点到<span class="hl">相机信息</span>，三步连上',
        "手机开热点 → 相机加入热点并停留在配对界面 → App 内发现、配对、重连。连接完成后自动读取型号、固件、快门次数、电量、SD 卡与镜头信息。",
        stage,
        "FIG. 01 / 连接流程",
        foot="<span><b>模拟示意图</b>：界面与数值为演示数据，请以真机实际显示为准。</span><span>对应章节：<b>4 连接相机</b></span>",
    )


def fig_02_settings() -> str:
    side_items = [
        ("01", "主题与语言", "跟随系统 / 浅色 / 深色即时切换；语言支持跟随系统、中文、English，无需重启手机。"),
        ("02", "实时取景", "帧率分档：<strong>省电约 5fps · 均衡约 12fps · 流畅最高约 60fps</strong>（受相机与无线链路限制）；另有默认横屏、屏幕常亮。"),
        ("03", "连接（后台保活）", "默认开启。连接相机期间以前台服务 + 常驻通知 + 唤醒锁 / Wi‑Fi 锁与 PTP/IP 心跳保持会话；关闭后不启动保活服务。"),
        ("04", "相册", "缩略图列数 3 / 4 / 5 列，长图或小屏可自由调整网格密度。"),
        ("05", "诊断", "导出日志（系统分享面板）或清空日志，遇到协议、连接问题时可随反馈一并提供。"),
        ("06", "关于与更新", "查看版本 2.0.1、检查更新、打开 GitHub 仓库；更新检查基于 Releases 网页端点，不消耗 GitHub API 配额。"),
    ]
    items_html = "".join(
        f'<div class="side-item"><div class="bar" style="height:{78 if i in (0, 1, 3, 5) else 68}px;"></div><div><h3>{t} <em>{n}</em></h3><p>{d}</p></div></div>'
        for i, (n, t, d) in enumerate(side_items)
    )
    stage = f"""
    <div style="display:flex; gap:64px; align-items:flex-start; padding: 0 76px; width: 100%;">
      {phone(settings_screen(), tab=None)}
      <div class="side" style="padding-top: 6px; max-width: 760px; gap:18px;">{items_html}</div>
    </div>"""
    return board_html(
        1500, 1150,
        '设置抽屉：<span class="hl">外观、连接与诊断</span>都在这里',
        "在「连接」页点击左上角 NiConn 标题或右上角齿轮，设置抽屉从左侧滑出；点击遮罩或关闭按钮收起。",
        stage,
        "FIG. 02 / 设置",
        foot="<span><b>提示</b>：设置项即时生效并持久保存；切换语言后界面立即刷新。</span><span>对应章节：<b>5 设置与更新</b></span>",
        stage_top=180,
    )


def fig_03_liveview() -> str:
    stage = f"""
    <div class="parrow tight">
      {pcol(phone(liveview_screen(wheel=False, eshutter_on=True, focus="AF-S"), tab=1), "1", "取景与对焦", "对焦 AF-S 胶囊 · 电子快门 · 点按对焦")}
      {pcol(phone(liveview_screen(wheel=True, eshutter_on=False, focus="AF-C"), tab=1), "2", "参数滚轮", "点击参数块，在上方内联展开")}
    </div>"""
    return board_html(
        1480, 1160,
        '实时取景：<span class="hl">对焦模式胶囊</span>、滚轮调参、按快门',
        "快门左侧为「对焦」模式胶囊（点击循环切换 AF-S / AF-C / AF-A / MF），右侧为「使用电子快门」胶囊；五枚参数块点击后在上方内联展开横向吸附滚轮，不遮挡取景画面。",
        stage,
        "FIG. 03 / 实时取景",
        foot="<span><b>对焦模式</b>：读取并写入 StillFocusMode 0xD061，随 0.8 秒属性轮询与相机同步；未合焦、未连接等短暂提示约 3 秒后自动消失。</span>",
    )


def fig_04_landscape() -> str:
    notes = [
        ("01", "控件原地旋转", "横屏时控件仍停留在原区域、仅自身旋转 90°；对焦与电子快门胶囊随控件旋转并自动撑开行高，不会越界。"),
        ("02", "滚轮同样可用", "参数滚轮展开在控件区内部，不遮挡取景画面；横屏拍摄时同样可以调 ISO、快门等参数。"),
        ("03", "网格线贴合画面", "三分构图网格按实际显示画面计算并裁剪到可见图片区域，改为白色半透明分割线，竖屏 Fit 与横屏 Crop 下都准确。"),
    ]
    notes_html = "".join(f'<div class="note-card-b"><div class="n">{n}</div><h4>{t}</h4><p>{d}</p></div>' for n, t, d in notes)
    stage = f"""
    <div style="display:flex; flex-direction:column; align-items:center; gap: 30px; width: 100%; padding: 0 64px;">
      {liveview_landscape()}
      <div class="note-row" style="width: 100%;">{notes_html}</div>
    </div>"""
    return board_html(
        1440, 920,
        '横屏取景：<span class="hl">画面更大，控件原位旋转</span>',
        "点击取景页右上角的旋转按钮，或在设置中开启「默认横屏」；横屏时底部 Tab 栏自动收起，把完整的屏幕空间留给取景与操控。",
        stage,
        "FIG. 04 / 横屏取景",
        stage_top=180,
    )


def fig_05_tools_home() -> str:
    side_items = [
        ("01", "三张实时摘要卡", "<b>参数设置</b>（当前模式 + 8 项读数）、<b>间隔拍摄</b>（v2.0.1 浅色主视觉卡片）、<b>自动包围</b>（当前模式 / 原包围 / HDR / 曝光步长）统一设计语言与高度。"),
        ("02", "计算与参考", "ND 长曝光、景深 / 超焦距、等效焦距 / 视角、存储 / 续航估算，四个工具均可离线使用。"),
        ("03", "拍摄辅助", "B 门 / 长曝光计时与水平仪均已上线：读取相机当前快门与水平传感器，不再是「规划中」占位卡。"),
    ]
    items_html = "".join(
        f'<div class="side-item"><div class="bar" style="height:88px;"></div><div><h3>{t} <em>{n}</em></h3><p>{d}</p></div></div>'
        for n, t, d in side_items
    )
    stage = f"""
    <div style="display:flex; gap:74px; align-items:flex-start; padding: 0 90px; width: 100%;">
      {phone(tools_home_body(), tab=2)}
      <div class="side" style="padding-top: 8px; max-width: 700px; gap:20px;">{items_html}
        <div class="note-card-b" style="margin-top:2px;">
          <div class="n">相机状态</div>
          <h4>连接状态一眼可见</h4>
          <p>页面右上角显示相机连接状态胶囊，未连接时点击可跳转到「连接」页。参数设置、间隔拍摄与自动包围需要先连接相机；计算工具与拍摄辅助中的本地功能可离线使用。</p>
        </div>
      </div>
    </div>"""
    return board_html(
        1480, 1150,
        '工具页：<span class="hl">三张实时摘要卡</span>与六个可用工具',
        "v2.0.1 起工具页顶部依次为参数设置、间隔拍摄、自动包围三张摘要卡（浅色模式下间隔拍摄卡片使用暖白主视觉），下方为「计算与参考」与「拍摄辅助」两组工具。",
        stage,
        "FIG. 05 / 工具页",
        foot="<span>对应章节：<b>7 工具</b></span>",
        stage_top=176,
    )


def fig_06_interval_app() -> str:
    stage = f"""
    <div class="parrow tight">
      {pcol(phone(interval_app_setup_screen(), tab=None), "1", "App 控制 · 拍摄策划", "间隔 / 张数 / 时长联动 / fps / 选项")}
      {pcol(phone(interval_app_running_screen(), tab=None), "2", "App 控制 · 运行中", "倒计时圆环、暂停、结束二次确认")}
    </div>"""
    return board_html(
        1480, 1160,
        '间隔拍摄（App 控制）：<span class="hl">在 App 里策划，逐张触发</span>',
        "选择间隔（1 秒 ~ 10 分钟）与拍摄张数 / 时长，成片时长与 fps 实时预估；开拍前可设置首张自动对焦、熄屏守护、提示音与电子快门。",
        stage,
        "FIG. 06 / 间隔拍摄 · App 控制",
        foot="<span><b>注意</b>：成片时长与 fps 仅作成片预估，App 只逐张触发拍照，不在手机端合成视频，也不会自动下载照片。</span>",
        stage_top=180,
    )


def fig_07_interval_builtin() -> str:
    stage = f"""
    <div class="parrow tight">
      {pcol(phone(interval_builtin_setup_screen(), tab=None), "1", "相机内置 · 配置页", "先读取相机菜单中的间隔拍摄设置")}
      {pcol(phone(interval_builtin_running_screen(), tab=None), "2", "相机内置 · 拍摄中", "实时进度、已拍 / 总张数与剩余时间")}
    </div>"""
    return board_html(
        1480, 1160,
        '间隔拍摄（相机内置）：<span class="hl">读取配置，一键启停</span>',
        "先在相机菜单设置好间隔拍摄，再由 App 调用相机的内置间隔拍摄；App 只负责读取当前配置、启动 / 停止与查看进度，不能修改菜单参数。",
        stage,
        "FIG. 07 / 间隔拍摄 · 相机内置",
        foot="<span><b>断连保护</b>：相机独立拍摄，手机断连不影响拍摄；App 会提示「相机可能仍在间隔拍摄」，不会误报已停止。</span>",
        stage_top=180,
    )


def fig_08_params() -> str:
    stage = f"""
    <div class="parrow tight">
      {pcol(phone(params_screen(False), tab=None), "1", "参数设置 · 完整参数面板", "当前模式只读 · 四组参数含优化校准 · 自动同步")}
      {pcol(phone(params_screen(True), tab=None), "2", "参数设置 · 底部选择面板", "左右滑动 / 点选，松手或点选后提交")}
    </div>"""
    return board_html(
        1480, 1160,
        '参数设置：<span class="hl">当前模式只读，参数与优化校准集中调整</span>',
        "工具页顶部摘要卡与参数设置页实时显示相机当前模式与拍摄参数；曝光、色彩与测光之后为优化校准整宽卡片，点击可调参数块弹出底部选择面板，置灰项保留实时读数并说明不可调原因。",
        stage,
        "FIG. 08 / 参数设置",
        foot="<span><b>提示</b>：拍摄模式为只读展示（U1–U3 按 UserMode 解析实际模式），需在相机端切换；写入失败会提示并回读相机真实值。</span><span>共 <b>8 个分组 / 41 项参数</b>，扩展分组与拍摄选项见 <b>图 17</b></span>",
        stage_top=180,
    )


def fig_09_bracket() -> str:
    stage = f"""
    <div class="parrow tight">
      {pcol(phone(bracket_setup_screen(), tab=None), "1", "自动包围 · 包围设置", "曝光 / 白平衡 / 动态 D-Lighting")}
      {pcol(phone(bracket_running_screen(), tab=None), "2", "自动包围 · 运行中", "进度环、序列胶片条、原设置恢复")}
    </div>"""
    return board_html(
        1480, 1160,
        '自动包围：<span class="hl">相机原生曝光 / 白平衡 / ADL 包围</span>',
        "支持 U1 / U2 / U3 用户模式解析；设置张数、步长、拍摄顺序等参数后一键逐张拍摄，完成、停止或异常后恢复相机原包围设置。",
        stage,
        "FIG. 09 / 自动包围",
        foot="<span><b>限制</b>：白平衡包围需非 RAW 格式；动态 D-Lighting 包围需 SDR 色调；原生包围属性按 Z50II 规范接入，仍建议在真机确认读写与恢复行为。</span>",
        stage_top=180,
    )


def fig_10_bulb_level() -> str:
    stage = f"""
    <div class="parrow tight">
      {pcol(phone(bulb_screen(), tab=None), "1", "B 门 / 长曝光计时", "相机快门读取、预设时长、远程 B 门与曝光记录")}
      {pcol(phone(level_screen(), tab=None), "2", "水平仪", "相机横滚 / 俯仰 / 竖拍角度实时显示")}
    </div>"""
    return board_html(
        1480, 1160,
        '拍摄辅助：<span class="hl">B 门 / 长曝光计时</span>与<span class="hl">相机水平仪</span>',
        "B 门计时既可离线当纯倒计时使用，也可开启「由相机 B 门控制」自动按下与松开快门并恢复设置；水平仪直接读取相机角度属性，约 60Hz 刷新。",
        stage,
        "FIG. 10 / 拍摄辅助 · B 门与水平仪",
        foot="<span><b>注意</b>：远程 B 门会短暂把相机切到 M 档 + Bulb，请保持连接并按需在结束后确认设置恢复；水平仪读数来自相机，不是手机传感器。</span>",
        stage_top=180,
    )


def fig_11_nd_dof() -> str:
    stage = f"""
    <div class="parrow tight">
      {pcol(phone(nd_screen(), tab=None), "1", "ND 长曝光", "ND1000 + 1/125s → 8s")}
      {pcol(phone(dof_screen(), tab=None), "2", "景深 / 超焦距", "FX 50mm f/8 对焦 3m")}
    </div>"""
    return board_html(
        1480, 1160,
        '计算工具：<span class="hl">ND 长曝光</span>与<span class="hl">景深 / 超焦距</span>',
        "「计算与参考」下的四个工具均可离线使用；输入参数后结果实时更新，右侧为按 Z50II / 全画幅常用参数生成的示例。",
        stage,
        "FIG. 11 / 实用工具 · ND 与景深",
        foot="<span><b>结果仅供参考</b>：ND 结果超过 30 秒会提示改用 B 门；景深按薄透镜公式估算，未计入镜头呼吸与像差。</span>",
        stage_top=180,
    )


def fig_12_fov_storage() -> str:
    stage = f"""
    <div class="parrow tight">
      {pcol(phone(fov_screen(), tab=None), "1", "等效焦距 / 视角", "DX 16mm ≈ FX 24mm")}
      {pcol(phone(storage_screen(), tab=None), "2", "存储 / 续航估算", "连接后自动填入 SD 可用容量与电量")}
    </div>"""
    return board_html(
        1480, 1160,
        '计算工具：<span class="hl">等效焦距 / 视角</span>与<span class="hl">存储 / 续航估算</span>',
        "视角工具支持 DX / FX 画幅与水平 / 垂直 / 对角线视场角；存储工具在连接相机后自动读取 SD 可用容量与电量，未连接时也可手动输入估算。",
        stage,
        "FIG. 12 / 实用工具 · 视角与存储",
        foot="<span>四个计算工具均为离线估算，结果仅供拍摄前参考，不代表相机的精确剩余张数或电量。</span>",
        stage_top=180,
    )


def fig_13_gallery() -> str:
    stage = f"""
    <div class="parrow tight">
      {pcol(phone(gallery_grid_screen(), tab=3), "1", "照片网格", "3 列缩略图 · ALL / JPG / NEF 筛选")}
      {pcol(phone(gallery_select_screen(), tab=3), "2", "多选与下载", "长按进入选择，底部悬浮操作条")}
    </div>"""
    return board_html(
        1480, 1160,
        '相册：<span class="hl">JPG / NEF 角标</span>、筛选、多选与批量下载',
        "进入相册只拉取对象句柄列表，网格立即出现，缩略图按需加载；顶部提供格式筛选、刷新、打开下载位置与全选；下载时显示文件数、百分比与当前文件进度，可随时取消。",
        stage,
        "FIG. 13 / 相册 · 网格与多选",
        foot="<span><b>手势</b>：长按照片进入选择模式；选择模式下单指滑动批量刷选 / 擦除，<b>双指滑动</b>照常滚动，拖到上下边缘自动滚动。</span>",
        stage_top=180,
    )


def fig_14_viewer() -> str:
    stage = f"""
    <div class="parrow tight">
      {pcol(phone(gallery_viewer_screen(False), tab=3), "1", "大图查看", "快速预览 1080p，放大后按需加载预览")}
      {pcol(phone(gallery_viewer_screen(True), tab=3), "2", "照片信息", "文件名 / 格式 / 大小 / 分辨率 / EXIF")}
    </div>"""
    return board_html(
        1480, 1160,
        '相册：<span class="hl">大图查看</span>与照片信息',
        "点开照片先显示缩略图 / 缓存与 GetFhdPicture 1080p 快速预览；自动按 EXIF 旋转，双指围绕手指中心缩放、边界内拖动、双击复位；放大到 1.5 倍以上按需读取全分辨率预览。",
        stage,
        "FIG. 14 / 相册 · 大图与信息",
        foot="<span>右上角依次为 <b>照片信息</b>（i）、<b>旋转</b>（90°）、<b>关闭</b>；照片信息弹窗可滚动，关闭后回到大图。NEF 详情从文件头部读取 EXIF，无需下载整张 RAW。</span>",
        stage_top=180,
    )


def fig_15_watermark() -> str:
    stage = f"""
    <div class="parrow tight">
      {pcol(phone(watermark_classic_screen(), tab=4), "1", "经典版式", "底部水印条四角排版 + 品牌 Logo")}
      {pcol(phone(watermark_art_screen(), tab=4), "2", "艺术版式", "模糊背景 + 圆角主图 + 参数文字")}
    </div>"""
    return board_html(
        1480, 1160,
        '照片水印：<span class="hl">经典版式</span>与<span class="hl">艺术版式</span>',
        "点击「从相册选择照片」通过系统文件选择器打开 JPG / NEF 原文件（保留完整 EXIF）；选图后立即渲染预览，显示项逐项开关，艺术版式可调主图边距与背景模糊。",
        stage,
        "FIG. 15 / 照片水印",
        foot="<span><b>保存位置</b>：应用专属目录 <span class='mono'>Android/data/com.niconn.app/files/Watermark</span>；页内可一键打开保存文件夹。</span>",
        stage_top=180,
    )


def fig_16_picture_control() -> str:
    stage = f"""
    <div class="parrow tight">
      {pcol(phone(params_screen(False, highlight_pc=True), tab=None), "1", "参数设置 · 优化校准分组", "整宽卡片显示当前风格与效果级别")}
      {pcol(phone(params_screen(False, pc_sheet=True), tab=None), "2", "优化校准 · 底部面板", "风格切换 + 字段微调 + 恢复默认")}
    </div>"""
    return board_html(
        1480, 1160,
        '优化校准：<span class="hl">内置 / 创意 / 自定义风格与完整微调</span>',
        "打开面板即向相机实时查询可用风格，拖动滑块或点选后写入相机，失败回读；支持效果级别、快速锐化及锐度 / 清晰度 / 对比度 / 亮度 / 饱和度 / 色相微调，可一键恢复默认。",
        stage,
        "FIG. 16 / 参数设置 · 优化校准",
        foot="<span><b>提示</b>：灵活颜色 / 云创创建的风格不可在 App 内微调；Z50II 固件不返回云优化校准槽位，可在相机「管理优化校准」保存为自定义优化校准（C4–C9）后重新查询。</span><span>对应章节：<b>7.5 参数设置</b></span>",
        stage_top=180,
    )


def fig_17_params_advanced() -> str:
    stage = f"""
    <div class="parrow tight">
      {pcol(phone(params_extended_screen(), tab=None), "1", "参数设置 · 扩展参数分组", "曝光辅助 / 画质 / 镜头校正等 33 项新参数")}
      {pcol(phone(params_bottom_screen(), tab=None), "2", "参数设置 · 拍摄选项", "使用电子快门（持久开关）+ 当前快门状态")}
    </div>"""
    return board_html(
        1480, 1160,
        '参数设置：<span class="hl">33 项新增参数与拍摄选项</span>',
        "参数扩展至 8 个分组 41 项（曝光 / 曝光辅助 / 色彩与测光 / 画质 / 镜头校正 / HDR / 对焦 / 闪光灯）；选项由相机实时返回，置灰项说明原因。底部<span style=\"white-space:nowrap;\">「拍摄选项 → 使用电子快门」</span>为持久开关，直接切换相机静音模式并显示当前快门状态。",
        stage,
        "FIG. 17 / 参数设置 · 扩展参数与拍摄选项",
        foot="<span><b>提示</b>：置灰项会说明原因（模式 / 静音模式 / HDR / RAW / 相机只读等）；「使用电子快门」为持久开关，离开页面后保持开启，连接异常中断时请在相机端确认静音模式。</span><span>对应章节：<b>7.5 参数设置</b></span>",
        stage_top=180,
    )


FIGURES = {
    "fig-00-cover": fig_00_cover,
    "fig-01-connect": fig_01_connect,
    "fig-02-settings": fig_02_settings,
    "fig-03-liveview": fig_03_liveview,
    "fig-04-landscape": fig_04_landscape,
    "fig-05-tools-home": fig_05_tools_home,
    "fig-06-interval-app": fig_06_interval_app,
    "fig-07-interval-builtin": fig_07_interval_builtin,
    "fig-08-params": fig_08_params,
    "fig-09-bracket": fig_09_bracket,
    "fig-10-bulb-level": fig_10_bulb_level,
    "fig-11-nd-dof": fig_11_nd_dof,
    "fig-12-fov-storage": fig_12_fov_storage,
    "fig-13-gallery": fig_13_gallery,
    "fig-14-viewer": fig_14_viewer,
    "fig-15-watermark": fig_15_watermark,
    "fig-16-picture-control": fig_16_picture_control,
    "fig-17-params-advanced": fig_17_params_advanced,
}


def render(name: str, html: str):
    HTML_DIR.mkdir(parents=True, exist_ok=True)
    FIG_DIR.mkdir(parents=True, exist_ok=True)
    hp = HTML_DIR / f"{name}.html"
    hp.write_text(html, encoding="utf-8")
    out = FIG_DIR / f"{name}.png"
    # determine dimensions from board html
    import re
    m = re.search(r"html, body \{ width: (\d+)px; height: (\d+)px;", html)
    w, h = int(m.group(1)), int(m.group(2))
    cmd = [
        CHROME, "--headless=new", "--disable-gpu", "--hide-scrollbars", "--allow-file-access-from-files",
        f"--force-device-scale-factor={SCALE}", f"--window-size={w},{h}",
        f"--screenshot={out}", hp.as_uri(),
    ]
    subprocess.run(cmd, check=True, stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    print("rendered", out.name, f"{w}x{h} @{SCALE}x")


def main():
    import sys
    names = sys.argv[1:] or list(FIGURES)
    for name in names:
        render(name, FIGURES[name]())


if __name__ == "__main__":
    main()
