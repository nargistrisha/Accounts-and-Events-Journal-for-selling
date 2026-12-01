#!/usr/bin/env python3
"""Draws every app icon: Android launcher icons (6 background colours), Windows installer icon, web-app icons.
Design: a big gold rupee coin, and a thick oblique purple ribbon with glitter that carries the two lines of words.
The words come from icon-config.json  ->  {"line1": "Accounts", "line2": "& Events"}.  Change them there and rebuild.
Needs:  pip install pillow
"""
import json, math, os, random, sys
from PIL import Image, ImageDraw, ImageFont, ImageFilter

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
cfg = json.load(open(os.path.join(ROOT, 'icon-config.json'), encoding='utf-8'))
LINE1 = (cfg.get('line1') or 'Accounts').strip()[:12]
LINE2 = (cfg.get('line2') or '& Events').strip()[:12]
FONT = os.path.join(ROOT, 'tools', 'fonts', 'DejaVuSans-Bold.ttf')

# background colours the user can switch between: name -> (top, bottom)
VARIANTS = {
    'green':  ('#3EE56E', '#0DAA44'),   # bright green (default)
    'gold':   ('#FFD84F', '#E39A00'),
    'blue':   ('#58AAFF', '#1C5BDE'),
    'orange': ('#FFA85C', '#F06A00'),
    'rose':   ('#FF80AC', '#DE2058'),
    'night':  ('#323B49', '#090D12'),
}
DEFAULT = 'green'
D = 1024                      # the visible icon is D x D ...
W = 2 * D                     # ... drawn on a canvas twice as wide so the ribbon can run past the edges
def P(x, y): return ((x + .5) * D, (y + .5) * D)   # icon fractions (0..1 = visible icon) -> canvas pixels

def hexc(h, a=255):
    h = h.lstrip('#'); return (int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a)
def mix(c1, c2, k): return tuple(int(c1[i] + (c2[i] - c1[i]) * k) for i in range(4))

def gradient(top, bot, size):
    img = Image.new('RGBA', (size, size)); d = ImageDraw.Draw(img); t, b = hexc(top), hexc(bot)
    for y in range(size): d.line([(0, y), (size, y)], fill=mix(t, b, y / (size - 1)))
    return img

def glow(size):
    g = Image.new('RGBA', (size, size), (0, 0, 0, 0))
    ImageDraw.Draw(g).ellipse([-size * .25, -size * .55, size * .95, size * .55], fill=(255, 255, 255, 64))
    return g.filter(ImageFilter.GaussianBlur(size * .04))

def shadowed(layer, dx, dy, blur, alpha):
    a = layer.split()[3].point(lambda v: int(v * alpha / 255))
    sh = Image.new('RGBA', layer.size, (0, 0, 0, 0)); sh.putalpha(a); sh = sh.filter(ImageFilter.GaussianBlur(blur))
    out = Image.new('RGBA', layer.size, (0, 0, 0, 0)); out.paste(sh, (dx, dy), sh)
    return Image.alpha_composite(out, layer)

def star(d, x, y, r, fill):
    d.polygon([(x, y - r), (x + r * .22, y - r * .22), (x + r, y), (x + r * .22, y + r * .22), (x, y + r), (x - r * .22, y + r * .22), (x - r, y), (x - r * .22, y - r * .22)], fill=fill)

ANG = math.radians(-27)       # the ribbon rises to the right
UX, UY = math.cos(ANG), math.sin(ANG)       # along the ribbon
NX, NY = -UY, UX                            # across the ribbon
RC = (.5, .665)               # a point on the ribbon's centre line (icon fractions)
RW = .27                      # ribbon thickness (icon fractions)

def ribbon_pts(t0, t1, n0, n1):
    cx, cy = P(*RC)
    return [(cx + UX * t * D + NX * n * D, cy + UY * t * D + NY * n * D) for t, n in ((t0, n0), (t1, n0), (t1, n1), (t0, n1))]

