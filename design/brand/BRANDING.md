# Brand update: app icon + Studio Shibli credit

Visual spec: the board **"App icon & Studio Shibli branding"** on the design canvas
(https://claude.ai/artifact/1MTCa7WoVAp9yPKtXrNfj8). Every number you need is also written below.
The same working rules as `HANDOVER.md` §0 apply: one step at a time, no subagents, quiet Gradle, short messages.

## Already done (by the designer, uncommitted in this repo)

| File(s) | What |
|---|---|
| `app/src/main/res/mipmap-{mdpi…xxxhdpi}/ic_launcher_{background,foreground,monochrome}.png` | New adaptive icon layers (108 dp canvas). |
| `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml`, `ic_launcher_round.xml` | Adaptive icon, with a monochrome layer for themed icons. |
| `app/src/main/res/mipmap-{…}/ic_launcher.png`, `ic_launcher_round.png` | Legacy icons for API 21–25. |
| `app/src/main/res/drawable-xhdpi/tv_banner.png` (replaced), `drawable-xxxhdpi/tv_banner.png` (new) | New Android TV banner, 320×180 and 640×360. |
| `app/src/main/res/drawable-nodpi/brand_studio_shibli_mark.png`, `brand_studio_shibli_wordmark.png` | Studio Shibli mark and wordmark, background keyed out to transparent. |
| `AndroidManifest.xml` | `android:icon` and `android:roundIcon` now point to `@mipmap/ic_launcher` / `@mipmap/ic_launcher_round`. |
| `design/brand/` | This file, the 512 px Play-store icon, the brand PNGs and the icon source (`source/*.svg`, plus `icon.py`, which re-renders everything). |

## Your steps (in order)

**B1. Clean up the old icon.**
- Delete `res/drawable/ic_launcher.xml`, `res/drawable/ic_launcher_foreground.xml`, `res/drawable/ic_launcher_mono.xml` and `res/drawable-anydpi-v26/ic_launcher.xml`. First `grep -rn "drawable/ic_launcher\|R.drawable.ic_launcher"` to find anything still using them, and switch it to the mipmap.
- If `BrandArtTest` (or similar) regenerates `tv_banner.png`, **stop it from overwriting the new banner**: delete that generation, or keep it as a test that only checks the file exists.
- `assembleDebug` must pass. Commit: `B1 new launcher icon + TV banner`.

**B2. Splash / first sync (TV + phone).**
- Find the composable with "Getting channels…".
- **Centre block** at 40% of the height:
  - App icon: `painterResource(R.mipmap.ic_launcher)` doesn't work in Compose for adaptive icons. Load the 512 artwork instead: copy `design/brand/play-store-icon-512.png` to `res/drawable-nodpi/app_icon_art.png` and use that, clipped to `RoundedCornerShape(22.dp)` on TV (96 dp) or `20.dp` on phone (88 dp).
  - Below it: "Getting channels…" and the three-dot loader, as already built.
- **Footer**, centred, 24 dp from the bottom on TV (phone: 32 dp above the bottom inset):
  - "MADE BY": 12 sp, weight 700, letterSpacing 0.14 em, text.tertiary `#8A909C`.
  - 6 dp gap.
  - `brand_studio_shibli_wordmark`: height 28 dp on TV, 24 dp on phone, `ContentScale.Fit`, alpha 0.9.
- Never delay start-up to show the splash. Commit: `B2 splash maker credit`.

**B3. Settings › About (TV + phone).** Replace the About content with a card. It's a glass panel on TV (surface.1 `#111318` + top highlight + 1 px white@9% border, radius 12 dp) and a surface.1 card with radius 16 dp on phone. Padding is 22 dp on TV and 18 dp on phone. Contents, top to bottom:
1. A row: `app_icon_art` at 56 dp (TV) / 48 dp (phone), radius 14 dp / 12 dp, then a 14 dp gap, then:
   - "Live TV": 20 sp/800 on TV, 17 sp/800 on phone.
   - Below it: "Version {versionName} · channel list {date} · {count} channels" (12 sp, `#8A909C`). Use real values.
2. A 1 px divider, white@7%.
3. "DESIGNED AND BUILT BY": 11 sp, 700, letterSpacing 0.14 em, `#8A909C`.
4. `brand_studio_shibli_wordmark`: **300 dp wide** on TV, **240 dp** on phone, left-aligned, `ContentScale.Fit`, not recoloured.
5. TV only: "A personal app for family use. Channel streams come from public playlists and are not hosted by the app." (12 sp, `#B4B9C4`).

The About **row** stays the focusable element; the card isn't focusable. Commit: `B3 About card`.

**B4. TV onboarding footer.**
- Bottom-right, 24 dp from the right and bottom edges: a row of `brand_studio_shibli_mark` at 22 dp, a 10 dp gap, then "Studio Shibli" (12 sp, `#B4B9C4`).
- The whole row has alpha 0.75 and isn't focusable. Don't move anything else.
- Commit: `B4 onboarding credit`.

**B5. Test.**
- Run `testDebugUnitTest`, re-record or verify the screenshots for splash, About and onboarding, then `assembleRelease`.
- Install the release APK on the phone and check:
  - The launcher icon (and the themed icon on Android 12+ if available).
  - The splash footer and the About card.
- Add one line per step to `PROGRESS.md`.
- Commit: `B5 brand verified`.

## Brand rules
- Never recolour, stretch or crop the Studio Shibli images.
- Minimum size is 20 dp tall for the wordmark and 20 dp for the mark.
- The brand never appears in the player, switcher, Home rows or toasts.
- The app accent (marigold `#FFB23F`) is still used only for focus, LIVE and active states.
