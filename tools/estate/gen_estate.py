"""Builds the estate ring around the painted citadel.

Outputs (in OUT):
  estate.jpg  2048x2048, shown at 3072x3072 world px: generated land around the town
  inner.webp  the original bg.jpg with a soft alpha edge, shown at (512,512) 2048x2048
  preview.jpg both composited, 1024px, for checking
"""
import math, random, sys
import numpy as np, cv2
from PIL import Image, ImageDraw, ImageFilter

SRC = sys.argv[1]
OUT = sys.argv[2]
S = 3072
OFF = 512
rng = random.Random(7)
nrng = np.random.default_rng(7)

bg = np.asarray(Image.open(SRC).convert("RGB")).astype(np.float32)
# the painting has a thin decorative frame near its edge: mirror the band just inside it over the frame
clean = bg.copy()
B = 80
clean[:B] = bg[2 * B:B:-1][:B]; clean[-B:] = bg[-B - 1:-2 * B - 1:-1][:B][::-1] if False else bg[-2 * B:-B][::-1]
clean[:, :B] = clean[:, 2 * B:B:-1][:, :B]; clean[:, -B:] = clean[:, -2 * B:-B][:, ::-1]

# ---------------------------------------------------------------- plots (world px, ground point)
PLOTS = {
    "MINT":     [(1000, 420), (1560, 380), (2150, 420)],
    "LUMBER":   [(2820, 1050), (2840, 1400), (2820, 2140)],
    "FARM":     [(880, 2900), (1240, 2960), (2010, 2900)],
    "QUARRY":   [(260, 1000), (240, 1390), (270, 1780)],
    "HOSPITAL": [(200, 2700), (430, 2790), (240, 2980)],
    "DRILL":    [(2690, 2720), (2930, 2800), (2770, 2990)],
}
PADS = [p for v in PLOTS.values() for p in v]

def fbm(octaves, base=6, seed=0):
    r = np.random.default_rng(seed)
    acc = np.zeros((S, S), np.float32); amp = 1.0; tot = 0
    for o in range(octaves):
        n = base * 2 ** o
        g = r.random((n + 1, n + 1)).astype(np.float32)
        acc += cv2.resize(g, (S, S), interpolation=cv2.INTER_CUBIC) * amp
        tot += amp; amp *= 0.55
    acc /= tot
    return (acc - acc.min()) / (acc.max() - acc.min())

yy, xx = np.mgrid[0:S, 0:S].astype(np.float32)
# distance outside the inner square (0 inside)
dx = np.maximum(np.maximum(OFF - xx, xx - (OFF + 2047)), 0)
dy = np.maximum(np.maximum(OFF - yy, yy - (OFF + 2047)), 0)
dout = np.sqrt(dx * dx + dy * dy)

n1 = fbm(6, 5, 1); n2 = fbm(5, 12, 2); n3 = fbm(4, 40, 3)

def smooth(a, b, x):
    t = np.clip((x - a) / (b - a), 0, 1); return t * t * (3 - 2 * t)

# zone weights: north / west / east / south by which side of the town you are on
cx = xx - S / 2; cy = yy - S / 2
ang = np.arctan2(cy, cx)
def lobe(center, width):
    d = np.angle(np.exp(1j * (ang - center)))
    return np.exp(-(d / width) ** 2)
wN = lobe(-math.pi / 2, 0.75); wS = lobe(math.pi / 2, 0.75)
wE = lobe(0, 0.75); wW = lobe(math.pi, 0.75)
tot = wN + wS + wE + wW + 1e-6
wN, wS, wE, wW = wN / tot, wS / tot, wE / tot, wW / tot

