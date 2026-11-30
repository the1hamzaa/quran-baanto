"""Render the store screenshots from the Design canvas boards (project/*.dc.html)."""
import asyncio, re, sys
from pathlib import Path
from playwright.async_api import async_playwright
ROOT = Path(__file__).parent
F = ROOT / "node_modules/@fontsource"
BLOBS = {  # canvas asset id -> local source image
 "1c8b2f2c66acd4bc65083cd94c87e800": "reader-real.png",
 "c26f573b19eb810f470cd71bd85ff6e2": "distributions.png",
 "6966cb0ef6e03964e6e92f2b22303fe4": "monthly.png",
 "85ccd8fb8811c4245faae48a6d4cfe61": "onetime.png",
 "292f6c586f532e68aff617ed283e24f9": "amal.png",
 "7442c78566ff15e26cee3035e9325b9a": "circles.png",
 "9952804c8119b667620bf4618ff1f0b7": "streak.png",
}
FONTS = f"""@font-face{{font-family:Fraunces;src:url('{ROOT}/node_modules/@fontsource-variable/fraunces/files/fraunces-latin-full-normal.woff2') format('woff2');font-weight:100 900;}}
@font-face{{font-family:Inter;src:url('{F}/inter/files/inter-latin-400-normal.woff2');font-weight:400;}}
@font-face{{font-family:Inter;src:url('{F}/inter/files/inter-latin-500-normal.woff2');font-weight:500;}}
@font-face{{font-family:Inter;src:url('{F}/inter/files/inter-latin-600-normal.woff2');font-weight:600;}}
body{{margin:0;-webkit-font-smoothing:antialiased}} h1{{font-variation-settings:"opsz" 144}}"""
SHOTS = [("02-quran","Shot-02-quran"),("03-distributions","Shot-03-distributions"),
         ("04-reading-styles","Shot-04-reading-styles"),("05-circles","Shot-05-circles"),("06-streak","Shot-06-streak")]
def page(board):
    src = ((Path(sys.argv[1]) if len(sys.argv) > 1 else ROOT / "boards") / f"{board}.dc.html").read_text()
    body = src.split("</helmet>",1)[1].split("</x-dc>",1)[0]
    for k, v in BLOBS.items(): body = body.replace(f"/_blob/{k}", f"file://{ROOT}/shots-src/{v}")
    return f"<!doctype html><html><head><meta charset=utf-8><style>{FONTS}</style></head><body>{body}</body></html>"
async def main():
    out = ROOT / "out/screenshots"; out.mkdir(parents=True, exist_ok=True)
    async with async_playwright() as p:
        b = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox","--allow-file-access-from-files"])
        pg = await b.new_page(viewport={"width":1080,"height":1920})
        for name, board in SHOTS:
            tmp = ROOT / f".tmp-{name}.html"; tmp.write_text(page(board))
            await pg.goto(f"file://{tmp}"); await pg.evaluate("document.fonts.ready"); await pg.wait_for_timeout(200)
            await pg.screenshot(path=str(out / f"{name}.png")); tmp.unlink(); print(name)
        await b.close()
asyncio.run(main())
