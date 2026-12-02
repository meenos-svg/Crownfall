"""Cut a 5-in-a-row green-screen sheet into 5 equal slots:  row5.py sheet.jpg out_prefix  ->  out_prefix_1..5.webp
(things split in two, like a pair of boots, stay together in their slot)."""
import sys, numpy as np
from PIL import Image, ImageFilter
from scipy import ndimage
im = Image.open(sys.argv[1]).convert("RGB"); W, H = im.size
a = np.asarray(im).astype(np.float32)
r, g, b = a[..., 0], a[..., 1], a[..., 2]
gs = g - np.maximum(r, b)
alpha = 1 - np.clip((gs - 25) / 60, 0, 1)
alpha = np.where(alpha < 0.97, alpha * (1 - np.clip((gs + 5) / 30, 0, 1)), alpha)
a[..., 1] = np.where(alpha < 0.97, np.minimum(g, np.maximum(r, b) * 1.02), g)
al = np.asarray(Image.fromarray((alpha * 255).astype(np.uint8)).filter(ImageFilter.MinFilter(3)).filter(ImageFilter.GaussianBlur(0.8)))
rgba = np.dstack([np.clip(a, 0, 255).astype(np.uint8), al])
for i in range(5):
    p = rgba[:, i * W // 5:(i + 1) * W // 5].copy(); sm = p[..., 3] > 40
    lb, n = ndimage.label(ndimage.binary_dilation(sm, iterations=4)); sz = ndimage.sum(sm, lb, range(1, n + 1))
    p[..., 3] = np.where(np.isin(lb, [k + 1 for k in range(n) if sz[k] >= sm.sum() * 0.01]), p[..., 3], 0)
    part = Image.fromarray(p, "RGBA"); part = part.crop(part.getchannel("A").point(lambda v: 255 if v > 20 else 0).getbbox())
    part.save(f"{sys.argv[2]}_{i + 1}.webp", quality=90); print(sys.argv[2], i + 1, part.size)
