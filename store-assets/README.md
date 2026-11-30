# Store assets

| Folder | What | Where it's used |
|---|---|---|
| `screenshots/` | 6 phone screenshots, 1080×1920 (intro, Quran, distributions, reading styles, circles, streak) | Google Play, Uptodown |
| `graphics/play-feature-graphic-1024x500.png` | Feature graphic | Google Play listing |
| `graphics/website-share-image-1200x630.png` | Link preview image | Website (WhatsApp / social previews) |
| `icons/play-store-icon-512.png` | App icon, square | Google Play (it rounds the corners itself), Uptodown |
| `icons/icon-round-512.png`, `icon-rounded-512.png` | Icon with transparent corners | Website, social profiles |
| `icons/emblem-*.png` | Emblem with no background (gold, pine, cream, gold-only) | Website, watermarks, printed material |
| `icons/favicon*.{ico,png}`, `apple-touch-icon-180.png`, `web-app-icon-*.png` | Website icons | Browser tabs, phone home screens |

## Regenerating

Screenshots 02–06 are copies of the boards on the Design canvas (`generator/boards/`);
the phone screens inside them come from `generator/shots-src/`. To use real phone
screenshots, replace those files (same names) and run:

```bash
cd store-assets/generator
npm install
pip install playwright && python -m playwright install chromium
python build.py      # intro + graphics, writes to generator/out/
python shots.py      # screenshots 02-06 from boards/
```
