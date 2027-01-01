#!/usr/bin/env python3
"""원본(design/art/source-1.0, 마젠타 배경)에서 앱과 웹의 그림을 만듭니다. 홈 장면 조각은 design/scene/bake.py.

    python design/make_art.py          # 전부
    python design/make_art.py icon     # 런처 아이콘만

- 카테고리·자산 그림 32종: 4x4 시트 두 장을 칸마다 잘라 192px WebP(앱 drawable-nodpi, 웹 public/art)
- 빈 화면·알림·가족 그림: 720px WebP
- 런처 아이콘: 적응형 아이콘의 뒤(밤하늘과 달)와 앞(둥지 안의 금빛 알), 웹·소개 페이지용 전체 아이콘
원본 출처와 프롬프트는 design/art/SOURCES.md.
"""
import io, sys
from pathlib import Path
import numpy as np
from PIL import Image, ImageDraw, ImageFilter
ROOT = Path(__file__).resolve().parent.parent
sys.path.insert(0, str(ROOT / "design/scene"))
from key import key      # noqa: E402
from bake import resize  # noqa: E402
SRC = ROOT / "design/art/source-1.0"
RES = ROOT / "android/app/src/main/res"
DOCS = ROOT / "docs/assets"
WEB = ROOT / "web/public"
SHEET_A = ["food", "cafe", "drinks", "household", "shopping", "beauty", "transit", "car",
           "housing", "telecom", "medical", "education", "childcare", "pets", "leisure", "travel"]
SHEET_B = ["gift", "insurance", "tax", "subscription", "allowance", "etc", "salary", "side",
           "interest", "income_etc", "transfer", "savings", "cash", "bank", "card", "invest"]
ILL = {"ill-family": "art_family", "ill-empty": "art_empty", "ill-capture": "art_capture"}


def trim(img):
    box = img.getchannel("A").point(lambda a: 255 if a > 12 else 0).getbbox()
    return img.crop(box) if box else img


def fit(img, size, fraction):
    m = trim(img); k = size * fraction / max(m.size)
    m = resize(m, (max(1, round(m.width * k)), max(1, round(m.height * k))))
    c = Image.new("RGBA", (size, size)); c.alpha_composite(m, ((size - m.width) // 2, (size - m.height) // 2)); return c


def webp(img, path, q):
    b = io.BytesIO()
    try: img.save(b, "WEBP", quality=q, method=6, alpha_quality=92)
    except (OSError, ValueError) as e:
        # 'encoding error 1'은 libwebp의 메모리 부족이에요(#29). 아직 아무 파일도 바꾸지 않았습니다.
        raise SystemExit(f"WebP 인코딩 실패({path.name}): {e}")
    return path, b.getvalue()


def build_art():
    """전부 인코딩한 뒤에 한꺼번에 씁니다(#29)."""
    out = []
    for sheet, names in (("categories-a", SHEET_A), ("categories-b", SHEET_B)):
        im = key(SRC / f"{sheet}.webp"); w, h = im.size
        for i, n in enumerate(names):
            r, c = divmod(i, 4)
            cell = fit(im.crop((round(c * w / 4), round(r * h / 4), round((c + 1) * w / 4), round((r + 1) * h / 4))), 192, 0.97)
            for d in (RES / "drawable-nodpi", WEB / "art"): out.append(webp(cell, d / f"art_cat_{n}.webp", 86))
            if n in ("card", "savings", "bank"): out.append(webp(resize(cell, (128, 128)), DOCS / "art" / f"cat-{n}.webp", 86))
    for s, n in ILL.items():
        im = trim(key(SRC / f"{s}.webp", warm=(s == "ill-empty"), tips=0 if s == "ill-empty" else 18)); k = 720 / max(im.size)
        im = resize(im, (round(im.width * k), round(im.height * k)))
        for p in (RES / "drawable-nodpi" / f"{n}.webp", DOCS / "art" / f"{n.removeprefix('art_')}.webp"): out.append(webp(im, p, 84))
        if n != "art_capture": out.append(webp(im, WEB / "art" / f"{n}.webp", 84))
    for p, b in out: p.parent.mkdir(parents=True, exist_ok=True); p.write_bytes(b)
    print("그림", len(out), "개", sum(len(b) for _, b in out) // 1024, "KB")


def sky(n, moon_at, moon_r):
    """밤하늘과 그 가운데 뜬 달. 좌표는 0~1."""
    y, x = np.mgrid[0:n, 0:n] / (n - 1)
    t = y[..., None]; top, low = np.array([6, 44, 50.]), np.array([20, 98, 98.])
    a = top * (1 - t) + low * t
    d = np.hypot(x - moon_at[0], y - moon_at[1])[..., None]
    g = np.clip(1 - (d - moon_r) / (moon_r * 1.1), 0, 1) ** 2.4
    a = a + (np.array([255, 226, 160.]) - a) * g * 0.5
    im = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)).convert("RGBA")
    m = resize(Image.open(RES / "drawable-nodpi/scene_moon.webp").convert("RGBA"), (round(moon_r * 2 * n),) * 2)
    im.alpha_composite(m, (round((moon_at[0] - moon_r) * n), round((moon_at[1] - moon_r) * n))); return im


def build_icon():
    nest = trim(key(SRC / "icon-nest.webp", warm=True))
    S = 432; at, r = (0.5, 0.44), 0.268        # 108dp 안에서 보이는 72dp 에 달이 거의 가득 찬다
    def front(n, h=0.475, bottom=0.765):
        k = n * h / nest.height; m = resize(nest, (round(nest.width * k), round(nest.height * k)))
        c = Image.new("RGBA", (n, n)); pos = ((n - m.width) // 2, round(n * bottom) - m.height)
        sh = Image.new("RGBA", (n, n)); q = Image.new("RGBA", m.size, (4, 30, 32, 0)); q.putalpha(m.getchannel("A").point(lambda a: a * 120 // 255))
        sh.alpha_composite(q, (pos[0], pos[1] + n // 90)); c.alpha_composite(sh.filter(ImageFilter.GaussianBlur(n / 60))); c.alpha_composite(m, pos); return c
    bg = sky(S, at, r); bg.convert("RGB").save(RES / "drawable-nodpi/ic_launcher_sky.webp", quality=90, method=6)
    front(S).save(RES / "drawable-nodpi/ic_launcher_nest.webp", quality=92, method=6)
    # 전체 아이콘: 보이는 72dp 만 잘라 1024 로
    big = sky(1536, at, r); big.alpha_composite(front(1536)); full = big.crop((256, 256, 1280, 1280)); full.save(ROOT / "design/art/icon-full.png", optimize=True)
    for p, n in ((DOCS / "icon-192.png", 192), (DOCS / "icon-512.png", 512), (WEB / "icon-192.png", 192), (ROOT / "design/play/icon-512.png", 512)):
        full.convert("RGB").resize((n, n), Image.LANCZOS).save(p, optimize=True)
    # 가운데 + 단추로 쓰는 둥지
    b = fit(nest, 264, 0.98); b.save(RES / "drawable-nodpi/art_nest.webp", quality=90, method=6)
    print("아이콘")


if __name__ == "__main__":
    what = sys.argv[1] if len(sys.argv) > 1 else "all"
    if what in ("all", "art"): build_art()
    if what in ("all", "icon"): build_icon()
