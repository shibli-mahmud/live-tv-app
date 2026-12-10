# PROGRESS

## Questions for owner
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