col = lambda *c: np.array(c, np.float32)
meadow = col(92, 98, 56)
ash = col(96, 82, 74)
stone = col(118, 108, 96)
forest = col(52, 66, 42)
farm = col(104, 100, 58)
base = (wN[..., None] * ash + wW[..., None] * stone + wE[..., None] * forest + wS[..., None] * farm)
mix = smooth(0.35, 0.75, n1)[..., None] * 0.35
base = base * (1 - mix) + meadow * mix
base *= (0.78 + 0.34 * n1[..., None]) * (0.9 + 0.2 * n2[..., None]) * (0.95 + 0.1 * n3[..., None])
# height field: low rolling ground, ridged mountains north, rocky west
ridge = 1 - np.abs(fbm(4, 5, 11) * 2 - 1)
ridge = ridge ** 2.2
mN = (1 - smooth(260, 640, yy))
mW = (1 - smooth(300, 560, xx)) * smooth(400, 700, yy) * (1 - smooth(2100, 2300, yy))
Hh = n1 * 60 + n2 * 25 + ridge * mN * 520 + fbm(5, 18, 12) * mW * 120 + n3 * 8
gy_, gx_ = np.gradient(cv2.GaussianBlur(Hh, (0, 0), 1.5))
nx, ny, nz = -gx_, -gy_, np.ones_like(gx_) * 1.6
nl = np.sqrt(nx * nx + ny * ny + nz * nz)
L = np.array([-0.55, -0.6, 0.58]); L /= np.linalg.norm(L)
shade = np.clip((nx * L[0] + ny * L[1] + nz * L[2]) / nl, 0, 1)
rockc = col(112, 98, 88); peak = col(176, 160, 150)
hm = np.clip(ridge * mN * 1.3, 0, 1)[..., None]
base = base * (1 - hm) + (rockc * (1 - hm) + peak * hm) * hm
img = base * (0.35 + 0.95 * shade[..., None])
SHADE = shade

# extend the painting's edge colours outward so the seam is soft
blur = cv2.GaussianBlur(clean, (0, 0), 28)
cxi = np.clip(xx - OFF, 0, 2047).astype(np.int32); cyi = np.clip(yy - OFF, 0, 2047).astype(np.int32)
# mirror the painting outward (keeps painted detail at the seam); misty blur on the north side
north = (1 - smooth(OFF - 40, OFF + 60, yy))
ext = blur[cyi, cxi]
wext = np.clip(1 - smooth(20, 150 + 200 * north, dout + (n2 - 0.5) * 100), 0, 1)[..., None]
img = img * (1 - wext) + ext * wext

canvas = Image.fromarray(np.clip(img, 0, 255).astype(np.uint8))
d = ImageDraw.Draw(canvas, "RGBA")

def near_pad(x, y, r=170):
    return any((x - px) ** 2 + ((y - py) * 1.6) ** 2 < r * r for px, py in PADS)

def in_ring(x, y, m=40):
    return x < OFF - m or x > OFF + 2047 + m or y < OFF - m or y > OFF + 2047 + m

# ---------------------------------------------------------------- mountains (north)
def mountains():
    x = -100
    peaks = []
    while x < S + 100:
        w = rng.uniform(220, 380); h = rng.uniform(170, 300)
        by = rng.uniform(250, 330)
        peaks.append((x, w, h, by)); x += w * rng.uniform(0.45, 0.7)
    for x, w, h, by in sorted(peaks, key=lambda p: p[3]):
        top = (x + w * rng.uniform(0.4, 0.6), by - h)
        l, r = (x, by), (x + w, by)
        mid = (top[0] + rng.uniform(-20, 20), by)
        d.polygon([l, top, mid], fill=(128, 110, 98, 255))
        d.polygon([mid, top, r], fill=(66, 58, 58, 255))
        # ridgelines
        for k in range(4):
            t = rng.uniform(0.2, 0.8)
            p0 = (top[0] + (l[0] - top[0]) * t * 0.3, top[1] + (by - top[1]) * t * 0.5)
            d.line([p0, (p0[0] + rng.uniform(-30, 30), p0[1] + rng.uniform(40, 90))], fill=(90, 78, 72, 180), width=3)
        if h > 230:
            d.polygon([top, (top[0] - w * 0.08, top[1] + h * 0.16), (top[0] + w * 0.07, top[1] + h * 0.13)], fill=(200, 190, 185, 230))

