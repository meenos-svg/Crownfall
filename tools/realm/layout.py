"""Crownfall realm layout for the 300 x 300-square realm. Writes:
  layout.png   3000 x 3000 colour-coded guide (10 px a square)
  blocked.npy  300 x 300 bool: water / mountains / lava (no castles)
"""
import numpy as np, math
from PIL import Image, ImageDraw, ImageFilter
N = 300; PX = 10; S = N * PX
rng = np.random.default_rng(11)
def fbm(oct_, base, seed):
    r = np.random.default_rng(seed); acc = np.zeros((N, N), np.float32); amp = 1; tot = 0
    for o in range(oct_):
        n = base * 2 ** o
        g = r.random((n + 1, n + 1)).astype(np.float32)
        acc += np.asarray(Image.fromarray(g).resize((N, N), Image.BICUBIC)) * amp; tot += amp; amp *= 0.5
    acc /= tot; return (acc - acc.min()) / (acc.max() - acc.min())
yy, xx = np.mgrid[0:N, 0:N].astype(np.float32)
cx = cy = 150
d = np.hypot(xx - cx, yy - cy)
ang = np.arctan2(yy - cy, xx - cx)
n1 = fbm(5, 4, 1); n2 = fbm(5, 6, 2); n3 = fbm(4, 10, 3)

# terrain codes
OCEAN, LAKE, RIVER, MOUNT, LAVA, OBS, ASH, GRASS, FOREST, FARM, HILLS, SAND, ROAD, MARSH = range(14)
T = np.full((N, N), GRASS, np.int32)

# outer coast: the realm is a continent; sea at the edges with a ragged shore
edge = np.minimum(np.minimum(xx, yy), np.minimum(N - 1 - xx, N - 1 - yy))
coast = edge + (n1 - 0.5) * 34 + (n3 - 0.5) * 10
T[coast < 12] = OCEAN
T[(coast >= 12) & (coast < 15)] = SAND
# a few islands off the coast
for (ix, iy, ir) in [(14, 120, 5), (285, 210, 6), (120, 287, 4), (270, 18, 4)]:
    isl = np.hypot(xx - ix, yy - iy) + (n2 - 0.5) * 4 < ir
    T[isl] = GRASS; T[isl & (np.hypot(xx - ix, yy - iy) + (n2 - 0.5) * 4 > ir - 1.3)] = SAND

# mountain ranges: north-west arc and east spine (natural borders between regions)
mnt = np.zeros((N, N), bool)
for (ax, ay, bx, by, w) in [(30, 60, 95, 22, 9), (95, 22, 140, 30, 7), (230, 40, 262, 120, 8), (262, 120, 250, 190, 7), (40, 230, 70, 265, 7)]:
    t = np.clip(((xx - ax) * (bx - ax) + (yy - ay) * (by - ay)) / ((bx - ax) ** 2 + (by - ay) ** 2), 0, 1)
    dist = np.hypot(xx - (ax + t * (bx - ax)), yy - (ay + t * (by - ay)))
    mnt |= dist + (n2 - 0.5) * 18 + (n3 - 0.5) * 8 < w
T[mnt & (T != OCEAN)] = MOUNT
hills = np.zeros((N, N), bool)
for (ax, ay, bx, by, w) in [(30, 60, 95, 22, 16), (95, 22, 140, 30, 13), (230, 40, 262, 120, 15), (262, 120, 250, 190, 13), (40, 230, 70, 265, 13)]:
    t = np.clip(((xx - ax) * (bx - ax) + (yy - ay) * (by - ay)) / ((bx - ax) ** 2 + (by - ay) ** 2), 0, 1)
    hills |= np.hypot(xx - (ax + t * (bx - ax)), yy - (ay + t * (by - ay))) + (n2 - 0.5) * 14 < w
T[hills & (T == GRASS)] = HILLS

# centre: obsidian plateau (zone 4, ~20 squares) ringed by ash wastes and lava rifts (zone 3, to ~55)
T[(d + (n3 - 0.5) * 6 < 55) & (T == GRASS)] = ASH
T[(d + (n3 - 0.5) * 4 < 22)] = OBS
lava = np.zeros((N, N), bool)
for k in range(5):   # five lava rifts radiating out of the plateau, gaps between them for roads
    a0 = k * 2 * math.pi / 5 + 0.35
    da = np.angle(np.exp(1j * (ang - a0 - (d / 60) * 0.5)))
    lava |= (np.abs(da) * d < 2.2 + n3 * 1.5) & (d > 25) & (d < 50)
T[lava] = LAVA
T[(np.abs(d - 23.5) < 1.6 + (n3 - 0.5)) & (T == OBS)] = LAVA   # a lava moat, crossed by the roads below