def art():
    """everything except the background, on a transparent canvas of W x W"""
    lay = Image.new('RGBA', (W, W), (0, 0, 0, 0))
    # ---- ribbon: stripes of colour across its thickness, light on top, dark underneath ----
    rib = Image.new('RGBA', (W, W), (0, 0, 0, 0)); rd = ImageDraw.Draw(rib)
    cols = [(0, '#C79BFF'), (.18, '#9A55FF'), (.5, '#7A2FEA'), (.82, '#5B21B6'), (1, '#43168A')]
    def col(k):
        for i in range(len(cols) - 1):
            if cols[i][0] <= k <= cols[i + 1][0]:
                kk = (k - cols[i][0]) / (cols[i + 1][0] - cols[i][0]); return mix(hexc(cols[i][1]), hexc(cols[i + 1][1]), kk)
        return hexc(cols[-1][1])
    N = 60
    for i in range(N):
        n0 = -RW / 2 + RW * i / N; n1 = -RW / 2 + RW * (i + 1) / N + .002
        rd.polygon(ribbon_pts(-2, 2, n0, n1), fill=col((i + .5) / N))
    # stitched edges
    for side in (-1, 1):
        n = side * (RW / 2 - .024)
        for k in range(-60, 60):
            t0 = k * .03; t1 = t0 + .016
            (x0, y0), (x1, y1) = ribbon_pts(t0, t1, n, n)[0], ribbon_pts(t0, t1, n, n)[1]
            rd.line([(x0, y0), (x1, y1)], fill=(255, 255, 255, 170), width=int(D * .006))
    rib = shadowed(rib, int(D * .012), int(D * .03), D * .02, 150)
    lay = Image.alpha_composite(lay, rib)
    # ---- the words, along the ribbon ----
    txt = Image.new('RGBA', (W, W), (0, 0, 0, 0)); td = ImageDraw.Draw(txt)
    target = .50 * D
    def fit(s):
        f = ImageFont.truetype(FONT, 100); bb = td.textbbox((0, 0), s, font=f); return ImageFont.truetype(FONT, max(10, int(100 * target / max(1, bb[2] - bb[0]))))
    f1, f2 = fit(LINE1), fit(LINE2)
    fs = min(f1.size, f2.size); f1 = ImageFont.truetype(FONT, fs); f2 = ImageFont.truetype(FONT, fs)
    cx, cy = P(*RC); gap = fs * .08
    b1 = td.textbbox((0, 0), LINE1, font=f1); b2 = td.textbbox((0, 0), LINE2, font=f2)
    h1, h2 = b1[3] - b1[1], b2[3] - b2[1]; tot = h1 + gap + h2
    y1 = cy - tot / 2 - b1[1]; y2 = cy - tot / 2 + h1 + gap - b2[1]
    td.text((cx - (b1[2] - b1[0]) / 2 - b1[0], y1), LINE1, font=f1, fill=(255, 255, 255, 255))
    td.text((cx - (b2[2] - b2[0]) / 2 - b2[0], y2), LINE2, font=f2, fill=(255, 245, 205, 255))
    txt = shadowed(txt, 0, int(D * .008), D * .008, 170).rotate(-math.degrees(ANG), center=(cx, cy), resample=Image.BICUBIC)
    lay = Image.alpha_composite(lay, txt)
    # ---- the big gold coin with a large rupee sign, above the ribbon ----
    coin = Image.new('RGBA', (W, W), (0, 0, 0, 0)); cd = ImageDraw.Draw(coin)
    ox, oy = P(.5, .325); r = D * .225
    cd.ellipse([ox - r, oy - r, ox + r, oy + r], fill=hexc('#B87800'))
    m = Image.new('L', (W, W), 0); ImageDraw.Draw(m).ellipse([ox - r * .94, oy - r * .94, ox + r * .94, oy + r * .94], fill=255)
    g = gradient('#FFEB8A', '#F0A400', W); coin.paste(g, (0, 0), m)
    cd = ImageDraw.Draw(coin)
    cd.ellipse([ox - r * .78, oy - r * .78, ox + r * .78, oy + r * .78], outline=hexc('#FFFFFF', 170), width=int(D * .009))
    sf = ImageFont.truetype(FONT, int(r * 1.45)); sb = cd.textbbox((0, 0), '₹', font=sf)
    sx, sy = ox - (sb[2] - sb[0]) / 2 - sb[0], oy - (sb[3] - sb[1]) / 2 - sb[1]
    cd.text((sx + D * .006, sy + D * .008), '₹', font=sf, fill=hexc('#FFF3B0', 200))
    cd.text((sx, sy), '₹', font=sf, fill=hexc('#7A4A00'))
    coin = shadowed(coin, int(D * .006), int(D * .02), D * .018, 140)
    lay = Image.alpha_composite(lay, coin)
    # ---- glitter: sparkles and dots on the ribbon and around the coin ----
    rnd = random.Random(7); gl = Image.new('RGBA', (W, W), (0, 0, 0, 0)); gd = ImageDraw.Draw(gl)
    def put(t, n, r_, c):
        x, y = P(*RC); x += UX * t * D + NX * n * D; y += UY * t * D + NY * n * D; star(gd, x, y, r_, c)
    def spot():
        """a spot on the ribbon that is not on top of the words: near its two ends or along its two edges"""
        while True:
            t, n = rnd.uniform(-.8, .8), rnd.uniform(-RW * .48, RW * .48)
            if abs(t) > .36 or abs(n) > RW * .31: return t, n
    for _ in range(26):
        t, n = spot(); put(t, n, D * rnd.uniform(.010, .030), rnd.choice([(255, 255, 255, 235), (255, 240, 170, 235), (233, 214, 255, 235)]))
    for _ in range(40):
        t, n = spot(); x, y = P(*RC); x += UX * t * D + NX * n * D; y += UY * t * D + NY * n * D; rr = D * rnd.uniform(.003, .007)
        gd.ellipse([x - rr, y - rr, x + rr, y + rr], fill=(255, 255, 255, 220))
    for fx, fy, fr in ((.80, .15, .055), (.20, .30, .04), (.74, .44, .03), (.27, .12, .028), (.90, .36, .026)):
        x, y = P(fx, fy); star(gd, x, y, D * fr, (255, 255, 255, 240))
    halo = gl.filter(ImageFilter.GaussianBlur(D * .012)); lay = Image.alpha_composite(lay, halo); lay = Image.alpha_composite(lay, gl)
    return lay

