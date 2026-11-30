# 안드로이드 런처 아이콘 생성기 (한 번만 실행하면 됩니다)
import math
import os

from PIL import Image, ImageDraw

BG = (11, 18, 32)
DROP = (79, 209, 197)
HILITE = (233, 254, 251)

SS = 4  # 안티앨리어싱용 확대 배율

# 안드로이드가 요구하는 화면 밀도별 크기
SIZES = {
    "mdpi": 48,
    "hdpi": 72,
    "xhdpi": 96,
    "xxhdpi": 144,
    "xxxhdpi": 192,
}

ROOT = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                    "app", "src", "main", "res")


def droplet(d, cx, cy, r, color):
    """원 + 삼각형을 합쳐 물방울 모양을 그린다"""
    apex_h = r * 2.35
    ax, ay = cx, cy - apex_h
    theta = math.acos(min(1.0, r / apex_h))
    tx, ty = r * math.sin(theta), r * math.cos(theta)
    d.ellipse([cx - r, cy - r, cx + r, cy + r], fill=color)
    d.polygon([(ax, ay), (cx - tx, cy - ty), (cx + tx, cy - ty)], fill=color)


def make(size, round_icon=False):
    S = size * SS
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    if round_icon:
        d.ellipse([0, 0, S, S], fill=BG)
    else:
        d.rounded_rectangle([0, 0, S, S], radius=int(S * 0.22), fill=BG)

    r = S * 0.20
    cx, cy = S / 2, S / 2 + S * 0.12
    droplet(d, cx, cy, r, DROP)

    hr = r * 0.30
    d.ellipse([cx - hr * 1.5, cy - hr * 1.3, cx - hr * 0.1, cy + hr * 0.3], fill=HILITE)

    return img.resize((size, size), Image.LANCZOS)


for density, px in SIZES.items():
    folder = os.path.join(ROOT, "mipmap-" + density)
    os.makedirs(folder, exist_ok=True)
    make(px).save(os.path.join(folder, "ic_launcher.png"))
    make(px, round_icon=True).save(os.path.join(folder, "ic_launcher_round.png"))
    print(density, px, "완료")

print("아이콘 생성 끝")
