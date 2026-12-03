"""Bake each realm's ground into assets/realms/<realm>/terrain.bin for the isometric map (part 100).

One byte per map square, row by row (index = y * 300 + x), 90,000 bytes:
  0 grass  1 meadow  2 forest  3 dirt/sand  4 snow
  8 rock   9 water   10 lava          (8 and up are blocked: no castles, camps or spawns)

Blocked squares come from the server's own land masks (land_mask_hi: supabase/97 for realm 1, supabase/124 for
realms 2 and 3; else the old 100 x 100 land_mask in supabase/11, plus the 6-square edge the server never builds on), so the phone and the
server always agree. Only the *look* of a square (grass vs forest, rock vs water) is sampled from the painting.

    python3 tools/realm/terrain_bin.py
"""
import os
import re
import sys

import numpy as np
from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
N = 300
EDGE = 6


def hex_bits(h: str, count: int) -> np.ndarray:
    bits = np.zeros(count, dtype=bool)
    for i in range(count):
        nib = int(h[i // 4], 16)
        bits[i] = (nib >> (3 - i % 4)) & 1
    return bits


def blocked_mask(realm: str) -> np.ndarray:
    hi = None
    for f in ("124_realm_land.sql", "97_realm1_map.sql"):   # newest full-detail land map first
        src = open(os.path.join(ROOT, "supabase", f)).read()
        hi = re.search(r"land_mask_hi = '([0-9a-f]+)' WHERE id = '" + realm + "'", src)
        if hi:
            break
    if hi:
        b = hex_bits(hi.group(1), N * N).reshape(N, N)
    else:
        s11 = open(os.path.join(ROOT, "supabase", "11_land.sql")).read()
        lo = re.search(r"land_mask = '([0-9a-f]+)' WHERE id = '" + realm + "'", s11)
        if lo:
            small = hex_bits(lo.group(1), 100 * 100).reshape(100, 100)
            b = np.repeat(np.repeat(small, 3, axis=0), 3, axis=1)
        else:
            b = np.zeros((N, N), dtype=bool)
    b = b.copy()
    b[:EDGE, :] = True; b[-EDGE:, :] = True; b[:, :EDGE] = True; b[:, -EDGE:] = True
    return b


def painting(realm: str) -> np.ndarray:
    tiles = os.path.join(ROOT, "app", "src", "main", "assets", "realms", realm)
    if os.path.isdir(tiles) and os.path.exists(os.path.join(tiles, "0.jpg")):
        parts = [Image.open(os.path.join(tiles, f"{i}.jpg")).convert("RGB") for i in range(9)]
        w, h = parts[0].size
        full = Image.new("RGB", (w * 3, h * 3))
        for i, p in enumerate(parts):
            full.paste(p.resize((w, h)), ((i % 3) * w, (i // 3) * h))
    else:
        full = Image.open(os.path.join(ROOT, "app", "src", "main", "assets", "realms", realm + ".jpg")).convert("RGB")
    return np.asarray(full.resize((N, N), Image.BOX), dtype=np.float32)


def classify(realm: str) -> np.ndarray:
    blocked = blocked_mask(realm)
    rgb = painting(realm)
    r, g, b = rgb[..., 0], rgb[..., 1], rgb[..., 2]
    lum = (r * 0.299 + g * 0.587 + b * 0.114)
    out = np.zeros((N, N), dtype=np.uint8)
    # open ground
    out[:] = 0
    out[(g > r * 1.05) & (lum > 95)] = 1                       # bright green: meadow
    out[(g > r * 1.02) & (lum < 70)] = 2                       # dark green: forest
    out[(r > g * 1.08) & (r > b * 1.25) & (lum > 85)] = 3       # tan: dirt / sand
    out[(lum > 190) & (abs(r - b) < 30)] = 4                    # white: snow
    # blocked ground keeps the server's verdict; the painting only picks rock, water or lava
    water = (b > r * 1.08) & (b > g * 0.92)
    lava = (r > 150) & (r > g * 1.7) & (r > b * 1.7)
    kind = np.full((N, N), 8, dtype=np.uint8)
    kind[water] = 9
    kind[lava] = 10
    kind[:EDGE, :] = 9; kind[-EDGE:, :] = 9; kind[:, :EDGE] = 9; kind[:, -EDGE:] = 9   # the realm's edge is sea
    out[blocked] = kind[blocked]
    return out


def main(realms):
    for realm in realms:
        t = classify(realm)
        d = os.path.join(ROOT, "app", "src", "main", "assets", "realms", realm)
        os.makedirs(d, exist_ok=True)
        with open(os.path.join(d, "terrain.bin"), "wb") as f:
            f.write(t.tobytes())
        counts = {k: int((t == k).sum()) for k in range(11) if (t == k).any()}
        print(realm, counts)


if __name__ == "__main__":
    main(sys.argv[1:] or ["realm-1", "realm-2", "realm-3"])
