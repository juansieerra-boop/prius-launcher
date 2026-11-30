# Rediseño "Tesla + Apple" con la misma configuración de la fusión (A y B): barra de música arriba, carro grande con mph,
# mapa en vivo y clima a la derecha. Día, noche y Sport. Solo datos reales (GPS, hora, música, mapa, clima): nada inventado.
import os, sys, math, base64
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import render_v4 as r
OUT = '/home/claude/fus/out/ta'; os.makedirs(OUT, exist_ok=True)
CW, CH, CARW, CT = 640, 512, 590, 110.85     # misma tarjeta/carro que la fusión → mismas medidas de rines
MX, MW = 660, 397
SC = CARW / 909

T = {
 'dia':   dict(night=False, sport=False, bg='radial-gradient(120% 90% at 30% 55%,#FFFFFF 0%,#F1F2F4 45%,#E4E6EA 100%)', tx='#111214', sub='#6E737B', faint='#A3A8B0',
              glass='rgba(255,255,255,.72)', gb='rgba(255,255,255,.9)', line='rgba(0,0,0,.08)', acc='#0A84FF', floor='#D9DCE0',
              land='#F3F1EC', block='#E9E6DF', road='#FFFFFF', casing='#DCD8D0', label='#8A8F96', park='#DDEBD5', water='#CFE3F5'),
 'noche': dict(night=True, sport=False, bg='radial-gradient(110% 85% at 30% 58%,#1A1C20 0%,#0B0C0E 50%,#000 100%)', tx='#F5F5F7', sub='#8E939B', faint='#5D6168',
              glass='rgba(28,29,33,.66)', gb='rgba(255,255,255,.07)', line='rgba(255,255,255,.08)', acc='#0A84FF', floor='#000',
              land='#1B1D21', block='#23262B', road='#3A3E46', casing='#2B2E34', label='#80858D', park='#1C2A20', water='#15263A'),
 'sport': dict(night=True, sport=True, bg='radial-gradient(110% 85% at 30% 60%,#0B130D 0%,#030504 55%,#000 100%)', tx='#F5F5F7', sub='#7C8B80', faint='#4F5A52',
              glass='rgba(12,18,14,.72)', gb='rgba(48,209,88,.18)', line='rgba(48,209,88,.14)', acc='#30D158', floor='#000',
              land='#060907', block='#0C130E', road='#1A3321', casing='#0F1D13', label='#4E7A59', park='#0A140C', water='#07121A'),
}

def icon_sun(sz, col='#FFD60A'):
    rays = ''.join(f'<line x1="{12+7.5*math.cos(math.radians(a)):.2f}" y1="{12+7.5*math.sin(math.radians(a)):.2f}" x2="{12+10*math.cos(math.radians(a)):.2f}" y2="{12+10*math.sin(math.radians(a)):.2f}"/>' for a in range(0, 360, 45))
    return f'<svg width="{sz}" height="{sz}" viewBox="0 0 24 24"><circle cx="12" cy="12" r="4.6" fill="{col}"/><g stroke="{col}" stroke-width="1.8" stroke-linecap="round">{rays}</g></svg>'

