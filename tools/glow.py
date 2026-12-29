"""Halo suave de la marca (res/drawable-nodpi/rover_glow.webp): cubre 0.9 x 1.3 veces el alto de la marca."""
import re, sys, numpy as np
from PIL import Image, ImageDraw
from scipy.ndimage import gaussian_filter
src = open('app/src/main/java/com/junkfood/seal/ui/rover/RoverMark.kt').read()
H = 600; W = int(H * .9 / 1.3); k = H / 1.3
im = Image.new('L', (W, H)); d = ImageDraw.Draw(im)
for m in re.findall(r'floatArrayOf\(([^)]*)\)', src):
    v = [float(x.strip().rstrip('f')) for x in m.split(',') if x.strip()]
    d.polygon([(W / 2 + v[i] * k, H / 2 + v[i + 1] * k) for i in range(0, len(v), 2)], fill=255)
a = np.asarray(im) / 255.
g = sum(w * np.clip(gaussian_filter(a, s * k) * m, 0, 1) for s, w, m in ((.006, .30, 1.3), (.016, .34, 1.7), (.036, .36, 2.4)))
y, x = np.mgrid[0:H, 0:W]; edge = np.minimum(np.minimum(x, W - 1 - x), np.minimum(y, H - 1 - y)) / 24.
g = np.clip(g, 0, 1) * np.clip(edge, 0, 1)
out = np.zeros((H, W, 4), 'uint8') + 255; out[..., 3] = g * 255
Image.fromarray(out).save('app/src/main/res/drawable-nodpi/rover_glow.webp', quality=90, method=6)
