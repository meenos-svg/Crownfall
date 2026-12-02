"""Remove green-screen tint from art that has no real green in it: degreen.py file.webp ...
Olive / lime haze becomes brown dust and thins out; real orange fire and purple magic are left alone."""
import sys, numpy as np
from PIL import Image
for f in sys.argv[1:]:
    a = np.asarray(Image.open(f).convert("RGBA")).astype(np.float32)
    r, g, b, al = a[..., 0], a[..., 1], a[..., 2], a[..., 3]
    tint = (g > r * 0.85) & (g > b + 25)          # olive, lime, yellow-green
    a[..., 1] = np.where(tint, r * 0.68, np.minimum(g, np.maximum(r, b)))
    a[..., 0] = np.where(tint, r * 0.85, r)
    a[..., 2] = np.where(tint, np.maximum(b, r * 0.45), b)
    a[..., 3] = np.where(tint & (al < 250), al * 0.45, al)
    Image.fromarray(np.clip(a, 0, 255).astype(np.uint8), "RGBA").save(f, quality=90, method=6)
