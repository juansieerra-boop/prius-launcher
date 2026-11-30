# Modo Sport rediseñado con la misma configuración de la fusión (A o B): barra de música arriba, tarjeta del carro con mph grandes,
# mapa en vivo y clima — todo en estilo HUD de la v3 (negro, verde, letra mono, esquinas). Debajo del carro, la carretera HUD
# de la v3 (floor2.py, mismas medidas) y los rines de la v3 (rim.py) girando.
import os, sys, math, base64, json, numpy as np, cv2
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import render_v4 as r
OUT = '/home/claude/fus/out'
G = '#5CFF6C'; GD = '#2E7A36'; GF = '#173D1B'; BG = '#000000'
MONO = "'DejaVu Sans Mono',monospace"
CW, CH, CARW = 640, 512, 590
MX, MW = 660, 397

def brk(x, y, w, h, l=16, c=G, sw=2):
    """Esquinas HUD (solo las 4 esquinas, como la v3)."""
    p = f'M{x},{y+l}V{y}H{x+l} M{x+w-l},{y}H{x+w}V{y+l} M{x+w},{y+h-l}V{y+h}H{x+w-l} M{x+l},{y+h}H{x}V{y+h-l}'
    return f'<svg style="position:absolute;left:0;top:0;overflow:visible" width="1" height="1"><path d="{p}" stroke="{c}" stroke-width="{sw}" fill="none"/></svg>'

def mapsvg(w, h):
    cx, cy = w / 2, h * .72; S = 74
    g = [f'<svg width="{w}" height="{h}" viewBox="0 0 {w} {h}" xmlns="http://www.w3.org/2000/svg"><rect width="{w}" height="{h}" fill="#000"/>']
    for i in range(-8, 10):
        x = cx + i * S; y = cy + i * S
        g.append(f'<line x1="{x}" y1="-10" x2="{x}" y2="{h+10}" stroke="{GF}" stroke-width="6"/>')
        g.append(f'<line x1="-10" y1="{y}" x2="{w+10}" y2="{y}" stroke="{GF}" stroke-width="6"/>')
    g.append(f'<line x1="{cx}" y1="-10" x2="{cx}" y2="{h+10}" stroke="{GD}" stroke-width="11"/>')
    g.append(f'<text x="{cx+5}" y="{cy-120}" font-size="11" fill="{G}" font-family="DejaVu Sans Mono" font-weight="700" transform="rotate(-90 {cx+5} {cy-120})">JAMBOREE RD</text>')
    g.append(f'<text x="{w*.62}" y="{cy-74-12}" font-size="10" fill="{GD}" font-family="DejaVu Sans Mono" font-weight="700">BARRANCA PKWY</text>')
    g.append(f'<circle cx="{cx}" cy="{cy}" r="36" fill="{G}" fill-opacity=".10"/>')
    g.append(f'<path d="M{cx},{cy-19} L{cx+14},{cy+14} L{cx},{cy+7} L{cx-14},{cy+14} Z" fill="{G}"/></svg>')
    return base64.b64encode(''.join(g).encode()).decode()

