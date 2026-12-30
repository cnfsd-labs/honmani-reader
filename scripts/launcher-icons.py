"""Writes the launcher icon of each accent colour: the gradient of the purple artwork (docs/branding) in the accent's hue.

From the repository root: python3 scripts/launcher-icons.py app/src/main/res   (or: <folder> --svg, to look at them)
The colours are those of Accent in AppearanceSettings.kt.
"""
import colorsys, os, re, sys
OUT=sys.argv[1]
ACC=dict(BLUE=0x3B82F6,TEAL=0x14B8A6,GREEN=0x22C55E,ORANGE=0xF97316,PINK=0xEC4899,RED=0xEF4444,AMBER=0xF59E0B,INDIGO=0x6366F1,SLATE=0x64748B)
# lightness of glow, top, middle, bottom; saturation factor
def stops(name,c):
    r,g,b=[(c>>s&255)/255 for s in (16,8,0)]; h,l,s=colorsys.rgb_to_hls(r,g,b)
    sat={'SLATE':.2}.get(name,.62)
    L=[.56,.46,.34,.21]
    if name in('AMBER','ORANGE'): L=[.52,.44,.33,.2]; sat=.78
    if name in('GREEN','TEAL'): L=[.44,.36,.27,.17]
    dh=0 if name not in('AMBER','ORANGE') else -.012
    return ['#%02X%02X%02X'%tuple(round(x*255) for x in colorsys.hls_to_rgb((h+dh*i)%1,L[i],sat)) for i in range(4)]
mono=open('app/src/main/res/drawable/ic_launcher_monochrome.xml').read()
path=re.search(r'android:pathData="([^"]+)"',mono).group(1)
svg='--svg' in sys.argv
os.makedirs(OUT,exist_ok=True)
for n,c in ACC.items():
    glow,top,mid,bot=stops(n,c)
    if svg:
        open(f'{OUT}/{n}.svg','w').write(f'''<svg xmlns="http://www.w3.org/2000/svg" width="324" height="324" viewBox="0 0 108 108"><defs><linearGradient id="a" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="{top}"/><stop offset=".5" stop-color="{mid}"/><stop offset="1" stop-color="{bot}"/></linearGradient><radialGradient id="g" cx="54" cy="27" r="65" gradientUnits="userSpaceOnUse"><stop offset="0" stop-color="{glow}"/><stop offset="1" stop-color="{glow}" stop-opacity="0"/></radialGradient></defs><rect width="108" height="108" fill="url(#a)"/><rect width="108" height="108" fill="url(#g)"/><path transform="translate(0,1)" fill="#000" fill-opacity=".22" d="{path}"/><path fill="#FBF6EC" d="{path}"/></svg>''')
        continue
    k=n.lower()
    os.makedirs(OUT+'/drawable',exist_ok=True); os.makedirs(OUT+'/mipmap-anydpi-v26',exist_ok=True)
    open(f'{OUT}/drawable/ic_launcher_{k}.xml','w').write(f'''<?xml version="1.0" encoding="utf-8"?>
<!-- The launcher icon's gradient (docs/branding) in the accent colour {n}; written by scripts/launcher-icons.py. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android" xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <path android:pathData="M0,0h108v108h-108z">
        <aapt:attr name="android:fillColor">
            <gradient android:type="linear" android:startX="54" android:startY="0" android:endX="54" android:endY="108">
                <item android:offset="0" android:color="{top}" />
                <item android:offset="0.5" android:color="{mid}" />
                <item android:offset="1" android:color="{bot}" />
            </gradient>
        </aapt:attr>
    </path>
    <path android:pathData="M0,0h108v108h-108z">
        <aapt:attr name="android:fillColor">
            <gradient android:type="radial" android:centerX="54" android:centerY="27" android:gradientRadius="65"
                android:startColor="{glow}" android:endColor="#00{glow[1:]}" />
        </aapt:attr>
    </path>
</vector>
''')
    open(f'{OUT}/mipmap-anydpi-v26/ic_launcher_{k}.xml','w').write(f'''<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_{k}" />
    <foreground android:drawable="@drawable/ic_launcher_character" />
    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
</adaptive-icon>
''')
if not svg:
    open(f'{OUT}/drawable/ic_launcher_character.xml','w').write(f'''<?xml version="1.0" encoding="utf-8"?>
<!-- 本 (Shippori Mincho ExtraBold, SIL OFL) with its shadow, over the accent colours' gradients. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp" android:viewportWidth="108" android:viewportHeight="108">
    <group android:translateY="1">
        <path android:fillColor="#38000000" android:pathData="{path}" />
    </group>
    <path android:fillColor="#FFFBF6EC" android:pathData="{path}" />
</vector>
''')
