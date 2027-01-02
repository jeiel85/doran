"""Google Play 스토어 등록 그림(아이콘은 make_icon.py)과 소개 페이지의 링크 미리보기를 만듭니다.

    python design/make_play.py

재료는 design/play/source/: 예시 장부(scripts/fake-peer.mjs demo)를 넣고 에뮬레이터에서 찍은 1080x2400 화면과 알림 한 장. 이름과 숫자는 모두 지어낸 것입니다.
- feature-1024x500.png: 그래픽 이미지(투명 없음)
- github-social-1280x640.png, docs/assets/og.jpg: 링크 미리보기(GitHub Settings에는 손으로 올림)
- screenshots/0N-*.png: 휴대전화 스크린샷 1080x1920(9:16). Play는 긴 변이 짧은 변의 2배 이하여야 해서 화면을 글과 함께 담습니다.
"""
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageFont

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "design/play"
SRC = OUT / "source"
FONT = str(ROOT / "android/app/src/main/res/font/pretendard.ttf")
CREAM = dict(bg="f6f2ea", ink="1e1c27", soft="645f6e")
GREEN = dict(bg="2f7d64", to="1c5545", ink="ffffff", soft="dcebe4")  # 홈의 초록 판과 같은 색


def rgb(h: str):
    return tuple(int(h[i:i + 2], 16) for i in (0, 2, 4))


def font(size: int, weight: int) -> ImageFont.FreeTypeFont:
    f = ImageFont.truetype(FONT, size)
    f.set_variation_by_axes([weight])
    return f


def ground(w: int, h: int, theme: dict) -> Image.Image:
    img = Image.new("RGB", (w, h), rgb(theme["bg"]))
    if "to" in theme:  # 왼쪽 위에서 오른쪽 아래로 짙어지는 초록
        ramp = Image.linear_gradient("L").rotate(45, expand=True, resample=Image.BICUBIC)
        side = ramp.width // 2
        ramp = ramp.crop((side // 2, side // 2, side // 2 + side, side // 2 + side)).resize((w, h), Image.BICUBIC)
        img.paste(Image.new("RGB", (w, h), rgb(theme["to"])), (0, 0), ramp)
    return img.convert("RGBA")


def rounded(img: Image.Image, r: int) -> Image.Image:
    k = 3
    mask = Image.new("L", (img.width * k, img.height * k), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, mask.width - 1, mask.height - 1), r * k, fill=255)
    out = img.convert("RGBA")
    out.putalpha(mask.resize(img.size, Image.LANCZOS))
    return out


def lay(img: Image.Image, top: Image.Image, x: int, y: int, shade: int = 70, blur: int = 30, drop: int = 18) -> None:
    """부드러운 그림자와 함께 얹습니다. 화면 밖으로 나가는 부분은 잘립니다."""
    layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    solid = Image.new("RGBA", top.size, (40, 26, 10, 0))
    solid.putalpha(top.getchannel("A").point(lambda a: a * shade // 255))
    layer.paste(solid, (x, y + drop), solid)
    img.alpha_composite(layer.filter(ImageFilter.GaussianBlur(blur)))
    layer = Image.new("RGBA", img.size, (0, 0, 0, 0))
    layer.paste(top, (x, y), top)
    img.alpha_composite(layer)


def screenshot(name: str, title: str, sub: str, src: str, theme: dict = CREAM, note: bool = False) -> None:
    w, h = 1080, 1920
    img = ground(w, h, theme)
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
    shot = rounded(shot.resize((pw, round(shot.height * pw / shot.width)), Image.LANCZOS), 84)
    lay(img, shot, (w - pw) // 2, top)
    if note:
        card = rounded(Image.open(SRC / "notify.webp").convert("RGB"), 84)
        lay(img, card, (w - card.width) // 2, top + 250, shade=150, blur=34, drop=22)
    (OUT / "screenshots").mkdir(parents=True, exist_ok=True)
    img.convert("RGB").save(OUT / "screenshots" / f"{name}.png", optimize=True)


def banner(w: int, h: int, scale: float) -> Image.Image:
    """왼쪽에 이름과 한 줄, 오른쪽에 지갑에서 내다보는 동전."""
    img = ground(w, h, GREEN)
    coin = Image.open(ROOT / "docs/assets/art/coin.webp").convert("RGBA")
    side = round(h * .78)
    lay(img, coin.resize((side, round(coin.height * side / coin.width)), Image.LANCZOS), w - side - round(70 * scale), (h - side) // 2, shade=60, blur=26, drop=16)
    d = ImageDraw.Draw(img)
    s = lambda v: round(v * scale)
    d.text((s(64), h // 2 - s(158)), "도너디", font=font(s(118), 800), fill=rgb(GREEN["ink"]))
    d.text((s(70), h // 2 + s(10)), "카드 알림이 오면\n바로 장부에, 가족 폰에", font=font(s(40), 700), fill=rgb("ffd36b"), spacing=s(14))
    return img.convert("RGB")


def main() -> None:
    OUT.mkdir(parents=True, exist_ok=True)
    banner(1024, 500, 1).save(OUT / "feature-1024x500.png", optimize=True)
    social = banner(1280, 640, 1.27)
    social.save(OUT / "github-social-1280x640.png", optimize=True)
    social.save(ROOT / "docs/assets/og.jpg", quality=88)
    screenshot("01-home", "이번 달\n더 쓸 수 있는 돈", "쓴 돈, 남은 예산, 하루에 쓸 수 있는 돈이 맨 위에", "home")
    screenshot("02-notify", "카드를 쓰면\n가족 폰에 바로", "누가 어느 카드로 얼마를 썼는지 문장으로 알립니다", "home", GREEN, note=True)
    screenshot("03-calendar", "달력에서\n날짜마다 얼마", "많이 쓴 날일수록 칸이 진합니다", "calendar")
    screenshot("04-stats", "어디에 썼는지\n한눈에", "카테고리, 6개월 흐름, 많이 쓴 곳", "stats")
    screenshot("05-assets", "통장과 카드를\n한자리에", "순자산, 계좌 잔액, 갚을 카드값", "assets")
    screenshot("06-invite", "QR 한 번으로\n가족 연결", "부모님 카드 알림도 사람별로 받아 더합니다", "invite")
    screenshot("07-entry", "금액부터 넣는\n빠른 입력", "그림 카테고리와 계산되는 금액 자판", "entry")
    print("ok:", sorted(p.name for p in (OUT / "screenshots").iterdir()))


if __name__ == "__main__":
    main()