# ---------------------------------------------------------------- grass strokes for texture
for _ in range(90000):
    x, y = rng.uniform(0, S), rng.uniform(380, S)
    if not in_ring(x, y, -20): continue
    xi, yi = int(min(x, S - 1)), int(min(y, S - 1))
    c = img[yi, xi]
    k = rng.choice([0.7, 0.8, 1.2, 1.3])
    cc = tuple(int(min(255, v * k)) for v in c) + (200,)
    l = rng.uniform(5, 11)
    d.line([(x, y), (x + rng.uniform(-3, 3), y - l)], fill=cc, width=2)

# ---------------------------------------------------------------- rivers continuing the painted ones
def river(pts, width):
    # Catmull-Rom-ish smoothing
    sm = []
    for i in range(len(pts) - 1):
        p0 = pts[max(i - 1, 0)]; p1 = pts[i]; p2 = pts[i + 1]; p3 = pts[min(i + 2, len(pts) - 1)]
        for t in np.linspace(0, 1, 12, endpoint=False):
            t2, t3 = t * t, t * t * t
            sm.append(tuple(0.5 * ((2 * p1[k]) + (-p0[k] + p2[k]) * t + (2 * p0[k] - 5 * p1[k] + 4 * p2[k] - p3[k]) * t2 + (-p0[k] + 3 * p1[k] - 3 * p2[k] + p3[k]) * t3) for k in range(2)))
    sm.append(pts[-1])
    d.line(sm, fill=(84, 70, 50, 255), width=int(width + 26), joint="curve")
    d.line(sm, fill=(52, 66, 84, 255), width=int(width), joint="curve")
    d.line(sm, fill=(70, 88, 108, 200), width=int(width * 0.5), joint="curve")
    return sm

rivers = []
rivers.append(river([(OFF + 1040, OFF + 1990), (1560, 2620), (1640, 2760), (1600, 2900), (1680, 3100)], 70))
rivers.append(river([(OFF + 1990, OFF + 1200), (2640, 1720), (2760, 1760), (2950, 1700), (3120, 1760)], 70))
rivers.append(river([(OFF + 60, OFF + 1620), (440, 2150), (300, 2230), (120, 2190), (-40, 2260)], 70))

def on_river(x, y, m=60):
    for sm in rivers:
        for px, py in sm[::2]:
            if (x - px) ** 2 + (y - py) ** 2 < (m + 40) ** 2:
                return True
    return False

# ---------------------------------------------------------------- lava runoff (west, matching the painted lava)
# ---------------------------------------------------------------- farm fields (south band)
def fields():
    for gy in range(2600, 3072, 92):
        for gx in range(560, 2480, 150):
            x = gx + rng.uniform(-20, 20); y = gy + rng.uniform(-10, 10)
            if near_pad(x + 70, y + 45, 150) or on_river(x + 70, y + 45, 70):
                continue
            if not in_ring(x + 70, y + 45, 60):
                continue
            w, h = rng.uniform(120, 150), rng.uniform(70, 88)
            sk = 26
            poly = [(x + sk, y), (x + w + sk, y), (x + w, y + h), (x, y + h)]
            c = rng.choice([(146, 124, 70), (128, 112, 64), (100, 104, 58), (90, 96, 54), (112, 90, 62)])
            d.polygon(poly, fill=c + (190,), outline=(58, 64, 40, 200))
            for k in range(1, 7):
                t = k / 7
                d.line([(x + sk * (1 - t) + 4, y + h * t), (x + w + sk * (1 - t) - 4, y + h * t)],
                       fill=tuple(int(v * 0.8) for v in c) + (140,), width=2)
fields()