def page(opt, mph='35'):
    mh = 300 if opt == 'A' else 512
    note = ''.join(f'<i style="display:inline-block;width:6px;height:6px;border-radius:50%;background:{G};margin:0 10px 1px 5px"></i>' if k else '' for k in [0])
    hours = [('4 PM', '73°'), ('5 PM', '71°'), ('6 PM', '68°'), ('7 PM', '65°')]
    hrs = ''.join(f'<div style="text-align:center;flex:1"><div style="font-size:10px;color:{GD}">{h}</div><div style="font-size:15px;color:{G};margin:3px 0">☀</div><div style="font-size:13px;font-weight:700">{v}</div></div>' for h, v in hours)
    if opt == 'A':
        right = f'''{brk(MX, 388, MW, 202)}<div style="position:absolute;left:{MX}px;top:388px;width:{MW}px;height:202px">
  <div style="position:absolute;left:18px;top:16px;font-size:12px;font-weight:700;letter-spacing:1px;color:{GD}">CLIMA · IRVINE</div>
  <div style="position:absolute;left:16px;top:38px;font-size:46px;font-weight:700">72°F</div>
  <div style="position:absolute;left:170px;top:50px;font-size:14px;font-weight:700">DESPEJADO<div style="color:{GD};font-size:11px;margin-top:4px">MÁX 76° · MÍN 58°</div></div>
  <div style="position:absolute;right:18px;top:40px;font-size:40px;color:{G}">☀</div>
  <div style="position:absolute;left:18px;right:18px;top:110px;height:1px;background:{GF}"></div>
  <div style="position:absolute;left:12px;right:12px;top:122px;display:flex">{hrs}</div></div>'''
        wx_chip = ''
    else:
        right = ''
        wx_chip = f'''<div style="position:absolute;right:22px;top:22px;text-align:right;font-size:13px;font-weight:700">72°F ☀ DESPEJADO
  <div style="color:{GD};font-size:11px;margin-top:4px">IRVINE · MÁX 76° · MÍN 58°</div></div>'''
    return f'''<html><head><meta charset="utf-8"><style>html{{zoom:1.8}}*{{margin:0;padding:0;box-sizing:border-box}}
body{{width:1067px;height:600px;background:{BG};font-family:{MONO};color:{G};overflow:hidden;position:relative}}</style></head><body>
{brk(10, 10, 1047, 58)}
<div style="position:absolute;left:10px;top:10px;width:1047px;height:58px">
 <div style="position:absolute;left:18px;top:19px">{r.ICON["apps"]}</div>
 <div style="position:absolute;left:44px;top:14px;width:1px;height:30px;background:{GF}"></div>
 <div style="position:absolute;left:58px;top:9px;width:40px;height:40px;border-radius:6px;background:#0E2A12;display:flex;align-items:center;justify-content:center;font-size:20px">♪</div>
 <div style="position:absolute;left:110px;top:12px;font-size:15px;font-weight:700">Chillin’</div>
 <div style="position:absolute;left:110px;top:33px;font-size:11px;color:{GD};font-weight:700">SPOTIFY · LOFI BEATS</div>
 <div style="position:absolute;left:453px;top:17px;display:flex;gap:38px;align-items:center">{r.ICON["prev"]}{r.ICON["play"]}{r.ICON["next"]}</div>
 <div style="position:absolute;left:611px;top:28px;width:290px;height:3px;background:{GF}"><b style="display:block;width:40%;height:3px;background:{G};box-shadow:0 0 6px {G}"></b></div>
 <div style="position:absolute;left:611px;top:36px;width:290px;display:flex;justify-content:space-between;font-size:10px;color:{GD}"><span>1:12</span><span>-1:48</span></div>
 <div style="position:absolute;left:927px;top:13px;width:32px;height:32px;display:flex;align-items:center;justify-content:center">{r.theme_toggle(r.TH["noche"]).split(">",1)[1].rsplit("</div>",1)[0]}</div>
 <div style="position:absolute;right:16px;top:10px;text-align:right"><b style="display:block;font-size:18px">10:30</b><small style="font-size:9px;color:{GD};font-weight:700">GPS<i style="display:inline-block;width:5px;height:5px;border-radius:50%;background:{G};margin:0 6px 1px 4px"></i>WIFI<i style="display:inline-block;width:5px;height:5px;border-radius:50%;background:{G};margin:0 0 1px 4px"></i></small></div></div>
<div id="carp" style="position:absolute;left:10px;top:78px;width:{CW}px;height:{CH}px">
 <div style="position:absolute;left:22px;top:14px;font-size:84px;font-weight:700;line-height:1;text-shadow:0 0 18px rgba(92,255,108,.35)">{mph}</div>
 <div style="position:absolute;left:26px;top:104px;font-size:14px;font-weight:700;letter-spacing:3px">MPH</div>
 {wx_chip}
 <div style="position:absolute;left:26px;bottom:20px;font-size:12px;font-weight:700;letter-spacing:1px">12.4 MI · 0:24 · MÁX 68</div>
 <div style="position:absolute;right:24px;bottom:20px;font-size:12px;font-weight:700;letter-spacing:3px;color:{GD}">PRIUS</div></div>
{brk(MX, 78, MW, mh)}
<div style="position:absolute;left:{MX}px;top:78px;width:{MW}px;height:{mh}px;overflow:hidden"><img style="position:absolute;inset:0" src="data:image/svg+xml;base64,{mapsvg(MW, mh)}">
 <div style="position:absolute;left:14px;top:14px;font-size:13px;font-weight:700;background:rgba(0,0,0,.75);padding:4px 6px">▲ JAMBOREE RD <span style="color:{GD}">· NE</span></div></div>
{right}
</body></html>'''

