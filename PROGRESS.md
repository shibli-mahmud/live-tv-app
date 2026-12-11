# PROGRESS

## Summary (morning read, 2026-12-11)

**Install this on the TV:** `dist/LiveTV-0.1.0-release.apk` (3.6 MB, signed with the debug key so it sideloads). Also on GitHub → Releases → v0.1.0 of `shibli-mahmud/live-tv-app`. A debug APK (`dist/LiveTV-0.1.0-debug.apk`) is there too, but it starts much slower (~14 s): use the release one.

**What works (built and verified on the USB phone, CPH2269 Android 12):**
- 1,980 channels with fixed cable numbers (Bangla News 301–313 …), bundled list + background refresh from the playlist repo (ETag, WorkManager every 6 h), cache fallback, and the toast "Showing channels from X ago" when the refresh fails.
- Player: one ExoPlayer, HLS/DASH/ClearKey, per-link headers, automatic failover between links (error / 10 s start / 6 s stall), signal level, Auto / Data saver / Best / fixed-resolution quality.
- **TV:** full remote map (Up/Down/CH zap, Left switcher, Right info/links/quality/aspect, OK banner → list, digits, hold OK = favorite, Back chain + exit hint), Home with a muted live preview that hands off to full screen without re-buffering, opens straight into the last channel (cable-TV behaviour, on by default for TV), first-launch remote guide.
- **Phone:** Home (ref 05), portrait + landscape player, swipe up/down to zap, left-edge swipe for the list, tap for banner, double-tap favorite, sheets, rotate/immersive.
- Screens on both: All channels/Category, Search (TV mic when the box has speech), Favorites management (TV move mode, phone drag + swipe), Settings (refresh, autoplay, hide categories, default category, quality, live preview, clear cache, about).
- Release cold start on the phone: first frame 0.8 s, Home ~0.75 s after launch, no dropped frames.

**Spec-only (built from the spec, no mockup — please review the look):** splash/no-list card, Category/All channels, Search, Favorites management, Settings, TV onboarding, launcher icon + TV banner. Search `// SPEC-ONLY` in the code. Screenshots: `app/build/shots/p4-2-*.png`, `p5-*.png` (regenerate with `gradlew :app:recordRoborazziDebug`).

**Tests:** 76 JVM tests, all passing (`gradlew :app:testDebugUnitTest`). 46 logic tests: lineup, repository, player failover/signal, TV player state machine, remote key mapping, TV Home focus, D-pad focus on the spec-only screens. Plus 30 screenshot tests (TV player 02/03/04 matched by eye, phone 05, all new screens, focus audit).

**Not done / skipped:** P7 blur (not possible over the SurfaceView video; panels stay solid scrims); API 28 TV emulator run (no AVD; your TV is the real test); instrumented on-device key tests (replaced by Robolectric key tests).

**Open questions:** see the next section; each has a default already applied.


## Questions for owner
- **Wrong logos in the playlist data:** NTV shows the Russian НТВ logo, Channel 24 shows "Нижний Новгород 24". Default: left as-is (data issue in my-bdix-playlist; fix the logo URLs there).
- **Signing:** release APK is signed with the debug key (fine for sideloading). Default: keep until you want to publish; then create a real keystore (never commit it).
- **App name:** "Live TV" is temporary (HANDOVER §4.4-7). Default: keep until you pick a name.
- **Phone Continue card:** shows a colour gradient + logo, not a live frame. Default: keep (a live frame would cost data on mobile).
- **Autoplay on phone:** defaults OFF on phone (opens Home), ON on TV. Change in Settings.
- **Favorites on TV:** OK on a favorite enters move mode (per spec), so favorites are played from the Home row, not that screen. Default: keep.
- **Channel numbers:** HANDOVER §2.3 derives 1…N numbering from the old list. The owner later chose fixed cable-style numbers (Bangla 101+, Bangla News 301+, Sports 401+ …) which `channels.json` now carries as `number`. **Default: use `number` when present, fall back to 1…N.** Unit-test targets ("2,058 channels", "Bangla News = 85..100") are adapted to the current list.
- **minSdk 21:** the newest AndroidX releases need API 23/24. To keep Android 5 boxes working, libraries are pinned to the last minSdk-21 releases (Compose BOM 2025.11.01, tv-material 1.0.1, Media3 1.8.0, Activity 1.11, Core 1.17, Lifecycle 2.9.4, DataStore 1.1.7, WorkManager 2.10.5). Raising minSdk to 23 later unlocks newer versions.
- **CHANNELS_URL:** `https://raw.githubusercontent.com/shibli-mahmud/my-bdix-playlist/main/channels.json` (public repo created tonight).
- **Resume like cable TV (owner request):** returning to the app resumes the channel that was playing; "Autoplay last channel on start" defaults to ON on TV, OFF on phone.