# ---------------------------------------------------------------- rocks (west quarries, north foothills)
def rock(x, y, s, lit=(140, 128, 116), dark=(70, 64, 60)):
    pts = []
    for k in range(7):
        a = k / 7 * 2 * math.pi
        pts.append((x + math.cos(a) * s * rng.uniform(0.7, 1.1), y + math.sin(a) * s * 0.6 * rng.uniform(0.7, 1.1)))
    d.ellipse([x - s, y - s * 0.1, x + s, y + s * 0.6], fill=(30, 26, 24, 90))
    d.polygon(pts, fill=dark + (255,))
    d.polygon([(px, py - s * 0.12) for px, py in pts[3:] + pts[:1]], fill=lit + (255,))

for _ in range(160):
    x, y = rng.uniform(0, 470), rng.uniform(560, 2000)
    if near_pad(x, y, 150) or on_river(x, y): continue
    rock(x, y, rng.uniform(18, 40))
for _ in range(0):
    x, y = rng.uniform(0, S), rng.uniform(300, 520)
    if near_pad(x, y, 150): continue
    rock(x, y, rng.uniform(8, 26), (124, 108, 98), (60, 54, 52))

pl = Image.new('RGBA', (S, S), (0, 0, 0, 0)); pd = ImageDraw.Draw(pl)
# ---------------------------------------------------------------- roads from each plot to the walls
road_ends = {"MINT": lambda p: (p[0], OFF + 60), "LUMBER": lambda p: (OFF + 1990, p[1]),
             "FARM": lambda p: (p[0], OFF + 1990), "QUARRY": lambda p: (OFF + 60, p[1]),
             "HOSPITAL": lambda p: (OFF + 120, OFF + 1980), "DRILL": lambda p: (OFF + 1930, OFF + 1980)}
for kind, ps in PLOTS.items():
    for p in ps:
        e = road_ends[kind](p)
        pts = []
        ox, oy = -(e[1] - p[1]), (e[0] - p[0]); ol = math.hypot(ox, oy) or 1
        ph = rng.uniform(0, 6)
        for t in np.linspace(0, 1, 30):
            wv = math.sin(t * math.pi * 2 + ph) * 26 * math.sin(t * math.pi)
            pts.append((p[0] + (e[0] - p[0]) * t + ox / ol * wv, p[1] + (e[1] - p[1]) * t + oy / ol * wv))
        for wdt, c in [(26, (78, 64, 46, 150)), (16, (128, 106, 78, 210))]:
            pd.line(pts, fill=c, width=wdt, joint="curve")

# bridges where roads cross rivers: plank strips at crossing points
for sm in rivers:
    for kind, ps in PLOTS.items():
        for p in ps:
            e = road_ends[kind](p)
            for t in np.linspace(0, 1, 80):
                x = p[0] + (e[0] - p[0]) * t; y = p[1] + (e[1] - p[1]) * t
                if any((x - a) ** 2 + (y - b) ** 2 < 30 ** 2 for a, b in sm[::2]):
                    pd.rectangle([x - 26, y - 26, x + 26, y + 26], fill=(110, 80, 50, 255), outline=(60, 40, 24, 255), width=3)
                    break

# ---------------------------------------------------------------- cleared plots
for px, py in PADS:
    for k, (r, c) in enumerate([(160, (90, 76, 54, 70)), (140, (108, 90, 64, 170)), (118, (122, 100, 72, 240)), (84, (132, 108, 78, 255))]):
        pd.ellipse([px - r, py - r * 0.42 - 8, px + r, py + r * 0.34], fill=c)