# ---------- carro, carretera HUD y rines (pixeles 1920x1080) ----------
Z = 1.8
car0 = cv2.imread(os.path.join(os.path.dirname(__file__), '..', 'assets', 'carro_plateado_polarizado_limpio.png'), cv2.IMREAD_UNCHANGED).astype(np.float32)
lux0 = cv2.imread(os.path.join(os.path.dirname(__file__), '..', 'assets', 'luces_encendidas.png'), cv2.IMREAD_UNCHANGED).astype(np.float32)
cw = int(round(CARW * Z)); sc = cw / 909
car = cv2.resize(car0, (cw, int(round(454 * sc))), interpolation=cv2.INTER_AREA)
lux = cv2.resize(lux0, (cw, int(round(454 * sc))), interpolation=cv2.INTER_AREA)
Hc, Wc = car.shape[:2]
ox = int(round((10 + (CW - CARW) / 2) * Z)); oy = int(round(340))   # mismo lugar que la fusión (top 188.85 lógicos)
A = np.array([323, -86.]); A /= np.linalg.norm(A); B = np.array([365, 57.]); B /= np.linalg.norm(B)
P0 = np.array([ox + 440 * sc, oy + 446 * sc]); k = sc / 0.8086
grid = (40, 90, 30); hud = (108, 255, 92)   # BGR, colores de la v3 Sport
def panel_mask(H, W):
    m = np.zeros((H, W), np.float32); x0, y0 = int(10 * Z), int(78 * Z); x1, y1 = int((10 + CW) * Z), int((78 + CH) * Z)
    m[y0:y1, x0:x1] = 1; return m
def L(img, p, d, col, w, a0=-1500, a1=1500):
    cv2.line(img, tuple((p + d * a0).astype(int)), tuple((p + d * a1).astype(int)), col, w, cv2.LINE_AA)
exec(open(os.path.join(os.path.dirname(__file__), '..', 'scripts', 'rim.py')).read().rsplit('np.save', 1)[0])
RIMS = [(444 * sc, 364 * sc, 41 * sc, 61 * sc, 6), (844 * sc, 275 * sc, 24 * sc, 46 * sc, 6)]

