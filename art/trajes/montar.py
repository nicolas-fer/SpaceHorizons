"""Monta as duas camadas vestidas do traje (humanoid e humanoid_leggings, 64x32, layout vanilla) a partir dos materiais
escolhidos (tecido e metal, 16x16, repetidos em 1:1 a partir do canto de cada face) e dos detalhes do traje espacial.

Uso: python montar.py <tecido.png> <metal.png> <saida_humanoid.png> <saida_leggings.png> [--boneco previa.png]
Geometria das faces: faces.json (gerado pelo build_atlas.py da skill com armadura_humanoid.json).
"""
import json
import sys
from pathlib import Path

from PIL import Image

HERE = Path(__file__).parent
FACES = json.load(open(HERE / "faces.json"))
VISOR = "#1C2F5C"
VISOR_LUZ = "#5FA8E0"
VISOR_BRILHO = "#CFEFFF"
LUZ_VERDE = "#5BD16A"
LUZ_VERMELHA = "#E0504A"


def hexrgba(h):
    return (int(h[1:3], 16), int(h[3:5], 16), int(h[5:7], 16), 255)


def tile(mat, w, h):
    out = Image.new("RGBA", (w, h))
    for y in range(h):
        for x in range(w):
            out.putpixel((x, y), mat.getpixel((x % mat.width, y % mat.height)))
    return out


def faces(element):
    return [f for f in FACES if f["element"] == element]


def build(tecido, metal, layer):
    img = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    for f in FACES:
        el, face = f["element"], f["face"]
        x0, y0, x1, y1 = f["atlas_px"]
        w, h = x1 - x0, y1 - y0
        part = tile(tecido, w, h)
        rows_metal = []
        clear_rows = []
        if layer == "humanoid":
            if el == "head":
                if face in ("north", "east", "south", "west"):
                    rows_metal = [7]
            elif el == "body":
                if face in ("north", "east", "south", "west"):
                    rows_metal = [11]
            elif el == "arm":
                if face in ("north", "east", "south", "west"):
                    rows_metal = [10, 11]
                elif face == "down":
                    part = tile(metal, w, h)
            elif el == "leg":  # botas: só a metade de baixo
                if face == "up":
                    part = Image.new("RGBA", (w, h))
                elif face == "down":
                    part = tile(metal, w, h)
                else:
                    clear_rows = list(range(0, 6))
                    rows_metal = [6, 10, 11]
        else:  # humanoid_leggings
            if el == "head" or el == "arm":
                continue
            if el == "body":  # só a cintura
                if face == "up":
                    part = Image.new("RGBA", (w, h))
                elif face != "down":
                    clear_rows = list(range(0, 7))
                    rows_metal = [7]
            elif el == "leg":
                if face in ("north", "east", "south", "west"):
                    rows_metal = [11]
        m = tile(metal, w, h)
        for r in rows_metal:
            for x in range(w):
                part.putpixel((x, r), m.getpixel((x, r)))
        for r in clear_rows:
            for x in range(w):
                part.putpixel((x, r), (0, 0, 0, 0))
        img.paste(part, (x0, y0))

    def px(el, face, x, y, color):
        f = next(f for f in FACES if f["element"] == el and f["face"] == face)
        img.putpixel((f["atlas_px"][0] + x, f["atlas_px"][1] + y), hexrgba(color) if isinstance(color, str) else color)

    if layer == "humanoid":
        # viseira na frente do capacete, com aro de metal
        mf = metal
        for y in range(1, 7):
            for x in range(1, 7):
                edge = y in (1, 6) or x in (1, 6)
                px("head", "north", x, y, mf.getpixel((x, y)) if edge else VISOR)
        for (x, y) in [(2, 2), (3, 2), (2, 3)]:
            px("head", "north", x, y, VISOR_LUZ)
        px("head", "north", 2, 2, VISOR_BRILHO)
        # painel no peito
        for y in range(2, 6):
            for x in range(2, 6):
                px("body", "north", x, y, mf.getpixel((x, y)))
        px("body", "north", 3, 3, LUZ_VERDE)
        px("body", "north", 4, 3, LUZ_VERMELHA)
        # mochila de oxigênio nas costas
        for y in range(1, 9):
            for x in range(2, 6):
                px("body", "south", x, y, mf.getpixel((x, y)) if x in (2, 5) or y in (1, 8) else tecido.getpixel((x, y)))
    else:
        # joelheira
        for y in range(4, 7):
            for x in range(0, 4):
                px("leg", "north", x, y, metal.getpixel((x, y)))
    return img


def boneco(hum, leg, out):
    """Prévia de frente: capacete, tronco, braços e pernas como um boneco (leggings por baixo, botas por cima)."""
    def face(img, el, f):
        r = next(x for x in FACES if x["element"] == el and x["face"] == f)["atlas_px"]
        return img.crop(r)
    doll = Image.new("RGBA", (16, 32), (0, 0, 0, 0))
    doll.alpha_composite(face(leg, "body", "north"), (4, 8))
    doll.alpha_composite(face(leg, "leg", "north"), (4, 20))
    doll.alpha_composite(face(leg, "leg", "north").transpose(Image.FLIP_LEFT_RIGHT), (8, 20))
    doll.alpha_composite(face(hum, "head", "north"), (4, 0))
    doll.alpha_composite(face(hum, "body", "north"), (4, 8))
    doll.alpha_composite(face(hum, "arm", "north"), (0, 8))
    doll.alpha_composite(face(hum, "arm", "north").transpose(Image.FLIP_LEFT_RIGHT), (12, 8))
    doll.alpha_composite(face(hum, "leg", "north"), (4, 20))
    doll.alpha_composite(face(hum, "leg", "north").transpose(Image.FLIP_LEFT_RIGHT), (8, 20))
    back = Image.new("RGBA", (16, 32), (0, 0, 0, 0))
    back.alpha_composite(face(leg, "body", "south"), (4, 8))
    back.alpha_composite(face(hum, "head", "south"), (4, 0))
    back.alpha_composite(face(hum, "body", "south"), (4, 8))
    back.alpha_composite(face(hum, "arm", "south"), (0, 8))
    back.alpha_composite(face(hum, "arm", "south"), (12, 8))
    back.alpha_composite(face(leg, "leg", "south"), (4, 20))
    back.alpha_composite(face(leg, "leg", "south"), (8, 20))
    back.alpha_composite(face(hum, "leg", "south"), (4, 20))
    back.alpha_composite(face(hum, "leg", "south"), (8, 20))
    sheet = Image.new("RGBA", (40, 34), (96, 96, 96, 255))
    sheet.alpha_composite(doll, (2, 1))
    sheet.alpha_composite(back, (22, 1))
    sheet.resize((40 * 8, 34 * 8), Image.NEAREST).save(out)


if __name__ == "__main__":
    tec = Image.open(sys.argv[1]).convert("RGBA")
    met = Image.open(sys.argv[2]).convert("RGBA")
    hum = build(tec, met, "humanoid")
    leg = build(tec, met, "leggings")
    hum.save(sys.argv[3])
    leg.save(sys.argv[4])
    if "--boneco" in sys.argv:
        boneco(hum, leg, sys.argv[sys.argv.index("--boneco") + 1])