def mapsvg(t, w, h):
    """Mapa en vivo estilo Apple Maps (rumbo arriba): manzanas, un parque, calles con borde y la avenida principal."""
    cx, cy = w / 2, h * .70; S = 78
    g = [f'<svg width="{w}" height="{h}" viewBox="0 0 {w} {h}" xmlns="http://www.w3.org/2000/svg"><rect width="{w}" height="{h}" fill="{t["land"]}"/>']
    for i in range(-6, 7):
        for j in range(-8, 6):
            x = cx + i * S + 8; y = cy + j * S + 8
            fill = t['park'] if (i, j) in ((1, -3), (2, -3), (1, -2)) else t['block']
            g.append(f'<rect x="{x}" y="{y}" width="{S-16}" height="{S-16}" rx="6" fill="{fill}"/>')
    for i in range(-6, 8):
        x = cx + i * S; y = cy + i * S
        g.append(f'<line x1="{x}" y1="-10" x2="{x}" y2="{h+10}" stroke="{t["casing"]}" stroke-width="10"/><line x1="{x}" y1="-10" x2="{x}" y2="{h+10}" stroke="{t["road"]}" stroke-width="7"/>')
        g.append(f'<line x1="-10" y1="{y}" x2="{w+10}" y2="{y}" stroke="{t["casing"]}" stroke-width="10"/><line x1="-10" y1="{y}" x2="{w+10}" y2="{y}" stroke="{t["road"]}" stroke-width="7"/>')
    g.append(f'<line x1="{cx}" y1="-10" x2="{cx}" y2="{h+10}" stroke="{t["casing"]}" stroke-width="19"/><line x1="{cx}" y1="-10" x2="{cx}" y2="{h+10}" stroke="{t["road"]}" stroke-width="14"/>')
    g.append(f'<text x="{cx+5}" y="{cy-62}" font-size="10.5" fill="{t["label"]}" font-family="Inter" font-weight="600" transform="rotate(-90 {cx+5} {cy-62})" letter-spacing=".3">Jamboree Rd</text>')
    g.append(f'<text x="{cx+S+12}" y="{cy-S-12}" font-size="10" fill="{t["label"]}" font-family="Inter" font-weight="500">Barranca Pkwy</text>')
    a = t['acc']
    g.append(f'<circle cx="{cx}" cy="{cy}" r="40" fill="{a}" fill-opacity=".13"/><circle cx="{cx}" cy="{cy}" r="17" fill="#fff"/><circle cx="{cx}" cy="{cy}" r="13.5" fill="{a}"/>')
    g.append(f'<path d="M{cx},{cy-8} L{cx+6.5},{cy+7} L{cx},{cy+4} L{cx-6.5},{cy+7} Z" fill="#fff"/></svg>')
    return base64.b64encode(''.join(g).encode()).decode()

def stage(t):
    """Carro sobre el piso: sombra de contacto (huella de las 4 llantas), brillo del piso y faros si es de noche."""
    ox = (CW - CARW) / 2
    if t['sport']:   # en Sport el carro, la carretera y los rines se componen cuadro por cuadro (render_ta_sport)
        return ''
    floor = (f'<svg width="{CW}" height="{CH}" style="position:absolute;left:0;top:0"><defs>'
             f'<radialGradient id="fl" cx=".5" cy=".5" r=".5"><stop offset="0" stop-color="{"#FFFFFF" if not t["night"] else "#2A2D33"}" stop-opacity="{.9 if not t["night"] else .55}"/><stop offset="1" stop-opacity="0" stop-color="#000"/></radialGradient></defs>'
             f'<ellipse cx="{CW/2}" cy="{CT+410*SC:.1f}" rx="{CARW*.5:.1f}" ry="64" fill="url(#fl)"/>{r.shadow_svg(ox, CT, SC, t["night"])}</svg>')
    lights = (f'<img style="position:absolute;left:{ox}px;top:{CT}px;width:{CARW}px;mix-blend-mode:plus-lighter" src="data:image/png;base64,{r.lights}">' if t['night'] else '')
    return floor + f'<img style="position:absolute;left:{ox}px;top:{CT}px;width:{CARW}px" src="data:image/png;base64,{r.car}">' + lights

def css(t):
    return f'''html{{zoom:1.8}}*{{margin:0;padding:0;box-sizing:border-box}}
body{{width:1067px;height:600px;background:{t["bg"]};font-family:Inter,sans-serif;color:{t["tx"]};overflow:hidden;position:relative;font-feature-settings:"tnum" 1,"cv11" 1;-webkit-font-smoothing:antialiased}}
.g{{position:absolute;background:{t["glass"]};backdrop-filter:blur(30px) saturate(1.6);border:1px solid {t["gb"]};box-shadow:0 10px 30px rgba(0,0,0,{.10 if not t["night"] else .45})}}
.cap{{left:10px;top:10px;width:1047px;height:58px;border-radius:29px}}
.c{{display:flex;align-items:center;justify-content:center}}
.k{{font-size:10px;font-weight:600;letter-spacing:.6px;text-transform:uppercase;color:{t["sub"]}}}'''

