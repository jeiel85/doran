"""Google Play 스토어 등록 그림과 소개 페이지의 링크 미리보기를 만듭니다.

    python design/make_play.py

재료는 design/play/source/: 예시 장부(scripts/fake-peer.mjs demo)를 넣은 1080x2400 화면(탭 화면은 실제 화면 코드를 Robolectric으로 그림)과, 실제 장면 코드로 그린 투명 장면(scene-light·scene-dark).
- icon-512.png: 앱 아이콘 512x512
- feature-1024x500.png: 그래픽 이미지(투명 없음)
- github-social-1280x640.png, docs/assets/og.jpg: 링크 미리보기(GitHub Settings에는 손으로 올림)
- screenshots/0N-*.png: 휴대전화 스크린샷 1080x1920(9:16). Play는 긴 변이 짧은 변의 2배 이하여야 해서 화면을 글과 함께 담습니다.
"""
from pathlib import Path

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "design/play"
SRC = OUT / "source"
FONT = str(ROOT / "android/app/src/main/res/font/pretendard.ttf")
LIGHT = dict(sky=[(0, "8fc6c4"), (.38, "bcdcd3"), (.8, "fbdcc2"), (1, "f6dfc9")], ink="0d3033", soft="1d4a4d")
DARK = dict(sky=[(0, "021519"), (.38, "06292d"), (.8, "0e4446"), (1, "0e4446")], ink="eaf4ef", soft="b4cfca")


def rgb(h: str):
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def font(size: int, weight: int) -> ImageFont.FreeTypeFont:
    f = ImageFont.truetype(FONT, size)
    f.set_variation_by_axes([weight])
    return f


def sky(w: int, h: int, theme: dict) -> Image.Image:
    at = np.linspace(0, 1, h)
    stops = theme["sky"]
    cols = [np.interp(at, [p for p, _ in stops], [rgb(c)[i] for _, c in stops]) for i in range(3)]
    # 8비트 띠가 보이지 않게 아주 옅은 잡음을 섞습니다.
    noise = np.random.default_rng(7).uniform(-.5, .5, (h, w, 1))
    return Image.fromarray(np.clip(np.stack(cols, 1)[:, None, :] + noise + .5, 0, 255).astype("uint8"), "RGB").convert("RGBA")


def leaf(img: Image.Image, r: int, other: float = .34) -> Image.Image:
    """잎 모양 모서리: 왼쪽 위·오른쪽 아래는 둥글고 나머지는 뾰족하게([other]배)."""
    k = 3
    w, h = img.width * k, img.height * k
    mask = Image.new("L", (w, h), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, w - 1, h - 1), round(r * other) * k, fill=255)
    cut = Image.new("L", (w, h), 0)
    ImageDraw.Draw(cut).rounded_rectangle((0, 0, w - 1, h - 1), r * k, fill=255, corners=(True, False, True, False))
    out = img.convert("RGBA")
    out.putalpha(ImageChops.darker(mask, cut).resize(img.size, Image.LANCZOS))
    return out


def lay(img: Image.Image, top: Image.Image, x: int, y: int, shade: int = 70, blur: int = 30, drop: int = 18) -> None:
    """부드러운 그림자와 함께 얹습니다. 화면 밖으로 나가는 부분은 잘립니다."""
    layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    solid = Image.new("RGBA", top.size, (2, 21, 25, 0))
    solid.putalpha(top.getchannel("A").point(lambda a: a * shade // 255))
    layer.paste(solid, (x, y + drop), solid)
    img.alpha_composite(layer.filter(ImageFilter.GaussianBlur(blur)))
    layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    layer.paste(top, (x, y), top)
    img.alpha_composite(layer)


def screenshot(name: str, title: str, sub: str, src: str, theme: dict = LIGHT, note: bool = False) -> None:
    w, h = 1080, 1920
    img = sky(w, h, theme)
    d = ImageDraw.Draw(img)
    f = font(92, 800)
    y = 84
    for line in title.split("\n"):
        d.text((72, y), line, font=f, fill=rgb(theme["ink"]))
        y += 108
    d.text((74, y + 18), sub, font=font(38, 600), fill=rgb(theme["soft"]))
    top = y + 112
    shot = Image.open(SRC / f"{src}.webp").convert("RGB")
    pw = 900
    shot = leaf(shot.resize((pw, round(shot.height * pw / shot.width)), Image.LANCZOS), 84)
    lay(img, shot, (w - pw) // 2, top)
    if note:
        card = leaf(Image.open(SRC / "notify.webp").convert("RGB"), 84, 1)
        lay(img, card, (w - card.width) // 2, top + 250, shade=150, blur=34, drop=22)
    (OUT / "screenshots").mkdir(parents=True, exist_ok=True)
    img.convert("RGB").save(OUT / "screenshots" / f"{name}.png", optimize=True)


def banner(w: int, h: int, scale: float) -> Image.Image:
    """왼쪽에 이름과 한 줄, 오른쪽에 장면. 굵은 가지가 오른쪽 끝에 닿습니다."""
    img = sky(w, h, DARK)
    scene = Image.open(SRC / "scene-dark.webp").convert("RGBA")
    sh = round(h * 1.03)
    scene = scene.resize((round(scene.width * sh / scene.height), sh), Image.LANCZOS)
    img.alpha_composite(scene, (w - scene.width, h - round(sh * .985)) if h >= round(sh * .985) else (w - scene.width, 0),
                        (0, 0) if h >= round(sh * .985) else (0, round(sh * .985) - h))
    d = ImageDraw.Draw(img)
    s = lambda v: round(v * scale)
    d.text((s(56), h // 2 - s(150)), "둥지", font=font(s(118), 800), fill=rgb(DARK["ink"]))
    d.text((s(62), h // 2 + s(14)), "카드 알림이 오면\n바로 장부에, 가족 폰에", font=font(s(40), 700), fill=rgb("ffd885"), spacing=s(14))
    return img.convert("RGB")


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    Image.open(ROOT / "docs/assets/icon-512.png").convert("RGBA").resize((512, 512), Image.LANCZOS).save(OUT / "icon-512.png", optimize=True)
    banner(1024, 500, 1).save(OUT / "feature-1024x500.png", optimize=True)
    social = banner(1280, 640, 1.27)
    social.save(OUT / "github-social-1280x640.png", optimize=True)
    social.save(ROOT / "docs/assets/og.jpg", quality=88)
    screenshot("01-home", "이번 달이\n그림 한 장으로", "꽃은 쓴 돈, 달은 남은 예산입니다", "home")
    screenshot("02-notify", "카드를 쓰면\n가족 폰에 바로", "누가 어느 카드로 얼마를 썼는지 문장으로 알립니다", "home-dark", DARK, note=True)
    screenshot("03-calendar", "달력에서\n날짜마다 얼마", "많이 쓴 날일수록 꽃이 큽니다", "calendar")
    screenshot("04-stats", "어디에 썼는지\n나이테로", "카테고리, 6개월 흐름, 많이 쓴 곳", "stats")
    screenshot("05-assets", "통장과 카드를\n한자리에", "순자산, 계좌 잔액, 갚을 카드값", "assets")
    screenshot("06-invite", "QR 한 번으로\n가족 연결", "부모님 카드 알림도 사람별로 받아 더합니다", "invite")
    screenshot("07-entry", "금액부터 넣는\n빠른 입력", "그림 카테고리와 금액 자판", "entry")
    print("ok:", sorted(p.name for p in (OUT / "screenshots").iterdir()))


if __name__ == "__main__":
    main()
