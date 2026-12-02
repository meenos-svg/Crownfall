"""Cut a green-screen sheet into separate buildings.

  python3 sheet.py sheet.jpg out_prefix [pick]     e.g. sheet.py hall.jpg painted/hall  ->  painted/hall_1..4.webp
Buildings are found as separate blobs (floating runes and sparks stay with their building), ordered
top-to-bottom, left-to-right. `pick` chooses which ones become levels 1-4, e.g. "1,2,4,5".
"""
import sys, numpy as np
from PIL import Image, ImageFilter
from scipy import ndimage

src, prefix = sys.argv[1], sys.argv[2]
quad = len(sys.argv) > 3 and sys.argv[3] == "quad"      # cut by quarters (things in a quarter stay together)
pick = [int(v) for v in sys.argv[3].split(",")] if len(sys.argv) > 3 and not quad else None
im = np.asarray(Image.open(src).convert("RGB")).astype(np.float32)
# grid lines between the quarters: whole dark rows / columns become green screen
dark = im.max(axis=2) < 70
for axis in (0, 1):
    lines = dark.mean(axis=axis) > 0.93
    lines = np.convolve(lines, np.ones(5), "same") > 0
    if axis == 0: im[:, lines] = (0, 255, 0)
    else: im[lines, :] = (0, 255, 0)
r, g, b = im[..., 0], im[..., 1], im[..., 2]
gs = g - np.maximum(r, b)
alpha = 1 - np.clip((gs - 25) / 60, 0, 1)
spill = np.maximum(g - np.maximum(r, b), 0)
im[..., 1] = g - spill * 0.9 * (1 - alpha * 0.6)
edge = alpha < 0.97
im[..., 1] = np.where(edge, np.minimum(im[..., 1], np.maximum(r, b) * 1.02), im[..., 1])
# soft pixels (smoke, glow) still tinted by the screen fade out instead of showing a green haze
soft = alpha < 0.97
alpha = np.where(soft, alpha * (1 - np.clip((gs + 5) / 30, 0, 1)), alpha)
a = np.asarray(Image.fromarray((alpha * 255).astype(np.uint8)).filter(ImageFilter.MinFilter(3)).filter(ImageFilter.GaussianBlur(0.8)))
rgba = np.dstack([np.clip(im, 0, 255).astype(np.uint8), a])

solid = a > 40
if quad:
    H, W = a.shape
    for lvl, (y, x) in enumerate([(0, 0), (0, 1), (1, 0), (1, 1)], 1):
        part = rgba[y * H // 2:(y + 1) * H // 2, x * W // 2:(x + 1) * W // 2].copy()
        sm = part[..., 3] > 40
        lb, nn = ndimage.label(ndimage.binary_dilation(sm, iterations=4))
        sz = ndimage.sum(sm, lb, range(1, nn + 1))
        keep = np.isin(lb, [k + 1 for k in range(nn) if sz[k] >= sm.sum() * 0.004])
        part[..., 3] = np.where(keep, part[..., 3], 0)
        img = Image.fromarray(part, "RGBA")
        img = img.crop(img.getchannel("A").point(lambda v: 255 if v > 20 else 0).getbbox())
        if img.width > 640: img = img.resize((640, round(img.height * 640 / img.width)), Image.LANCZOS)
        img.save(f"{prefix}_{lvl}.webp", quality=90, method=6); print(f"{prefix}_{lvl}.webp", img.size)
    sys.exit(0)
grown = ndimage.binary_dilation(solid, iterations=6)
lab, n = ndimage.label(grown)
sizes = ndimage.sum(solid, lab, range(1, n + 1))
big = [k + 1 for k in range(n) if sizes[k] >= solid.sum() * 0.03]
boxes = {k: ndimage.find_objects((lab == k).astype(int))[0] for k in big}
# small bits (runes, sparks) join the nearest building
for k in range(1, n + 1):
    if k in big or sizes[k - 1] == 0: continue
    cy, cx = ndimage.center_of_mass(solid & (lab == k))
    def gap(m):   # distance from the bit to building m's box
        sl = boxes[m]
        return max(sl[0].start - cy, 0, cy - sl[0].stop) + max(sl[1].start - cx, 0, cx - sl[1].stop)
    near = min(big, key=gap)
    lab[lab == k] = near if gap(near) < 60 else 0
objs = [(ndimage.find_objects((lab == k).astype(int))[0], k, sizes[k - 1]) for k in big]
# rows: group by vertical centre
objs.sort(key=lambda o: (o[0][0].start + o[0][0].stop) / 2)
rows, cur = [], []
for o in objs:
    cy = (o[0][0].start + o[0][0].stop) / 2
    if cur and cy - (cur[-1][0][0].start + cur[-1][0][0].stop) / 2 > a.shape[0] * 0.2:
        rows.append(cur); cur = []
    cur.append(o)
if cur: rows.append(cur)
ordered = [o for row in rows for o in sorted(row, key=lambda o: o[0][1].start)]
print(f"found {len(ordered)} buildings")
chosen = [ordered[k - 1] for k in pick] if pick else ordered[:4]
for lvl, (sl, i, _) in enumerate(chosen, 1):
    mask = (lab == i)
    part = rgba.copy(); part[..., 3] = np.where(mask, part[..., 3], 0)
    img = Image.fromarray(part, "RGBA")
    bb = img.getchannel("A").point(lambda v: 255 if v > 20 else 0).getbbox()
    img = img.crop(bb)
    if img.width > 640: img = img.resize((640, round(img.height * 640 / img.width)), Image.LANCZOS)
    path = f"{prefix}_{lvl}.webp"
    img.save(path, quality=90, method=6); print(path, img.size)