# rivers: from the mountains down to the sea, each joining a lake
def river(pts, width):
    m = np.zeros((N, N), bool)
    dense = []
    for (ax, ay), (bx, by) in zip(pts, pts[1:]):
        for t in np.linspace(0, 1, 12, endpoint=False):
            x = ax + (bx - ax) * t; y = ay + (by - ay) * t
            off = math.sin((x + y) / 7.0) * 3.2
            nx_, ny_ = -(by - ay), (bx - ax); l = math.hypot(nx_, ny_) or 1
            dense.append((x + nx_ / l * off, y + ny_ / l * off))
    dense.append(pts[-1]); pts = dense
    for (ax, ay), (bx, by) in zip(pts, pts[1:]):
        t = np.clip(((xx - ax) * (bx - ax) + (yy - ay) * (by - ay)) / max((bx - ax) ** 2 + (by - ay) ** 2, 1), 0, 1)
        dist = np.hypot(xx - (ax + t * (bx - ax)), yy - (ay + t * (by - ay)))
        m |= dist < width + (n3 - 0.5) * 0.8
    return m
rv = river([(80, 38), (88, 70), (78, 98), (96, 110), (84, 140), (60, 160), (40, 190), (14, 205)], 2.1)
rv |= river([(245, 80), (215, 95), (200, 75), (180, 60), (165, 30), (160, 8)], 2.0)
rv |= river([(255, 160), (225, 185), (205, 215), (215, 245), (190, 270), (195, 292)], 2.2)
rv |= river([(60, 250), (95, 235), (110, 210), (130, 205)], 1.7)
T[rv & (T != OCEAN)] = RIVER
for (lx, ly, r) in [(96, 112, 9), (215, 240, 12), (128, 205, 7), (185, 62, 7), (52, 120, 6)]:
    T[(np.hypot(xx - lx, yy - ly) + (n2 - 0.5) * 5 < r) & (T != OCEAN)] = LAKE
T[(np.hypot(xx - 150, yy - 255) + (n1 - .5) * 6 < 10) & (T == GRASS)] = MARSH

# forests: big patches in the outer ring and heartland, never in the centre
forest = (n2 > 0.56) & (d > 60) & (T == GRASS)
T[forest] = FOREST
farm = (n1 > 0.6) & (d > 58) & (d < 105) & (T == GRASS)
T[farm] = FARM

# roads: from the citadel out to the four sides and a ring road, so castles have open ground beside them
road = np.zeros((N, N), bool)
for a in [0.0, math.pi / 2, math.pi, 1.5 * math.pi, math.pi / 4 + 0.1]:
    for r in np.linspace(14, 135, 600):
        wob = math.sin(r / 9 + a * 3) * 4
        x = cx + r * math.cos(a) + wob * math.sin(a); y = cy + r * math.sin(a) - wob * math.cos(a)
        xi, yi = int(round(x)), int(round(y))
        if 0 <= xi < N and 0 <= yi < N: road[max(0, yi - 1):yi + 1, max(0, xi - 1):xi + 1] = True
for t in np.linspace(0, 2 * math.pi, 1400):
    r = 80 + math.sin(t * 5) * 4
    xi, yi = int(round(cx + r * math.cos(t))), int(round(cy + r * math.sin(t)))
    road[max(0, yi - 1):yi + 1, max(0, xi - 1):xi + 1] = True
okroad = road & ~np.isin(T, [OCEAN, MOUNT])
T[okroad] = ROAD       # roads cross rivers and lava on bridges

blocked = np.isin(T, [OCEAN, LAKE, RIVER, MOUNT, LAVA])
np.save("/tmp/newmap/blocked.npy", blocked); np.save("/tmp/newmap/terrain.npy", T)

COL = {OCEAN: (32, 62, 96), LAKE: (52, 96, 140), RIVER: (60, 110, 160), MOUNT: (128, 122, 118), LAVA: (235, 90, 20),
       OBS: (28, 26, 30), ASH: (92, 82, 76), GRASS: (118, 150, 70), FOREST: (40, 86, 44), FARM: (205, 180, 90),
       HILLS: (150, 140, 96), SAND: (214, 196, 150), ROAD: (176, 140, 96), MARSH: (84, 110, 80)}
rgb = np.zeros((N, N, 3), np.uint8)
for k, c in COL.items(): rgb[T == k] = c
img = Image.fromarray(rgb).resize((S, S), Image.NEAREST).filter(ImageFilter.GaussianBlur(4))
dr = ImageDraw.Draw(img)
dr.ellipse([cx * PX - 60, cy * PX - 60, cx * PX + 60, cy * PX + 60], fill=(200, 160, 40))   # citadel spot
img.save("/tmp/newmap/layout.png")
img.resize((900, 900), Image.LANCZOS).save("/tmp/newmap/layout_small.jpg", quality=90)
print("blocked %.0f%%" % (blocked.mean() * 100))