def page(mode, opt):
    t = T[mode]; a = t['acc']
    mh = 300 if opt == 'A' else 512
    hrs = ''.join(f'<div style="flex:1;text-align:center"><div style="font-size:10px;font-weight:500;color:{t["sub"]}">{h}</div><div class="c" style="height:22px">{icon_sun(15)}</div><div style="font-size:13px;font-weight:600">{v}</div></div>'
                  for h, v in [('Ahora', '72°'), ('5 PM', '71°'), ('6 PM', '68°'), ('7 PM', '65°')])
    wxA = f'''<div class="g" style="left:{MX}px;top:388px;width:{MW}px;height:202px;border-radius:26px">
  <div style="position:absolute;left:20px;top:18px" class="k">Irvine</div>
  <div style="position:absolute;left:18px;top:34px;font-size:54px;font-weight:200;letter-spacing:-2px">72°</div>
  <div style="position:absolute;left:128px;top:48px"><div style="font-size:15px;font-weight:600">Despejado</div><div style="font-size:12px;color:{t["sub"]};margin-top:3px">Máx 76°  ·  Mín 58°</div></div>
  <div style="position:absolute;right:20px;top:36px">{icon_sun(48)}</div>
  <div style="position:absolute;left:20px;right:20px;top:112px;height:1px;background:{t["line"]}"></div>
  <div style="position:absolute;left:14px;right:14px;top:124px;display:flex">{hrs}</div></div>''' if opt == 'A' else ''
    wxB = f'''<div class="g" style="right:{1067-650+18}px;top:96px;border-radius:20px;padding:10px 16px 10px 12px;display:flex;align-items:center;gap:10px">
  {icon_sun(30)}<div><div style="font-size:22px;font-weight:300;line-height:1">72°</div><div style="font-size:10.5px;color:{t["sub"]};font-weight:500;margin-top:3px">Irvine · Despejado</div></div></div>''' if opt == 'B' else ''
    gear = r.theme_toggle(r.TH['noche']).split('>', 1)[1].rsplit('</div>', 1)[0]
    return f'''<html><head><meta charset="utf-8"><style>{css(t)}</style></head><body>
<div class="g cap">
 <div class="c" style="position:absolute;left:9px;top:9px;width:40px;height:40px;border-radius:20px;background:{t["line"]};color:{t["tx"]}">{r.ICON["apps"]}</div>
 <div style="position:absolute;left:58px;top:9px;width:40px;height:40px;border-radius:9px;background:linear-gradient(135deg,#F2B36A,#8A3FD1);box-shadow:0 4px 10px rgba(0,0,0,.25)"></div>
 <div style="position:absolute;left:110px;top:12px;font-size:14.5px;font-weight:600;letter-spacing:-.2px">Chillin’</div>
 <div style="position:absolute;left:110px;top:31px;font-size:12px;color:{t["sub"]};font-weight:500">Lofi Beats · Spotify</div>
 <div style="position:absolute;left:440px;top:17px;display:flex;gap:40px;align-items:center;color:{t["tx"]}">{r.ICON["prev"]}{r.ICON["play"]}{r.ICON["next"]}</div>
 <div style="position:absolute;left:600px;top:21px;width:300px;height:4px;border-radius:2px;background:{t["line"]}"><b style="display:block;width:40%;height:4px;border-radius:2px;background:{a if t["sport"] else t["tx"]}"></b></div>
 <div style="position:absolute;left:600px;top:30px;width:300px;display:flex;justify-content:space-between;font-size:10px;color:{t["sub"]};font-weight:500"><span>1:12</span><span>-1:48</span></div>
 <div class="c" style="position:absolute;left:922px;top:13px;width:32px;height:32px;border-radius:16px;background:{t["line"]};color:{t["sub"]}">{gear}</div>
 <div style="position:absolute;right:22px;top:11px;text-align:right"><div style="font-size:18px;font-weight:600;letter-spacing:-.3px">10:30</div>
   <div style="font-size:9.5px;color:{t["sub"]};font-weight:600;letter-spacing:.4px">GPS <i style="display:inline-block;width:5px;height:5px;border-radius:50%;background:#30D158;vertical-align:1px"></i></div></div></div>
<div id="stage" style="position:absolute;left:10px;top:78px;width:{CW}px;height:{CH}px">{stage(t)}
 <div style="position:absolute;left:24px;top:8px;display:flex;align-items:baseline;gap:8px">
  <span style="font-size:104px;font-weight:{500 if t["sport"] else 100};letter-spacing:-3px;line-height:1;font-feature-settings:normal;{"color:"+a+";text-shadow:0 0 30px rgba(48,209,88,.35)" if t["sport"] else ""}">35</span>
  <span style="font-size:18px;font-weight:500;color:{t["sub"]}">mph</span></div>
 {f'<div style="position:absolute;left:28px;top:122px;display:flex;gap:6px"><span style="font-size:10px;font-weight:700;letter-spacing:1.2px;color:#000;background:{a};padding:3px 7px;border-radius:6px">SPORT</span></div>' if t["sport"] else ''}
 <div style="position:absolute;left:0;right:0;bottom:22px;text-align:center;font-size:11px;font-weight:600;letter-spacing:5px;color:{t["faint"]}">PRIUS</div>
 {f'<div style="position:absolute;left:28px;bottom:20px;font-size:11px;font-weight:600;color:{t["sub"]}">12.4 mi  ·  0:24  ·  máx 68</div>' if t["sport"] else ''}</div>
{wxB}
<div style="position:absolute;left:{MX}px;top:78px;width:{MW}px;height:{mh}px;border-radius:26px;overflow:hidden;box-shadow:0 10px 30px rgba(0,0,0,{.10 if not t["night"] else .45});border:1px solid {t["gb"]}">
 <img style="position:absolute;inset:0" src="data:image/svg+xml;base64,{mapsvg(t, MW, mh)}">
 <div class="g" style="left:12px;top:12px;border-radius:14px;padding:8px 12px;box-shadow:none">
   <div style="font-size:14px;font-weight:600;letter-spacing:-.2px">Jamboree Rd</div><div style="font-size:10.5px;color:{t["sub"]};font-weight:500;margin-top:1px">Irvine · rumbo NE</div></div>
 <div class="g c" style="right:12px;top:12px;width:36px;height:36px;border-radius:18px;box-shadow:none">
   <svg width="20" height="20" viewBox="0 0 22 22"><g transform="rotate(-45 11 11)"><path d="M11 1.5 15 11H7z" fill="#FF453A"/><path d="M11 20.5 15 11H7z" fill="{t["sub"]}"/></g></svg></div></div>
{wxA}
</body></html>'''

if __name__ == '__main__':
    from playwright.sync_api import sync_playwright
    with sync_playwright() as p:
        b = p.chromium.launch(executable_path='/usr/bin/google-chrome')
        for mode in ('dia', 'noche', 'sport'):
            for opt in ('A', 'B'):
                pg = b.new_page(viewport={'width': 1920, 'height': 1080}, device_scale_factor=1)
                pg.set_content(page(mode, opt)); pg.wait_for_timeout(600); pg.screenshot(path=f'{OUT}/{"bg_" if mode=="sport" else ""}ta_{mode}_{opt}.png'); pg.close()
        b.close()
    print('ok')
