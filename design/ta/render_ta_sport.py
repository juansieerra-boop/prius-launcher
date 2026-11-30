# Sport del rediseño Tesla + Apple: el fondo de render_ta (sin carro) + carretera HUD de la v3 en verde Apple, carro, faros y rines girando.
import os, sys, cv2, numpy as np
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import render_fusion_sport as fs
fs.grid = (34, 62, 24); fs.hud = (88, 209, 48)   # BGR: cuadrícula tenue y verde Apple #30D158
O = '/home/claude/fus/out/ta'
for opt, n in (('A', 120), ('B', 1)):
    os.makedirs(f'{O}/sport_{opt}', exist_ok=True)
    fs.frames(cv2.imread(f'{O}/bg_ta_sport_{opt}.png').astype(np.float32), n, f'{O}/sport_{opt}/f')
print('ok')
