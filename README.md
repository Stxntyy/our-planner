# Our Planner

John & Kaitlyn's shared planner — events, to-dos, bills, plan and wishlists.

- **Live:** https://planner.stuntyy.com
- **Android app:** [download the latest APK](https://github.com/Stxntyy/our-planner/releases/latest/download/OurPlanner.apk)

## Layout

| Folder | What it is |
| --- | --- |
| `web/public/` | The planner itself (served by the Worker as static assets) |
| `worker/worker.js` | Cloudflare Worker `our-planner`: static assets + sync API on D1 |
| `app/` | Android wrapper (WebView) and `build.sh` |
| `dist/` | The current signed APK and its `version.json` |
| `.github/workflows/android.yml` | Publishes `dist/` as the latest release when `dist/version.json` changes |

## Updates

- Changes to `web/public/` show up in the app the next time it opens — no reinstall.
- App changes: build and sign with `app/build.sh <code> <name>`, copy the APK and `version.json` into `dist/`, push. GitHub publishes the release and the app shows **Update app** in its menu.
