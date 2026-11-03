#!/usr/bin/env python3
"""
Deriva, POR PROCESSAMENTO (sem desenho a mao), as duas texturas-fonte do tanque multibloco que o gerador de texturas conectadas pede:
NxN (16, 32...) com uma moldura de N/8 pixels em volta (2 em 16x16, 4 em 32x32; docs/TEXTURAS_CONECTADAS.md).

A textura do tanque atual (rocket_fuel_tank.png) nao tem moldura propria: a borda dela e o desenho do corpo. Entao:
  - a MOLDURA vem do anel de 2 pixels de fora de machine_casing.png (a chapa metalica que o modelo atual ja usa nos aneis do tanque);
  - o MIOLO (12x12) vem do centro (pixels 2..13) da textura do tanque (lado) ou do topo do tanque (pontas).

Provisorio: a arte final dos tanques com moldura (feita a parte, em art/_work/) substitui estes dois PNGs e basta rodar
  python tools/gen_connected_block.py --name rocket_fuel_tank --texture spacehorizons:block/rocket_fuel_tank_frame \
      --texture-end spacehorizons:block/rocket_fuel_tank_frame_end --frame 2 --render-type solid
sem mudar codigo. Este script e a gerar de novo os provisorios:
  python tools/derive_tank_frame.py rocket_fuel_tank hydrogen_tank xenon_tank
  python tools/gen_connected_block.py ... (acima)

Requer Pillow.
"""
import argparse
import os

from PIL import Image

ASSETS = os.path.join("src", "main", "resources", "assets", "spacehorizons", "textures", "block")


def load(name, size=None):
    image = Image.open(os.path.join(ASSETS, name + ".png")).convert("RGBA")
    if image.width != image.height or image.width % 16:
        raise SystemExit(name + " precisa ser quadrada, de lado múltiplo de 16")
    if size and image.width != size:
        image = image.resize((size, size), Image.NEAREST)
    return image


def derive(frame_source, core_source, frame):
    n = core_source.width
    out = Image.new("RGBA", (n, n))
    for y in range(n):
        for x in range(n):
            inside = frame <= x < n - frame and frame <= y < n - frame
            out.putpixel((x, y), core_source.getpixel((x, y)) if inside else frame_source.getpixel((x, y)))
    return out


def main():
    ap = argparse.ArgumentParser(description="Deriva <tanque>_frame e <tanque>_frame_end (moldura = anel de machine_casing).")
    ap.add_argument("tanks", nargs="*", default=["rocket_fuel_tank"], help="ids dos tanques (padrão: rocket_fuel_tank)")
    args = ap.parse_args()
    for tank in args.tanks:
        side_src = load(tank)
        n = side_src.width
        frame = n // 8  # 2 px em 16x16, 4 px em 32x32: a mesma proporção (use --frame igual no gen_connected_block.py)
        casing = load("machine_casing", n)
        derive(casing, side_src, frame).save(os.path.join(ASSETS, tank + "_frame.png"))
        derive(casing, load(tank + "_top", n), frame).save(os.path.join(ASSETS, tank + "_frame_end.png"))
        print(f"{tank}_frame.png e {tank}_frame_end.png ({n}x{n}, moldura {frame}) derivados de machine_casing + {tank}(_top)")


if __name__ == "__main__":
    main()
