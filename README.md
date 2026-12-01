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
| `.github/workflows/android.yml` | Builds, signs and releases the APK when `app/` changes |

## Updates

- Changes to `web/public/` show up in the app the next time it opens — no reinstall.
- Changes to `app/` build a new release; the app shows **Update app** in its menu, which downloads it and opens Android's installer.

Signing secrets (repo Settings → Secrets and variables → Actions): `KEYSTORE_B64`, `KEYSTORE_PASSWORD`, `KEY_PASSWORD`.
