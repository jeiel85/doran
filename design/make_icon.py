#!/usr/bin/env python3
"""앱 아이콘 '지갑에서 내다보는 동전'(DECISIONS.md D-50)을 SVG 원본에서 앱·웹·스토어 그림으로 옮깁니다.

    python design/make_icon.py

원본: design/art/icon/donerdi.svg(초록 바탕까지), donerdi-fg.svg(앞 그림만). 432 = 108dp x 4, 가운데 지름 264가 안전 원입니다.
- res/drawable/ic_launcher_foreground.xml: 런처 앞 그림(벡터)
- res/drawable/art_coin.xml: 앱 안에서 쓰는 같은 캐릭터(여백 없이)
- icon-full.png, 웹·소개 페이지·Play 아이콘: 크롬으로 SVG를 그려 보이는 72dp만 잘라 냅니다
손으로 그린 것: 단색 테마 아이콘(ic_launcher_monochrome.xml), 상태 표시줄 아이콘(ic_stat_doran.xml), 바탕(ic_launcher_bg.xml).
"""
import os
import re
import subprocess
import tempfile
import xml.etree.ElementTree as ET
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
SRC = ROOT / "design/art/icon"
RES = ROOT / "android/app/src/main/res/drawable"
CHROME = os.environ.get("CHROME", r"C:\Program Files\Google\Chrome\Application\chrome.exe")
NS = "{http://www.w3.org/2000/svg}"


def num(v: float) -> str:
    return f"{v:.2f}".rstrip("0").rstrip(".")


def color(c: str) -> str:
    c = c.lstrip("#").upper()
    return "#FF" + (c if len(c) == 6 else "".join(x * 2 for x in c))


def shape(e: ET.Element) -> tuple[str, tuple[float, float, float, float]]:
    """도형을 (경로, 경계 상자)로. 그라데이션은 경계 상자 기준이라 함께 돌려줍니다."""
    g = lambda k, d=0.0: float(e.get(k, d))
    if e.tag == NS + "circle":
        x, y, r = g("cx"), g("cy"), g("r")
        return f"M{num(x - r)},{num(y)}a{num(r)},{num(r)} 0 1,1 {num(2 * r)},0a{num(r)},{num(r)} 0 1,1 {num(-2 * r)},0z", (x - r, y - r, x + r, y + r)
    if e.tag == NS + "rect":
        x, y, w, h, r = g("x"), g("y"), g("width"), g("height"), g("rx")
        a = f"a{num(r)},{num(r)} 0 0,1"
        return (f"M{num(x + r)},{num(y)}h{num(w - 2 * r)}{a} {num(r)},{num(r)}v{num(h - 2 * r)}{a} {num(-r)},{num(r)}"
                f"h{num(2 * r - w)}{a} {num(-r)},{num(-r)}v{num(2 * r - h)}{a} {num(r)},{num(-r)}z"), (x, y, x + w, y + h)
    # 지갑 몸통의 경계 상자(그라데이션용). 다른 경로에는 그라데이션이 없습니다.
    return e.get("d"), (98, 262, 334, 354)


