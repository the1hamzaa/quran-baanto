"""Renders Quran Baanto store assets with headless Chrome.

  python3 build.py            -> out/screenshots/*.png, out/graphics/*.png

To use real phone screenshots later: drop them into shots-src/ with the same
names (monthly.png, onetime.png, ...) and run this again.
"""
import asyncio, pathlib
from playwright.async_api import async_playwright

ROOT = pathlib.Path(__file__).parent.resolve()
F = ROOT / "node_modules/@fontsource"
FONTS = f"""
@font-face{{font-family:Fraunces;src:url('{ROOT}/node_modules/@fontsource-variable/fraunces/files/fraunces-latin-full-normal.woff2') format('woff2');font-weight:100 900;}}
@font-face{{font-family:Inter;src:url('{F}/inter/files/inter-latin-400-normal.woff2');font-weight:400;}}
@font-face{{font-family:Inter;src:url('{F}/inter/files/inter-latin-500-normal.woff2');font-weight:500;}}
@font-face{{font-family:Inter;src:url('{F}/inter/files/inter-latin-600-normal.woff2');font-weight:600;}}
@font-face{{font-family:Amiri;src:url('{F}/amiri/files/amiri-arabic-400-normal.woff2');font-weight:400;}}
"""
C = dict(parchment="#F6F0E4", sand="#E9E1D1", ink="#1B1B19", muted="#6A6558", pine="#1F3D36",
         gold="#C5A77D", wine="#642B3A", night="#15181C", cream="#F1EBDD")

BASE_CSS = FONTS + f"""
*{{box-sizing:border-box;margin:0;padding:0}}
html,body{{width:var(--w);height:var(--h);overflow:hidden}}
body{{font-family:Inter,sans-serif;-webkit-font-smoothing:antialiased}}
h1{{font-family:Fraunces,serif;font-weight:500;letter-spacing:-0.008em;font-variation-settings:"opsz" 144}}
.arches{{display:grid;grid-template-columns:repeat(6,1fr)}}
.arch{{aspect-ratio:.8;border-radius:50% 50% 10px 10px/34% 34% 10px 10px;border:3px solid {C['gold']};
  display:grid;place-items:end center;font-weight:600;color:{C['ink']}}}
.arch.c{{background:{C['ink']};border-color:{C['ink']};color:{C['parchment']}}}
.arch.d{{background:{C['pine']};border-color:{C['pine']};color:{C['cream']}}}
.arch.y{{background:{C['wine']};border-color:{C['wine']};color:{C['cream']}}}
"""

def arches(states, font_px, pad_px):
    cls = {"o": "", "c": "c", "d": "d", "y": "y"}
    return "".join(f'<div class="arch {cls[s]}" style="font-size:{font_px}px;padding-bottom:{pad_px}px">{i+1}</div>'
                   for i, s in enumerate(states))

# A believable one-time room mid-way: some done, some claimed, a few open, and yours.
MID = list("dddcdddcdddoddydcdcdoddcdocddd")

# ---------------------------------------------------------------- screenshots (1080 x 1920)
SHOTS = [
    # (file, background, text colour, sub colour, title, subtitle, screen)
    ("02-monthly", C["pine"], C["cream"], "#BFD3CB", "Share a monthly khatm with your family",
     "Everyone gets their paras, and they move on by themselves each month.", "monthly"),
    ("03-one-time", C["parchment"], C["ink"], C["muted"], "Finish a khatm for someone you love",
     "Claim the open paras. The room closes when all thirty are read.", "onetime"),
    ("04-amal", C["wine"], C["cream"], "#E2C7CD", "Split a big amal between everyone",
     "100,000 Durood or Yaseen 41 times. Pledge a number and count as you go.", "amal"),
    ("05-join", C["parchment"], C["ink"], C["muted"], "Join with a code. No sign-up.",
     "Type the room code or scan its QR. No email, no password.", "join"),
    ("06-circles", C["night"], C["cream"], "#A29F94", "Read a little every day, together",
     "See who has read today in each of your circles.", "circles"),
    ("07-streak", C["night"], C["cream"], "#A29F94", "Keep your reading streak alive",
     "A daily goal, gentle reminders and a nudge from friends.", "streak"),
    ("08-reader", C["sand"], C["ink"], C["muted"], "A calm, clear Quran reader",
     "Bookmarks that remember your place, adjustable text size, and it works offline.", "quran"),
]

def shot_html(bg, fg, sub, title, subtitle, screen):
    bezel = "#2A2F36" if bg in (C["night"],) else "#1B1B19"
    return f"""<!DOCTYPE html><html><head><style>{BASE_CSS}
:root{{--w:1080px;--h:1920px}}
body{{background:{bg};color:{fg}}}
.text{{position:absolute;left:96px;right:96px;top:132px}}
h1{{font-size:92px;line-height:1.02;text-wrap:balance}}
p{{margin-top:30px;font-size:38px;line-height:1.38;color:{sub};max-width:850px}}
.phone{{position:absolute;left:50%;transform:translateX(-50%);top:640px;width:700px;height:1400px;
  border:16px solid {bezel};border-bottom:0;border-radius:84px 84px 0 0;overflow:hidden;background:{bezel};
  box-shadow:0 40px 90px rgba(0,0,0,.28)}}
.phone img{{width:100%;display:block;border-radius:68px 68px 0 0}}
</style></head><body>
<div class="text"><h1>{title}</h1><p>{subtitle}</p></div>
<div class="phone"><img src="file://{ROOT}/shots-src/{screen}.png"></div>
</body></html>"""

