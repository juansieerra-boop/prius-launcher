# Render fusión v3 + v4.2: base v3 (tarjeta grande del carro con mph grandes), barra de música arriba,
# mapa en vivo y clima a la derecha (v4.2), menú de apps y Ajustes (botones de la barra), rines que giran (v3).
import os, sys, base64
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import render_v4 as r
r.LIVE = True
OUT = '/home/claude/fus/out'
CW, CH = 640, 512          # tarjeta del carro (px lógicos, zoom 1.8 → 1920x1080)
CARW = 590                 # ancho del carro en la tarjeta
MX, MW = 660, 397          # mapa / clima a la derecha

def home(t, mph='35'):
    sr, ct = r.showroom(t, CW, CH, CARW)
    ox = (CW - CARW) / 2
    hours = [('4 PM', '73°'), ('5 PM', '71°'), ('6 PM', '68°'), ('7 PM', '65°')]
    hrs = ''.join(f'<div style="text-align:center;flex:1"><div style="font-size:10px;color:{t["faint"]};font-weight:500">{h}</div><div style="width:9px;height:9px;border-radius:50%;background:#FFD84A;margin:6px auto"></div><div style="font-size:12px;font-weight:600">{v}</div></div>' for h, v in hours)
    m = r.map_card(t).replace('<div class="card map">', f'<div class="card map" style="left:{MX}px;width:{MW}px;height:300px">', 1)
    m = m.replace(r.livesvg(t, 286, 512), r.livesvg(t, MW, 300))
    return f'''<html><head><meta charset="utf-8"><style>{r.css(t)}</style></head><body>
<div class="card bar"><span class="apps">{r.ICON["apps"]}</span><span class="sep"></span><div class="art"></div>
 <div class="ti">Chillin’</div><div class="ar">Spotify · Lofi Beats</div>
 <div class="ctl">{r.ICON["prev"]}{r.ICON["play"]}{r.ICON["next"]}</div>
 <div class="pr"><b></b></div><div class="tm"><span>1:12</span><span>-1:48</span></div>
 {r.theme_toggle(t)}<div class="st"><b>10:30</b><small>WI-FI · GPS<i></i></small></div></div>
<div class="card" id="carp" style="left:10px;top:78px;width:{CW}px;height:{CH}px">{sr}
 <img id="car" style="position:absolute;left:{ox:.1f}px;top:{ct:.1f}px;width:{CARW}px" src="data:image/png;base64,{r.car}">
 {r.lights_img(t, f"left:{ox:.1f}px;top:{ct:.1f}px;width:{CARW}px")}
 <div style="position:absolute;left:28px;top:20px;display:flex;align-items:baseline;gap:8px">
   <span style="font-size:76px;font-weight:200;letter-spacing:-2px;line-height:1">{mph}</span><span style="font-size:20px;font-weight:400;color:{t["sub"]}">mph</span></div>
 <div style="position:absolute;right:22px;top:24px;font-size:12px;font-weight:600;color:{t["sub"]}">GPS <i style="display:inline-block;width:7px;height:7px;border-radius:50%;background:#34C759;margin-left:3px"></i></div>
 <div style="position:absolute;left:0;right:0;bottom:26px;text-align:center;font-size:12px;font-weight:600;letter-spacing:3px;color:{t["faint"]}">PRIUS</div></div>
{m}
<div class="card" style="left:{MX}px;top:388px;width:{MW}px;height:202px"><div class="hd"><span>Clima</span><span style="color:{t["faint"]};font-weight:500;font-size:12px">Irvine</span></div>
 <div style="position:absolute;left:18px;top:42px;font-size:46px;font-weight:300">72°</div>
 <div style="position:absolute;left:122px;top:54px;font-size:14px;font-weight:600">Despejado<div style="color:{t["faint"]};font-weight:500;font-size:12px;margin-top:3px">Máx 76° · Mín 58°</div></div>
 <svg width="60" height="60" style="position:absolute;right:16px;top:38px">{r.sun(30,30).split('>',1)[1].rsplit('</svg>',1)[0]}</svg>
 <div style="position:absolute;left:18px;right:18px;top:112px;height:1px;background:{t["line"]}"></div>
 <div style="position:absolute;left:12px;right:12px;top:124px;display:flex">{hrs}</div></div>
</body></html>''', (10 + ox, 78 + ct)

if __name__ == '__main__':
    from playwright.sync_api import sync_playwright
    import json
    pos = {}
    with sync_playwright() as p:
        b = p.chromium.launch(executable_path='/usr/bin/google-chrome')
        for name in ('dia', 'noche'):
            html, xy = home(r.TH[name]); pos[name] = xy
            pg = b.new_page(viewport={'width': 1920, 'height': 1080}, device_scale_factor=1)
            pg.set_content(html); pg.wait_for_timeout(500); pg.screenshot(path=f'{OUT}/fusion_{name}.png'); pg.close()
        b.close()
    json.dump(dict(pos=pos, carw=CARW, zoom=1.8), open(f'{OUT}/pos.json', 'w'))
    print('ok', pos)