## Log
- P0.1 toolchain: JDK 17, SDK 36 + build-tools 36, Gradle 8.14, Android TV API 28 x86 image installed; phone CPH2269 (Android 12) on USB.
- P0.2 project created (Kotlin 2.3.20, AGP 8.13.2, fonts bundled), assembleDebug passes — 201f101
- P1.1 models + parser + Lineup (fixed numbers, fallback 1..N, zap wrap, search, ClearKey parse); 7 unit tests pass — 2f2fec2
- P1.2 repository (cache→asset→refresh, ETag, WorkManager 6 h), DataStore prefs (favorites, recent 8, last channel, settings); 5 tests pass — 446949a
- P2.1 theme: LtvColors/Type/Shapes/Spacing/Motion, TV density pinned to 960 dp, Bangla font switch, card/row/button focus + glass; ThemePreview renders (Roborazzi) — 77344e9
- P2.2 components: ChannelTile+Monogram (logo fade, Coil 15%/50 MB), SignalBars, LiveTag, ResBadge, KeyCap/KeyHint, GlassPanel, ToastPill, Heart, DotsLoader; screenshot recorded. Note: monogram colour follows the §2.3 hash (Jamuna TV = blue #3B5BA8, same as the prototype's hash); the static banner mock hard-codes pink. — 2680e25
- P3.1 player core: single ExoPlayer (PlayerController), per-stream OkHttp headers/UA, DASH ClearKey (LocalMediaDrmCallback), LoadControl 8/20/1.5/3 s, Failover state machine (error / 10 s start / 6 s stall, reset per tune), signal level, quality → track params, quality-drop + backup events. 8 unit tests pass. Verified on phone CPH2269: Jamuna TV link 1/5, 720p, Smooth.
- P3.2 TV player overlays: TvPlayerMachine (sealed Overlay: banner, zap, number, switcher, info/links, error, exit hint; toast + 300 ms buffering), remote map via MainActivity.dispatchKeyEvent (long-press OK = favorite), AppViewModel (cold start → Home or last channel when autoplay is on; resume on onStart). Tests: 13 machine + 5 key-mapping unit tests; 10 screenshots incl. 02/03/04 (build/shots/p3-2-*). Verified on phone via adb keys (OK, digits 303, Left). Instrumented key tests replaced by Robolectric KeyEvent tests (no TV emulator needed).
- P3.3 TV Home: hero with muted live preview of the last channel (lowest variant via the one ExoPlayer; off when Data saver or setting off) that hands off to the player without restarting the stream; rows Favorites → Recently watched → Live Events → categories, 2 rows visible, focus remembered per row; Back from a row → hero, Back twice → exit. 4 unit tests + 2 screenshots (build/shots/p3-3-*). Verified on phone: preview plays at 360p muted, OK continues the same stream unmuted with the banner.
- P4.1 phone Home + player (portrait/landscape, swipe zap, edge-swipe switcher, sheets, rotate/immersive) — 59 unit tests pass; verified on CPH2269
- P4.2 spec-only screens (// SPEC-ONLY): splash "Getting channels…" + no-list card with Try again + "Showing channels from X ago" toast; Category/All channels (TV rail + 5-col grid; phone chips + list); Search (TV field + mic via RecognizerIntent when resolvable, 150 ms debounce; phone M3 SearchBar); Favorites (TV OK=move/D-pad/OK drop/Back cancel, hold OK remove; phone drag handle + swipe to remove); Settings (refresh, autoplay, hide categories, default category, quality, live preview, clear cache, about; shared TV/phone); TV onboarding (first launch, drawn remote, Got it). TV hero now has Continue/All channels/Search/Favorites/Settings; phone Home has Search/Settings icons, Favorites "Edit", Channels "See all". Tests: 74 pass (4 new D-pad focus tests) + 11 screenshots build/shots/p4-2-*. Verified on phone: search, back, splash. Found: debug cold start ~7 s parsing the 3 MB list → measure in P6 (release).
- P5 brand + audit: adaptive launcher icon (bg.base, accent play wedge + 3 signal bars, monochrome layer for themed icons; vector fallback < API 26); TV banner 320×180 dp rendered from Compose (Manrope 800 "Live TV") into drawable-xhdpi/tv_banner.png by BrandArtTest; onboarding done in P4.2; focus audit sheet build/shots/p5-focus-audit.png (card, button, rail item, settings row, search field, mic — unfocused vs focused; switcher/info rows focused in p3-2-*).
- P6 release: R8 + resource shrinking, hand-written baseline profile (src/main/baseline-prof.txt, installed by profileinstaller), debug-key signing placeholder. assembleRelease → app-release.apk 3.58 MB (budget ~15 MB). Cold start on CPH2269 (release): first frame 784 ms, list parsed 639 ms, Home at ~740 ms, no skipped frames (debug build: ~7 s parse, ~14 s to Home — debug only). Playback verified on the release APK. API 28 TV emulator run skipped (no AVD; owner will test on the real TV).
- P7: blur skipped — the video is a SurfaceView, which RenderEffect can't blur, so an API 31+ blur would only blur the panel itself; panels keep the solid scrim. Final summary + questions written at the top of this file. Repo pushed to GitHub (public), APKs in dist/ and GitHub release v0.1.0.
- 0.2.0 (owner review, 2026-12-11): rearrange channels. Prefs.customOrder (channel ids) puts the viewer's arrangement first in each category, rest by number; numbers never change; lists, Home rows, player list and Up/Down zapping follow it. TV All channels: hold OK (or Menu) lifts a card, D-pad moves (hold to move fast), CH▲/CH▼ top/bottom, OK drops, Back cancels. Phone All channels: Rearrange → drag ≡ / "Top", saved on each change. Settings → Channel order resets. Playlist fix (my-bdix-playlist 09e77b4): foreign same-name channels no longer merged into NTV / Channel 24 / News 24 / Global TV / BTV. 78 tests pass; on CPH2269: Top + drag + restart persistence + reset verified, NTV plays the Bangladeshi channel.
- B1 brand: designer's adaptive icon (mipmaps + monochrome) and TV banner wired; old vector icon (drawable/ic_launcher*, drawable-anydpi-v26) and ic_launcher_bg removed; BrandArtTest now only checks the art is in place at the right sizes (never regenerates it). assembleDebug passes.
