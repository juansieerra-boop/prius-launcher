# Video de la fusión: los rines de la v3 (rim.py) girando sobre el render, igual que en la app (CarPhotoView.drawRims):
# rin en elipse (rx, ry), inclinación 6°, giro = -mph*7 °/s, estela de 2 copias suaves.
import json, math, sys, os, numpy as np, cv2
from PIL import Image
exec(open(os.path.join(os.path.dirname(__file__), '..', 'scripts', 'rim.py')).read())
OUT = '/home/claude/fus/out'
P = json.load(open(f'{OUT}/pos.json'))
name = sys.argv[1]; MPH = 35; FPS = 30; SEC = 4
bg = Image.open(f'{OUT}/fusion_{name}.png').convert('RGBA')
x0, y0 = [v * P['zoom'] for v in P['pos'][name]]
s = P['carw'] * P['zoom'] / 909
RIMS = [(444, 364, 41, 61, 6), (844, 275, 24, 46, 6)]   # medidas del dibujo 909x454 (design/README.md)
trail = min(8, MPH * 0.2)
for f in range(FPS * SEC):
    ang = -(f / FPS) * MPH * 7
    fr = bg.copy()
    layers = []
    # la estela: 2 copias atrás con poca opacidad, luego el rin principal
    img = rim(ang, blur=-6.0)   # estela hacia atrás, igual que la v3 (floor2.py)
    rgba = np.clip(img, 0, 255).astype(np.uint8)
    rim_im = Image.fromarray(rgba[..., [2, 1, 0, 3]], 'RGBA')   # rim.py dibuja en BGR (cv2)
    for cx, cy, rx, ry, tilt in RIMS:
        w, h = max(2, round(2 * rx * s)), max(2, round(2 * ry * s))
        r = rim_im.resize((w, h), Image.LANCZOS).rotate(-tilt, resample=Image.BICUBIC, expand=True)
        px, py = x0 + cx * s, y0 + cy * s
        fr.alpha_composite(r, (round(px - r.width / 2), round(py - r.height / 2)))
    fr.convert('RGB').save(f'{OUT}/frames/{name}_{f:03d}.png')
print('ok')