canvas.alpha_composite(pl.filter(ImageFilter.GaussianBlur(3))) if canvas.mode == 'RGBA' else canvas.paste(pl.filter(ImageFilter.GaussianBlur(3)), (0, 0), pl.filter(ImageFilter.GaussianBlur(3)))
d = ImageDraw.Draw(canvas, 'RGBA')
# ---------------------------------------------------------------- forest
def conifer(x, y, s):
    d.ellipse([x - s * 0.7, y - s * 0.15, x + s * 0.9, y + s * 0.3], fill=(18, 22, 16, 110))
    h = s * 2.2
    left = [(x, y - h), (x - s * 0.55, y), (x, y - s * 0.05)]
    right = [(x, y - h), (x, y - s * 0.05), (x + s * 0.55, y)]
    g = rng.uniform(0.85, 1.15)
    d.polygon(left, fill=(int(66 * g), int(88 * g), int(54 * g), 255))
    d.polygon(right, fill=(int(30 * g), int(44 * g), int(34 * g), 255))
    for k in range(1, 4):
        ty = y - h * k / 4
        d.line([(x - s * 0.55 * (1 - k / 4), ty + s * 0.25), (x, ty)], fill=(40, 56, 38, 255), width=2)

trees = []
dens = fbm(4, 6, 9)
for _ in range(30000):
    x, y = rng.uniform(-20, S + 20), rng.uniform(250, S + 40)
    if not in_ring(x, y, 50): continue
    xi, yi = int(min(max(x, 0), S - 1)), int(min(max(y, 0), S - 1))
    p = dens[yi, xi]
    if x > 2580: p += 0.45                           # east forest
    if y > 2580 and 560 < x < 2480: p -= 0.6          # farmland
    if x < 500 and 560 < y < 2050: p -= 0.25          # quarries
    if y < 520: p -= 0.15
    if (x < 560 and y > 2560) or (x > 2560 and y > 2560): p -= 0.35   # camps
    if rng.random() > (p - 0.42) * 2.2: continue
    if near_pad(x, y, 175) or on_river(x, y, 55): continue
    trees.append((x, y, rng.uniform(20, 34)))
# leave the roads clear
road_pts = []
for kind, ps in PLOTS.items():
    for p in ps:
        e = road_ends[kind](p)
        for t in np.linspace(0, 1, 40):
            road_pts.append((p[0] + (e[0] - p[0]) * t, p[1] + (e[1] - p[1]) * t))
road_arr = np.array(road_pts)
# a belt of forest hugging the walls hides where the painting ends (not on the hazy north side)
for _ in range(24000):
    x, y = rng.uniform(OFF - 200, OFF + 2248), rng.uniform(OFF + 300, OFF + 2248)
    ddx = max(OFF - x, x - (OFF + 2047), 0); ddy = max(OFF - y, y - (OFF + 2047), 0)
    din = min(x - OFF, OFF + 2047 - x, OFF + 2047 - y)        # depth inside the painting
    dd = math.hypot(ddx, ddy) if (ddx or ddy) else -din
    if dd < -210 or dd > 150: continue
    if dd < 0 and rng.random() > 1 + dd / 210: continue
    if near_pad(x, y, 175) or on_river(x, y, 50): continue
    if rng.random() > 0.55: continue
    trees.append((x, y, rng.uniform(20, 32)))
trees = [t for t in trees if np.min((road_arr[:, 0] - t[0]) ** 2 + (road_arr[:, 1] - t[1]) ** 2) > 40 ** 2]
for x, y, s in sorted(trees, key=lambda t: t[1]):
    conifer(x, y, s)

# ---------------------------------------------------------------- camp details: tents (SW), fences (SE)
def tent(x, y, s):
    d.ellipse([x - s * 1.1, y - s * 0.2, x + s * 1.2, y + s * 0.35], fill=(20, 16, 12, 110))
    d.polygon([(x - s, y), (x, y - s * 1.1), (x, y + s * 0.15)], fill=(196, 180, 150, 255))
    d.polygon([(x, y - s * 1.1), (x + s, y), (x, y + s * 0.15)], fill=(132, 116, 94, 255))
    d.polygon([(x - s * 0.18, y + s * 0.05), (x, y - s * 0.45), (x + s * 0.18, y + s * 0.07)], fill=(50, 36, 24, 255))
for _ in range(60):
    x, y = rng.uniform(30, 520), rng.uniform(2560, 3050)
    if near_pad(x, y, 165) or on_river(x, y, 60): continue
    tent(x, y, rng.uniform(14, 22))