def vector(out: Path, note: str, size: tuple[str, str], view: tuple[float, float], start: str) -> None:
    root = ET.parse(SRC / "donerdi-fg.svg").getroot()
    grads = {}
    for g in root.iter(NS + "linearGradient"):
        grads[g.get("id")] = [float(g.get(k)) for k in ("x1", "y1", "x2", "y2")], [(s.get("offset"), color(s.get("stop-color"))) for s in g.iter(NS + "stop")]
    body: list[str] = []

    def walk(e: ET.Element, pad: str, inherit: dict) -> None:
        for c in e:
            if c.tag == NS + "defs":
                continue
            look = {**inherit, **{k: v for k, v in c.attrib.items() if k in ("fill", "stroke", "stroke-width", "stroke-linecap")}}
            if c.tag == NS + "g":
                attrs = ""
                rot = re.search(r"rotate\((\S+) (\S+) (\S+)\)", c.get("transform", ""))
                if rot:
                    attrs = f' android:rotation="{rot[1]}" android:pivotX="{rot[2]}" android:pivotY="{rot[3]}"'
                body.append(f"{pad}<group{attrs}>")
                walk(c, pad + "    ", look)
                body.append(f"{pad}</group>")
                continue
            d, (x0, y0, x1, y1) = shape(c)
            at = f'android:pathData="{d}"'
            if look.get("stroke"):
                cap = f' android:strokeLineCap="{look["stroke-linecap"]}"' if "stroke-linecap" in look else ""
                body.append(f'{pad}<path {at} android:strokeColor="{color(look["stroke"])}" android:strokeWidth="{look["stroke-width"]}"{cap} />')
            elif look["fill"].startswith("url"):
                (ax, ay, bx, by), stops = grads[look["fill"][5:-1]]
                w, h = x1 - x0, y1 - y0
                # 경계 상자 좌표의 그라데이션 축을 실제 좌표의 축(등색선과 직각)으로 옮깁니다.
                nx, ny = (bx - ax) / w, (by - ay) / h
                k = ((bx - ax) ** 2 + (by - ay) ** 2) / (nx * nx + ny * ny)
                sx, sy = x0 + ax * w, y0 + ay * h
                body.append(f'{pad}<path {at}>\n{pad}    <aapt:attr name="android:fillColor">\n{pad}        <gradient android:type="linear" android:startX="{num(sx)}" '
                            f'android:startY="{num(sy)}" android:endX="{num(sx + nx * k)}" android:endY="{num(sy + ny * k)}">')
                body.extend(f'{pad}            <item android:offset="{o}" android:color="{c_}" />' for o, c_ in stops)
                body.append(f"{pad}        </gradient>\n{pad}    </aapt:attr>\n{pad}</path>")
            else:
                body.append(f'{pad}<path {at} android:fillColor="{color(look["fill"])}" />')

    walk(root.find(NS + "g"), "        ", {})
    out.write_text(
        f'<?xml version="1.0" encoding="utf-8"?>\n<!-- {note} design/make_icon.py가 만듭니다 -->\n'
        '<vector xmlns:android="http://schemas.android.com/apk/res/android"\n    xmlns:aapt="http://schemas.android.com/aapt"\n'
        f'    android:width="{size[0]}"\n    android:height="{size[1]}"\n    android:viewportWidth="{num(view[0])}"\n    android:viewportHeight="{num(view[1])}">\n'
        f"    <group {start}>\n" + "\n".join(body) + "\n    </group>\n</vector>\n", encoding="utf-8", newline="\n")


def raster(svg: Path, px: int) -> Image.Image:
    """SVG를 [px] 정사각형으로 그립니다(바탕 투명)."""
    with tempfile.TemporaryDirectory() as t:
        html, png = Path(t) / "i.html", Path(t) / "i.png"
        html.write_text(f"<style>body{{margin:0}}svg{{display:block;width:{px}px;height:{px}px}}</style>" + svg.read_text(encoding="utf-8"), encoding="utf-8")
        subprocess.run([CHROME, "--headless=new", "--disable-gpu", "--hide-scrollbars", "--default-background-color=00000000", f"--user-data-dir={t}/p",
                        f"--window-size={px},{px}", f"--screenshot={png}", html.as_uri()], check=True, capture_output=True)
        return Image.open(png).convert("RGBA").copy()


def main() -> None:
    # 원본의 translate(216 216) scale(.9) translate(-216 -224)와 같은 자리입니다.
    vector(RES / "ic_launcher_foreground.xml", "런처 앞 그림: 지갑에서 내다보는 동전.", ("108dp", "108dp"), (432, 432),
           'android:scaleX="0.9" android:scaleY="0.9" android:translateX="21.6" android:translateY="14.4"')
    vector(RES / "art_coin.xml", "앱 안의 동전 캐릭터: 런처 그림과 같고 여백만 없습니다.", ("120dp", "124dp"), (240, 248),
           'android:translateX="-96" android:translateY="-107"')
    big = raster(SRC / "donerdi.svg", 1536).crop((256, 256, 1280, 1280)).convert("RGB")
    big.save(ROOT / "design/art/icon-full.png", optimize=True)
    for path, px in (("docs/assets/icon-192.png", 192), ("docs/assets/icon-512.png", 512), ("web/public/icon-192.png", 192), ("design/play/icon-512.png", 512)):
        big.resize((px, px), Image.LANCZOS).save(ROOT / path, optimize=True)
    coin = raster(SRC / "donerdi-fg.svg", 1728)
    coin = coin.crop(coin.getchannel("A").getbbox())
    coin.thumbnail((720, 720), Image.LANCZOS)
    for path in ("docs/assets/art/coin.webp", "web/public/art/art_coin.webp"):
        coin.save(ROOT / path, quality=90, method=6)
    print("ok")


if __name__ == "__main__":
    main()
