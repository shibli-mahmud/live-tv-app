import base64, os
from playwright.sync_api import sync_playwright
MAN = base64.b64encode(open('/home/claude/fonts/fontsource-variable-manrope-5.3.2/files/manrope-latin-wght-normal.woff2','rb').read()).decode()
DEFS = '''<defs>
<radialGradient id="bg" cx="0.5" cy="0.36" r="0.72"><stop offset="0" stop-color="#1A2442"/><stop offset="0.55" stop-color="#0C1020"/><stop offset="1" stop-color="#08090C"/></radialGradient>
<radialGradient id="glow" cx="0.82" cy="0.86" r="0.5"><stop offset="0" stop-color="#6B3DF2" stop-opacity="0.28"/><stop offset="1" stop-color="#6B3DF2" stop-opacity="0"/></radialGradient>
<linearGradient id="up" gradientUnits="userSpaceOnUse" x1="34" y1="34" x2="76" y2="55"><stop offset="0" stop-color="#46D6FF"/><stop offset="1" stop-color="#2D7DFF"/></linearGradient>
<linearGradient id="lo" gradientUnits="userSpaceOnUse" x1="38" y1="55" x2="66" y2="78"><stop offset="0" stop-color="#3A57FF"/><stop offset="1" stop-color="#7A3CF0"/></linearGradient>
<linearGradient id="fold" gradientUnits="userSpaceOnUse" x1="0" y1="55" x2="0" y2="63"><stop offset="0" stop-color="#05061A" stop-opacity="0.55"/><stop offset="1" stop-color="#05061A" stop-opacity="0"/></linearGradient>
</defs>'''
BG = '<rect width="108" height="108" fill="url(#bg)"/><rect width="108" height="108" fill="url(#glow)"/>'
FG = '''<g stroke-linejoin="round" stroke-width="6">
<path d="M34 55 L76 55 L34 76 Z" fill="url(#lo)" stroke="url(#lo)"/>
<path d="M34 55 L74 55 L34 75 Z" fill="url(#fold)" stroke="none"/>
<path d="M34 34 L76 55 L34 55 Z" fill="url(#up)" stroke="url(#up)"/>
</g>
<circle cx="71" cy="36" r="8" fill="#0B0F1E"/><circle cx="71" cy="36" r="5.6" fill="#FFB23F"/>'''
MONO = '''<mask id="mk"><rect width="108" height="108" fill="#fff"/><circle cx="71" cy="36" r="8" fill="#000"/></mask>
<g mask="url(#mk)" stroke-linejoin="round" stroke-width="6" fill="#fff" stroke="#fff"><path d="M34 34 L76 55 L34 76 Z"/></g>
<circle cx="71" cy="36" r="5.6" fill="#fff"/>'''
def svg(body, vb="0 0 108 108", w=108, h=108, clip=None):
    c = f'<clipPath id="cp"><{clip}/></clipPath>' if clip else ''
    g = f'<g clip-path="url(#cp)">{body}</g>' if clip else body
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{vb}" width="{w}" height="{h}">{DEFS.replace("<defs>","<defs>"+c)}{g}</svg>'
def render(pg, html, w, h, path):
    pg.set_viewport_size({"width": w, "height": h})
    pg.set_content(f'<html><head><style>@font-face{{font-family:M;font-weight:200 800;src:url(data:font/woff2;base64,{MAN})}}html,body{{margin:0;background:transparent}}svg{{display:block}}</style></head><body>{html}</body></html>')
    pg.wait_for_timeout(150)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    pg.screenshot(path=path, omit_background=True, clip={"x":0,"y":0,"width":w,"height":h})
OUT = 'out/app/src/main/res'
D = {'mdpi':1,'hdpi':1.5,'xhdpi':2,'xxhdpi':3,'xxxhdpi':4}
with sync_playwright() as p:
    b = p.chromium.launch(); pg = b.new_page()
    for d, s in D.items():
        n = round(108*s)
        render(pg, svg(BG, w=n, h=n), n, n, f'{OUT}/mipmap-{d}/ic_launcher_background.png')
        render(pg, svg(FG, w=n, h=n), n, n, f'{OUT}/mipmap-{d}/ic_launcher_foreground.png')
        render(pg, svg(MONO, w=n, h=n), n, n, f'{OUT}/mipmap-{d}/ic_launcher_monochrome.png')
        L = round(48*s)  # legacy: show inner 72dp of the 108dp canvas
        render(pg, svg(BG+FG, vb="16 16 76 76", w=L, h=L, clip='rect x="16" y="16" width="76" height="76" rx="17"'), L, L, f'{OUT}/mipmap-{d}/ic_launcher.png')
        render(pg, svg(BG+FG, vb="16 16 76 76", w=L, h=L, clip='circle cx="54" cy="54" r="38"'), L, L, f'{OUT}/mipmap-{d}/ic_launcher_round.png')
    render(pg, svg(BG+FG, vb="12 12 84 84", w=512, h=512), 512, 512, 'out/store/play-store-icon-512.png')
    # TV banner 320x180 (xhdpi) and 640x360 (xxxhdpi)
    DEFS_B = DEFS.replace('r="0.72"','r="0.9"')
    for d, k in (('xhdpi',1), ('xxxhdpi',2)):
        W, H = 320*k, 180*k
        mark = svg(FG, vb="26 26 56 56", w=round(96*k), h=round(96*k))
        bgfull = f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 320 180" width="{W}" height="{H}" preserveAspectRatio="none" style="position:absolute;inset:0">{DEFS_B}<rect width="320" height="180" fill="url(#bg)"/><rect width="320" height="180" fill="url(#glow)"/></svg>'
        html = f'<div style="position:relative;width:{W}px;height:{H}px;overflow:hidden">{bgfull}<div style="position:absolute;inset:0;display:flex;align-items:center;gap:{14*k}px;padding-left:{26*k}px">{mark}<div style="font-family:M;font-weight:800;font-size:{46*k}px;letter-spacing:-0.02em;color:#F4F5F7;line-height:1">Live&#160;TV</div></div></div>'
        render(pg, html, W, H, f'{OUT}/drawable-{d}/tv_banner.png')
    b.close()
# master SVGs for future edits
os.makedirs('out/design/brand/source', exist_ok=True)
open('out/design/brand/source/icon-full.svg','w').write(svg(BG+FG, w=432, h=432))
open('out/design/brand/source/icon-foreground.svg','w').write(svg(FG, w=432, h=432))
open('out/design/brand/source/icon-background.svg','w').write(svg(BG, w=432, h=432))
open('out/design/brand/source/icon-monochrome.svg','w').write(svg(MONO, w=432, h=432))
print('done')