for k in range(5):
    fx_, fy_ = rng.uniform(60, 500), rng.uniform(2600, 3040)
    if near_pad(fx_, fy_, 160): continue
    d.ellipse([fx_ - 8, fy_ - 4, fx_ + 8, fy_ + 4], fill=(255, 170, 70, 255))
def fence(pts):
    for (a, b), (c2, e2) in zip(pts, pts[1:]):
        d.line([(a, b - 10), (c2, e2 - 10)], fill=(92, 66, 40, 255), width=4)
        d.line([(a, b - 4), (c2, e2 - 4)], fill=(92, 66, 40, 255), width=3)
        n = int(math.hypot(c2 - a, e2 - b) // 18)
        for t in range(n + 1):
            px = a + (c2 - a) * t / max(n, 1); py = b + (e2 - b) * t / max(n, 1)
            d.line([(px, py), (px, py - 16)], fill=(70, 48, 28, 255), width=4)
fence([(2580, 2620), (3040, 2620), (3040, 3050)])
fence([(2580, 3050), (2580, 2900)])
for _ in range(40):   # practice dummies
    x, y = rng.uniform(2600, 3020), rng.uniform(2640, 3040)
    if near_pad(x, y, 160): continue
    d.line([(x, y), (x, y - 22)], fill=(80, 56, 32, 255), width=4)
    d.line([(x - 9, y - 16), (x + 9, y - 16)], fill=(80, 56, 32, 255), width=3)
    d.ellipse([x - 5, y - 30, x + 5, y - 20], fill=(170, 140, 90, 255))

# ---------------------------------------------------------------- painterly pass + haze
out = np.asarray(canvas).astype(np.uint8)
small = cv2.resize(out, (S // 2, S // 2), interpolation=cv2.INTER_AREA)
sty = cv2.stylization(small, sigma_s=12, sigma_r=0.35)
sty = cv2.resize(sty, (S, S), interpolation=cv2.INTER_CUBIC).astype(np.float32)
out = out.astype(np.float32) * 0.45 + sty * 0.55
grain = (n3 - 0.5)[..., None] * 18
out += grain
# north haze (the painting's sky is hazy and pale)
haze = (1 - smooth(0, 360, yy))[..., None] * 0.4
out = out * (1 - haze) + col(170, 146, 138) * haze
# soft dark edge
edge = np.minimum(np.minimum(xx, S - 1 - xx), np.minimum(yy, S - 1 - yy))
vig = (0.72 + 0.28 * smooth(0, 220, edge))[..., None]
out *= vig
out = np.clip(out, 0, 255).astype(np.uint8)

est = Image.fromarray(out).resize((2048, 2048), Image.LANCZOS)
est.save(f"{OUT}/estate.jpg", quality=84, optimize=True, progressive=True)

# ---------------------------------------------------------------- inner painting with soft edge
a = np.zeros((2048, 2048), np.float32)
iy, ix = np.mgrid[0:2048, 0:2048].astype(np.float32)
de = np.minimum(np.minimum(ix, 2047 - ix), np.minimum(iy, 2047 - iy))
wob = (cv2.resize(nrng.random((33, 33)).astype(np.float32), (2048, 2048), interpolation=cv2.INTER_CUBIC) - 0.5) * 110
alpha = smooth(40, 190, de + wob)
rgba = np.dstack([bg.astype(np.uint8), (alpha * 255).astype(np.uint8)])
Image.fromarray(rgba, "RGBA").save(f"{OUT}/inner.webp", quality=88, method=6)

# ---------------------------------------------------------------- preview
full = Image.fromarray(out).convert("RGBA")
full.alpha_composite(Image.fromarray(rgba, "RGBA"), (OFF, OFF))
full.convert("RGB").resize((1024, 1024), Image.LANCZOS).save(f"{OUT}/preview.jpg", quality=88)
print("ok")