_ART = None
def get_art():
    global _ART
    if _ART is None: _ART = art()
    return _ART

def place(layer, scale):
    """scale the 2D art (W x W) by 'scale' and centre it on a D x D canvas"""
    sz = int(W * scale); sc = layer.resize((sz, sz), Image.LANCZOS)
    out = Image.new('RGBA', (D, D), (0, 0, 0, 0)); out.paste(sc, ((D - sz) // 2, (D - sz) // 2), sc); return out

def full(v, rounded=True, scale=1.0):
    top, bot = VARIANTS[v]
    img = Image.alpha_composite(gradient(top, bot, D), glow(D))
    img = Image.alpha_composite(img, place(get_art(), scale))
    if rounded:
        m = Image.new('L', (D, D), 0); ImageDraw.Draw(m).rounded_rectangle([0, 0, D - 1, D - 1], radius=int(D * .22), fill=255); img.putalpha(m)
    return img

def foreground():
    """adaptive-icon foreground: Android shows the middle part only, so the art is shrunk to fit, the ribbon still runs to the edges"""
    return place(get_art(), .68)

def save(img, path, px):
    os.makedirs(os.path.dirname(path), exist_ok=True); img.resize((px, px), Image.LANCZOS).save(path, optimize=True)

def main(web_only=False, preview=None):
    main_icon = full(DEFAULT)
    save(main_icon, os.path.join(ROOT, 'icons', 'icon-512.png'), 512)
    save(main_icon, os.path.join(ROOT, 'icons', 'icon-192.png'), 192)
    mk = full(DEFAULT, rounded=False, scale=.74)
    save(mk, os.path.join(ROOT, 'icons', 'maskable-512.png'), 512); save(mk, os.path.join(ROOT, 'icons', 'maskable-192.png'), 192)
    save(full(DEFAULT, rounded=False, scale=.86), os.path.join(ROOT, 'icons', 'apple-touch-icon.png'), 180)
    save(main_icon, os.path.join(ROOT, 'windows', 'build', 'icon.png'), 512)
    for v in VARIANTS: save(full(v), os.path.join(ROOT, 'icons', 'variants', f'icon-{v}.png'), 256)   # window icons the Windows app can switch between
    if preview:
        os.makedirs(preview, exist_ok=True)
        for v in VARIANTS: save(full(v), os.path.join(preview, f'preview-{v}.png'), 256)
    if web_only: return
    res = os.path.join(ROOT, 'android', 'app', 'src', 'main', 'res')
    dens = {'mdpi': 108, 'hdpi': 162, 'xhdpi': 216, 'xxhdpi': 324, 'xxxhdpi': 432}
    os.makedirs(os.path.join(res, 'drawable'), exist_ok=True); os.makedirs(os.path.join(res, 'mipmap-anydpi-v26'), exist_ok=True)
    fg = foreground()
    for d, px in dens.items(): save(fg, os.path.join(res, f'mipmap-{d}', 'ic_fg_art.png'), px)
    for v, (top, bot) in VARIANTS.items():
        open(os.path.join(res, 'drawable', f'ic_bg_{v}.xml'), 'w', encoding='utf-8').write(
            '<?xml version="1.0" encoding="utf-8"?>\n<shape xmlns:android="http://schemas.android.com/apk/res/android" android:shape="rectangle">\n'
            f'    <gradient android:angle="270" android:startColor="{top}" android:endColor="{bot}"/>\n</shape>\n')
        open(os.path.join(res, 'mipmap-anydpi-v26', f'ic_launcher_{v}.xml'), 'w', encoding='utf-8').write(
            '<?xml version="1.0" encoding="utf-8"?>\n<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
            f'    <background android:drawable="@drawable/ic_bg_{v}"/>\n    <foreground android:drawable="@mipmap/ic_fg_art"/>\n</adaptive-icon>\n')
    print('icons drawn with the words:', LINE1, LINE2)

if __name__ == '__main__':
    main(web_only='--web-only' in sys.argv, preview=(sys.argv[sys.argv.index('--preview') + 1] if '--preview' in sys.argv else None))
