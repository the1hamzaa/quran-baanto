# Store assets

| Folder | What | Where it's used |
|---|---|---|
| `screenshots/` | 8 phone screenshots, 1080×1920 | Google Play, Uptodown |
| `graphics/play-feature-graphic-1024x500.png` | Feature graphic | Google Play listing |
| `graphics/website-share-image-1200x630.png` | Link preview image | Website (WhatsApp / social previews) |
| `icons/play-store-icon-512.png` | App icon, square | Google Play (it rounds the corners itself), Uptodown |
| `icons/icon-round-512.png`, `icon-rounded-512.png` | Icon with transparent corners | Website, social profiles |
| `icons/emblem-*.png` | Emblem with no background (gold, pine, cream, gold-only) | Website, watermarks, printed material |
| `icons/favicon*.{ico,png}`, `apple-touch-icon-180.png`, `web-app-icon-*.png` | Website icons | Browser tabs, phone home screens |

## Regenerating

Screens inside the screenshots come from `generator/shots-src/`. To use real phone
screenshots, replace those files (same names) and run:

```bash
cd store-assets/generator
npm install
pip install playwright && python -m playwright install chromium
python build.py      # writes to generator/out/
```
