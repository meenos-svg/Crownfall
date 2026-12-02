"""Cut a 2x2 green-screen sheet whose art has real green in it (leaves, potions): only green
connected to the image edge is background.   sheet_flood.py sheet.jpg out_prefix  ->  out_prefix_1..4.webp"""
import sys, numpy as np
from PIL import Image, ImageFilter
from scipy import ndimage
im = np.asarray(Image.open(sys.argv[1]).convert("RGB")).astype(np.float32)
r, g, b = im[..., 0], im[..., 1], im[..., 2]
screen = ((g - np.maximum(r, b)) > 60) & (g > 170)
lab, _ = ndimage.label(screen)
border = set(np.unique(np.concatenate([lab[0], lab[-1], lab[:, 0], lab[:, -1]]))) - {0}
bgm = np.isin(lab, list(border))
# enclosed pockets of the exact screen colour (bright, saturated) go too; real leaves are darker / olive
bgm |= (g > 185) & (r < 120) & (b < 120) & ((g - np.maximum(r, b)) > 90)
bgm = ndimage.binary_dilation(bgm, iterations=1)
edge = ndimage.binary_dilation(bgm, iterations=3) & ~bgm
im[..., 1] = np.where(edge, np.minimum(g, np.maximum(r, b) * 1.05), g)
a = np.asarray(Image.fromarray(np.where(bgm, 0, 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(0.8)))
rgba = np.dstack([np.clip(im, 0, 255).astype(np.uint8), a])
H, W = a.shape
for i, (y, x) in enumerate([(0, 0), (0, 1), (1, 0), (1, 1)], 1):
    p = Image.fromarray(rgba[y * H // 2:(y + 1) * H // 2, x * W // 2:(x + 1) * W // 2], "RGBA")
    p = p.crop(p.getchannel("A").point(lambda v: 255 if v > 20 else 0).getbbox())
    p.save(f"{sys.argv[2]}_{i}.webp", quality=90); print(f"{sys.argv[2]}_{i}.webp", p.size)
