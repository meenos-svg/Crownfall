"""Green-screen cutout: cutout.py in.jpg out.webp [grid]  (grid=2 splits a 2x2 sheet into out_1..4)."""
import sys, numpy as np
from PIL import Image, ImageFilter
src, out = sys.argv[1], sys.argv[2]
grid = int(sys.argv[3]) if len(sys.argv) > 3 else 1
im = np.asarray(Image.open(src).convert("RGB")).astype(np.float32)
r, g, b = im[..., 0], im[..., 1], im[..., 2]
# how "green screen" a pixel is
gs = g - np.maximum(r, b)
alpha = 1 - np.clip((gs - 25) / 60, 0, 1)
# remove green spill on the edges
spill = np.maximum(g - np.maximum(r, b), 0)
im[..., 1] = g - spill * 0.9 * (1 - alpha * 0.6)
# soft edges and glows: no channel may be greener than red
edge = alpha < 0.97
im[..., 1] = np.where(edge, np.minimum(im[..., 1], np.maximum(r, b) * 1.02), im[..., 1])
a = Image.fromarray((alpha * 255).astype(np.uint8)).filter(ImageFilter.MinFilter(3)).filter(ImageFilter.GaussianBlur(0.8))
rgba = Image.fromarray(np.dstack([np.clip(im, 0, 255).astype(np.uint8), np.asarray(a)]), "RGBA")
def save(img, path):
    bb = img.getchannel("A").point(lambda v: 255 if v > 20 else 0).getbbox()
    img = img.crop(bb)
    if img.width > 640: img = img.resize((640, round(img.height * 640 / img.width)), Image.LANCZOS)
    img.save(path, quality=90, method=6); print(path, img.size)
if grid == 1: save(rgba, out)
else:
    W, H = rgba.size
    for i in range(4):
        x, y = (i % 2) * W // 2, (i // 2) * H // 2
        save(rgba.crop((x, y, x + W // 2, y + H // 2)), out.replace(".webp", f"_{i+1}.webp"))