INTRO = f"""<!DOCTYPE html><html><head><style>{BASE_CSS}
:root{{--w:1080px;--h:1920px}}
body{{background:{C['parchment']};color:{C['ink']}}}
.emblem{{position:absolute;left:96px;top:120px;width:150px}}
.ar{{position:absolute;left:96px;right:96px;top:330px;font-family:Amiri,serif;font-size:58px;color:{C['pine']};direction:rtl;text-align:left}}
h1{{position:absolute;left:96px;right:80px;top:430px;font-size:122px;line-height:.98}}
.grid{{position:absolute;left:96px;width:720px;top:960px;gap:18px}}
.legend{{position:absolute;left:96px;right:96px;top:1780px;display:flex;gap:40px;font-size:34px;color:{C['muted']};align-items:center}}
.legend i{{display:inline-block;width:26px;height:32px;border-radius:13px 13px 4px 4px;border:3px solid {C['gold']};margin-right:12px;vertical-align:-4px}}
.legend i.c{{background:{C['ink']};border-color:{C['ink']}}} .legend i.d{{background:{C['pine']};border-color:{C['pine']}}} .legend i.y{{background:{C['wine']};border-color:{C['wine']}}}
.name{{position:absolute;left:96px;bottom:84px;font-family:Fraunces,serif;font-size:46px}}
</style></head><body>
<img class="emblem" src="file://{ROOT}/shots-src/emblem.png">
<p class="ar">وَرَتِّلِ ٱلْقُرْءَانَ تَرْتِيلًا</p>
<h1>One Quran.<br>Thirty paras.<br>Everyone you love.</h1>
<div class="arches grid">{arches(MID, 34, 18)}</div>
<div class="legend"><span><i></i>Open</span><span><i class="c"></i>Claimed</span><span><i class="d"></i>Done</span><span><i class="y"></i>Yours</span></div>
</body></html>"""

# ---------------------------------------------------------------- graphics
FEATURE = f"""<!DOCTYPE html><html><head><style>{BASE_CSS}
:root{{--w:1024px;--h:500px}}
body{{background:radial-gradient(120% 140% at 20% 30%,#25453A 0%,{C['pine']} 55%,#152A24 100%);color:{C['cream']}}}
.emblem{{position:absolute;left:70px;top:60px;width:120px}}
h1{{position:absolute;left:70px;top:205px;font-size:66px;line-height:1}}
p{{position:absolute;left:72px;top:290px;width:420px;font-size:25px;line-height:1.4;color:#BFD3CB}}
.grid{{position:absolute;right:66px;top:58px;width:400px;gap:12px}}
.grid .arch{{border-color:{C['gold']};color:{C['gold']}}}
.grid .arch.d{{background:#2F6B5A;border-color:#2F6B5A;color:{C['cream']}}}
.grid .arch.c{{background:{C['parchment']};border-color:{C['parchment']};color:{C['pine']}}}
</style></head><body>
<img class="emblem" src="file://{ROOT}/shots-src/emblem.png">
<h1>Quran Baanto</h1>
<p>Share out a khatm with your family, and finish it together.</p>
<div class="arches grid">{arches(MID, 17, 8)}</div>
</body></html>"""

OG = f"""<!DOCTYPE html><html><head><style>{BASE_CSS}
:root{{--w:1200px;--h:630px}}
body{{background:{C['parchment']};color:{C['ink']}}}
.emblem{{position:absolute;left:80px;top:70px;width:96px}}
h1{{position:absolute;left:80px;top:200px;width:560px;font-size:70px;line-height:1.02}}
p{{position:absolute;left:82px;bottom:70px;font-family:Fraunces,serif;font-size:32px;color:{C['pine']}}}
.grid{{position:absolute;right:80px;top:70px;width:430px;gap:13px}}
</style></head><body>
<img class="emblem" src="file://{ROOT}/shots-src/emblem.png">
<h1>One Quran. Thirty paras. Everyone you love.</h1>
<p>Quran Baanto</p>
<div class="arches grid">{arches(MID, 18, 9)}</div>
</body></html>"""

JOBS = [("screenshots/01-intro", 1080, 1920, INTRO)] + \
       [(f"screenshots/{f}", 1080, 1920, shot_html(*rest)) for f, *rest in SHOTS] + \
       [("graphics/play-feature-graphic-1024x500", 1024, 500, FEATURE),
        ("graphics/website-share-image-1200x630", 1200, 630, OG)]

async def main():
    (ROOT / "out/screenshots").mkdir(parents=True, exist_ok=True)
    (ROOT / "out/graphics").mkdir(parents=True, exist_ok=True)
    async with async_playwright() as p:
        b = await p.chromium.launch(args=["--no-sandbox", "--allow-file-access-from-files"])
        for name, w, h, html in JOBS:
            pg = await b.new_page(viewport={"width": w, "height": h}, device_scale_factor=1)
            f = ROOT / f"tmp-{name.replace('/', '_')}.html"
            f.write_text(html)
            await pg.goto(f"file://{f}")
            await pg.evaluate("document.fonts.ready")
            await pg.wait_for_timeout(300)
            await pg.screenshot(path=str(ROOT / f"out/{name}.png"))
            f.unlink(); await pg.close()
        await b.close()

asyncio.run(main())
print("done")
