"""소개 페이지(docs/)의 화면 그림을 만듭니다.   python design/make_docs.py <화면 캡처 폴더>

화면 캡처는 예시 장부(scripts/fake-peer.mjs demo)로 찍은 1080x2400(폰)·1440x900(PC)이고 이름과 숫자는 모두 지어낸 것입니다."""
import shutil
import sys
from pathlib import Path

from PIL import Image

ROOT = Path(__file__).resolve().parent.parent
OUT = ROOT / "docs/assets"


def save(src: Path, name: str, width: int) -> None:
    img = Image.open(src / f"{name}.png").convert("RGB")
    img = img.resize((width, round(img.height * width / img.width)), Image.LANCZOS)
    (OUT / "screens").mkdir(parents=True, exist_ok=True)
    img.save(OUT / f"screens/{name}.webp", quality=84, method=6)


if __name__ == "__main__":
    folder = Path(sys.argv[1])
    for n in ("home", "home-dark", "calendar", "stats", "assets", "entry", "onboarding"):
        save(folder, n, 540)
    for n in ("pc", "pc-dark"):
        save(folder, n, 1440)
    shutil.copyfile(ROOT / "web/src/fonts/pretendard.woff2", OUT / "doongji-sans.woff2")  # 웹과 같은 글꼴 파일
    print("ok", round(sum(p.stat().st_size for p in OUT.rglob("*") if p.is_file()) / 1024), "KB")