def frames(bgimg, n, prefix, mph=35):
    H, W = bgimg.shape[:2]
    panel = panel_mask(H, W)
    fade = np.zeros((H, W), np.float32); cv2.ellipse(fade, (int(P0[0] + 110 * k), int(P0[1] - 55 * k)), (int(390 * k), int(150 * k)), -8, 0, 360, 1, -1)
    fade = cv2.GaussianBlur(fade, (0, 0), 60); fade = fade / fade.max() * panel
    yy, xx = np.mgrid[0:H, 0:W]
    fade *= np.clip((1000 - yy) / 110.0, 0, 1)   # la carretera se apaga antes de los textos de abajo
    beam = np.zeros((H, W), np.float32); Pf = np.array([ox + 230 * sc, oy + 430 * sc])
    pts = np.array([Pf - 30 * k * B, Pf + 60 * k * B, Pf + 90 * k * B - 420 * k * A, Pf - 120 * k * B - 420 * k * A], np.int32)
    cv2.fillConvexPoly(beam, pts, 1.0); beam = cv2.GaussianBlur(beam, (0, 0), 40 * k) * panel * np.clip((xx - 18) / 260.0, 0, 1)   # sin borde duro a la orilla de la tarjeta
    LCOL = np.array((225, 240, 255), np.float32)
    sp = 6.0 * k
    for i in range(n):
        off = (i * sp) % (40 * k); fl = np.zeros((H, W, 3), np.float32)
        for j in range(-30, 31): L(fl, P0 + j * 40 * k * B, A, grid, 1)
        for j in range(-40, 41): L(fl, P0 + (j * 40 * k + off) * A, B, grid, 1)
        for lat in (60, -350): L(fl, P0 + lat * k * B, A, hud, 4)
        ds = (i * sp * 1.6) % (120 * k)
        for j in range(-12, 13):
            L(fl, P0 + 190 * k * B + (j * 120 * k + ds) * A, A, hud, 5, 0, 55 * k); L(fl, P0 - 560 * k * B + (j * 120 * k + ds) * A, A, hud, 5, 0, 55 * k)
        for j in range(-3, 4):
            c = P0 + 330 * k * B + (j * 260 * k + ds * 2.0) * A; tip = c - 38 * k * A; l = c + 20 * k * A - 26 * k * B; rr = c + 20 * k * A + 26 * k * B
            cv2.fillPoly(fl, [np.array([tip, l, c, rr], np.int32)], hud, cv2.LINE_AA)
        glow = cv2.GaussianBlur(fl, (0, 0), 6)
        f = bgimg + (fl + glow * 1.4) * fade[..., None] * 0.9 + beam[..., None] * LCOL * 0.22
        roi = f[oy:oy + Hc, ox:ox + Wc]; a = car[..., 3:] / 255; roi[:] = roi * (1 - a) + car[..., :3] * a
        rg = rim(-i * mph * 7 / 30, -6.0)   # 30 cuadros/s, mismo giro que la app (mph*7 °/s), estela hacia atrás
        for cx, cy, rx, ry, t in RIMS:
            th = np.radians(t); c_, s_ = np.cos(th), np.sin(th)
            M = np.array([[1, 0, cx], [0, 1, cy], [0, 0, 1]]) @ np.array([[c_, -s_, 0], [s_, c_, 0], [0, 0, 1]]) @ np.diag([rx / R, ry / R, 1]) @ np.array([[1, 0, -R], [0, 1, -R], [0, 0, 1]])
            w = cv2.warpAffine(rg, M[:2], (Wc, Hc), flags=cv2.INTER_AREA); aw = w[..., 3:] / 255; roi[:] = roi * (1 - aw) + w[..., :3] * aw
        roi += (lux[..., :3] * (lux[..., 3:] / 255) if lux.shape[2] == 4 else lux[..., :3])   # luces encendidas (suma de luz, como plus-lighter)
        cv2.imwrite(f'{prefix}_{i:03d}.png', np.clip(f, 0, 255).astype(np.uint8))

if __name__ == '__main__':
    from playwright.sync_api import sync_playwright
    os.makedirs(f'{OUT}/sport', exist_ok=True)
    with sync_playwright() as p:
        b = p.chromium.launch(executable_path='/usr/bin/google-chrome')
        for opt in ('A', 'B'):
            pg = b.new_page(viewport={'width': 1920, 'height': 1080}, device_scale_factor=1)
            pg.set_content(page(opt)); pg.wait_for_timeout(500); pg.screenshot(path=f'{OUT}/sport/bg_{opt}.png'); pg.close()
        b.close()
    for opt in ('A', 'B'):
        bgi = cv2.imread(f'{OUT}/sport/bg_{opt}.png').astype(np.float32)
        n = 120 if opt == 'A' else 1
        frames(bgi, n, f'{OUT}/sport/{opt}')
    print('ok')
