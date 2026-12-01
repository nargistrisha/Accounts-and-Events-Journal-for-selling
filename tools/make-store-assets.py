"""Makes the four tile pictures a Microsoft Store (MSIX/APPX) package needs, from windows/build/icon.png.
Run:  python tools/make-store-assets.py   (the Store workflow does this for you)"""
import os
from PIL import Image
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
src = Image.open(os.path.join(ROOT, 'windows', 'build', 'icon.png')).convert('RGBA')
out = os.path.join(ROOT, 'windows', 'build', 'appx')
os.makedirs(out, exist_ok=True)
def square(n): return src.resize((n, n), Image.LANCZOS)
def wide(w, h):
    bg = Image.new('RGBA', (w, h), (14, 124, 102, 255))      # the app's green
    ic = src.resize((h - 20, h - 20), Image.LANCZOS)
    bg.paste(ic, ((w - ic.width) // 2, 10), ic)
    return bg
square(50).save(os.path.join(out, 'StoreLogo.png'))
square(44).save(os.path.join(out, 'Square44x44Logo.png'))
square(150).save(os.path.join(out, 'Square150x150Logo.png'))
wide(310, 150).save(os.path.join(out, 'Wide310x150Logo.png'))
print('Store tile pictures written to', out)
