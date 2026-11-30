# Opción B de la fusión: tarjeta grande del carro (mph grandes + clima chico arriba a la derecha) y mapa en vivo alto a la derecha.
import os, sys, json
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import render_v4 as r, render_fusion as f
r.LIVE = True
OUT = f.OUT
CW, CH, CARW = 640, 512, 590
MX, MW = 660, 397

def home(t, mph='35'):
    sr, ct = r.showroom(t, CW, CH, CARW)
    ox = (CW - CARW) / 2
    m = r.map_card(t).replace('<div class="card map">', f'<div class="card map" style="left:{MX}px;width:{MW}px;height:512px">', 1)
    m = m.replace(r.livesvg(t, 286, 512), r.livesvg(t, MW, 512))
    sunsvg = r.sun(30, 30).split('>', 1)[1].rsplit('</svg>', 1)[0]
    page, _ = f.home(t, mph)
    head = page.split('<div class="card" id="carp"')[0]
    return head + f'''<div class="card" id="carp" style="left:10px;top:78px;width:{CW}px;height:{CH}px">{sr}
 <img style="position:absolute;left:{ox:.1f}px;top:{ct:.1f}px;width:{CARW}px" src="data:image/png;base64,{r.car}">
 {r.lights_img(t, f"left:{ox:.1f}px;top:{ct:.1f}px;width:{CARW}px")}
 <div style="position:absolute;left:28px;top:20px;display:flex;align-items:baseline;gap:8px">
   <span style="font-size:76px;font-weight:200;letter-spacing:-2px;line-height:1">{mph}</span><span style="font-size:20px;font-weight:400;color:{t["sub"]}">mph</span></div>
 <div style="position:absolute;left:30px;top:104px;font-size:12px;font-weight:600;color:{t["sub"]}">GPS <i style="display:inline-block;width:7px;height:7px;border-radius:50%;background:#34C759;margin-left:3px"></i></div>
 <div style="position:absolute;right:18px;top:18px;background:{t["glass"]};border-radius:16px;padding:10px 14px 10px 10px;display:flex;align-items:center;gap:10px">
   <svg width="40" height="40" viewBox="0 0 60 60">{sunsvg}</svg>
   <div><div style="font-size:28px;font-weight:300;line-height:1">72°</div><div style="font-size:11px;font-weight:500;color:{t["sub"]};margin-top:3px">Irvine · Despejado</div></div>
   <div style="font-size:11px;color:{t["faint"]};font-weight:500;margin-left:6px;line-height:1.5">Máx 76°<br>Mín 58°</div></div>
 <div style="position:absolute;left:0;right:0;bottom:26px;text-align:center;font-size:12px;font-weight:600;letter-spacing:3px;color:{t["faint"]}">PRIUS</div></div>
{m}
</body></html>''', (10 + ox, 78 + ct)

if __name__ == '__main__':
    from playwright.sync_api import sync_playwright
    with sync_playwright() as p:
        b = p.chromium.launch(executable_path='/usr/bin/google-chrome')
        for name in ('dia', 'noche'):
            html, xy = home(r.TH[name])
            pg = b.new_page(viewport={'width': 1920, 'height': 1080}, device_scale_factor=1)
            pg.set_content(html); pg.wait_for_timeout(500); pg.screenshot(path=f'{OUT}/fusion_B_{name}.png'); pg.close()
        b.close()
    print('ok', xy)
