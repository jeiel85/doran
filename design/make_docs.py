"""소개 페이지(docs/)의 그림을 만듭니다.   python design/make_docs.py <장면 그림 폴더> [화면 캡처 폴더]

장면 그림(hero-l·hero-d·m01~m12.png)은 웹의 실제 장면 코드(web/src/scene/scene.ts)로 그린 투명 PNG이고 숫자는 모두 지어낸 것입니다.
화면 캡처는 예시 장부(scripts/fake-peer.mjs demo)로 찍은 1080x2400(폰)·1440x900(PC)입니다."""
import shutil
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "docs/assets"
SCENE = ROOT / "web/src/scene/art"
RES = ROOT / "android/app/src/main/res/drawable-nodpi"
CUT = 1190 / 1344  # 앱과 같은 자리에서 자릅니다(굵은 가지가 화면 오른쪽 끝에 닿는 곳)


def save(img: Image.Image, path: Path, width: int, q: int = 84) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    img.resize((width, round(img.height * width / img.width)), Image.LANCZOS).save(path, quality=q, method=4)


def scenes(src: Path) -> None:
    for name, out, w, q in [("hero-l", "scene-light", 1400, 84), ("hero-d", "scene-dark", 1400, 84)] + \
                           [(f"m{m:02d}", f"months/{m:02d}", 460, 80) for m in range(1, 13)]:
        img = Image.open(src / f"{name}.png")
        save(img.crop((0, 0, round(img.width * CUT), img.height)), OUT / f"art/{out}.webp", w, q)


def keys() -> None:
    """장면 읽는 법에 쓰는 낱개 그림."""
    flower, gold, bird = (Image.open(SCENE / f"{n}.webp").convert("RGBA") for n in ("scene_flower_01", "scene_gold", "scene_bird_0"))
    cells = {"key-flower": flower.crop((0, 0, 212, 212)), "key-fruit": gold.crop((400, 200, 600, 400)),
             "key-bird": bird.crop((256 * 3, 0, 256 * 4, 256)), "key-egg": gold.crop((400, 0, 600, 200)),
             "key-moon": Image.open(SCENE / "scene_moon.webp").convert("RGBA")}
    for name, img in cells.items():
        img = img.crop(img.getchannel("A").getbbox())
        side = max(img.size)
        box = Image.new("RGBA", (side, side), (0, 0, 0, 0))
        box.alpha_composite(img, ((side - img.width) // 2, side - img.height))
        save(box, OUT / f"art/{name}.webp", 200, 86)
    for name in ("art_capture", "art_family", "art_cat_savings"):
        shutil.copyfile(RES / f"{name}.webp", OUT / f"art/{name[4:].replace('_', '-')}.webp")
    shutil.copyfile(ROOT / "web/src/fonts/pretendard.woff2", OUT / "doongji-sans.woff2")


def screens(src: Path) -> None:
    for name in ("home", "home-dark", "calendar", "stats", "assets", "entry", "onboarding"):
        save(Image.open(src / f"{name}.png").convert("RGB"), OUT / f"screens/{name}.webp", 540, 82)
    for name in ("pc", "pc-dark"):
        save(Image.open(src / f"{name}.png").convert("RGB"), OUT / f"screens/{name}.webp", 1440, 82)


if __name__ == "__main__":
    # "-"로 둔 쪽은 건너뜁니다.
    if sys.argv[1] != "-":
        scenes(Path(sys.argv[1]))
        keys()
    if len(sys.argv) > 2:
        screens(Path(sys.argv[2]))
    print("ok", round(sum(p.stat().st_size for p in OUT.rglob("*") if p.is_file()) / 1024), "KB")
