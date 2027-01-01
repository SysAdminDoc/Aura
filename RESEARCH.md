# Research — Aura

Date: 2027-01-01. Replaces all prior research.

Confidence labels: **Verified** (seen in the code, the tracker, or a primary page or API answer fetched on 2026-12-31 or 2027-01-01), **Likely** (strong inference or several sources, not reproduced), **Assumption** (needs an owner decision), **Needs live validation** (needs a phone or account test). Code paths are under `app/src/main/java/com/freevibe/` unless they start with another folder. Code was read at `7893a6d3` on `main`, which is v6.47.0 plus the unreleased December batch and the Pexels and Pixabay retirement.

## Executive Summary

Aura is a no-ads, no-account Android app that does wallpapers, video live wallpapers, ringtones and rotation in one place, and `main` is in better shape than any release: Reddit, Pexels and Pixabay are gone, Commons and Wallhaven carry the feeds, and Newest sorts by date. None of that has shipped or run on a phone. The two findings that are new since the 2026-12-31 pass are both about things Aura ships but doesn't control. Stability AI retired its whole image API on 2026-12-10, so the full build's AI generator fails every request while the README still offers it. And the yt-dlp file Aura bundles carries ISC and MIT code whose notices Aura's license screen doesn't show. The upstream risks from the last pass still stand: yt-dlp wants output names that end in `.%(ext)s`, and NewPipeExtractor has removed the audio stream call Aura's sound previews use.

Top opportunities, in order:

1. Check the December batch on a phone and release it, which closes #52 and #53 for users. ROADMAP P1. **Verified** in code, **Needs live validation**.
2. Retire the Stability AI generator. New P1. **Verified**.
3. Give yt-dlp's video download a file name that ends in `.%(ext)s`. ROADMAP P1. **Verified**.
4. Move to Gradle 9.9.4 and refresh the lock files, which clears the jackson advisories in the APK and the critical websocket-driver alert. ROADMAP P1. **Verified**.
5. Read more than the first page of YouTube sound results (#55). ROADMAP P1. **Verified**.
6. Move to NewPipeExtractor 0.27, which also lifts jsoup past a high-severity advisory. ROADMAP P2. **Verified**.
7. Show the license texts for the yt-dlp, Python and QuickJS payload. New P2. **Verified**.
8. Offer short Commons sound effects as notification sounds. ROADMAP P2. **Verified**.
9. Publish the current wallpaper to Muzei so Kolorette can follow it (#54). ROADMAP P2. **Needs live validation**.
10. Finish turning license terms into action limits. ROADMAP P1. **Verified**.

## Product Map

**Core workflows**
- Browse, search, filter and apply wallpapers to the home screen, lock screen or both, with separate crops per screen (`ui/screens/wallpapers/`, `service/WallpaperApplier.kt`).
- Browse or import videos, trim and crop them, then run one or a list as a live wallpaper (`ui/screens/videowallpapers/`, `service/VideoWallpaperService.kt`).
- Find, trim and set ringtones, notification sounds, alarms and contact ringtones (`ui/screens/sounds/`, `service/SoundApplier.kt`).
- Rotate wallpapers on a schedule or trigger, in order or shuffled, offline from saved pictures, with Undo and Next in the change notification (`service/AutoWallpaperWorker.kt`, `service/RotationChangeNotification.kt`).
- Keep favorites, collections, history, theme packs and backups, share collections as QR codes, and let Tasker or adb trigger rotation (`service/CollectionExporter.kt`, `service/TaskerActionReceiver.kt`).

**Personas**
- The customizer who changes looks often and wants fresh pictures without ads.
- The ringtone user who wants a known tune, or a short clean tone, in under a minute.
- The set-and-forget user who relies on rotation and the daily pick.
- The FOSS user who installs from GitHub or Obtainium and avoids Google services (`foss` flavor).

**Platforms and distribution**: Android 8.0 and later, target 37, `full` and `foss` flavors, GitHub releases with per-ABI APKs and a `SHA256SUMS` file. v6.47.0 (2026-12-06) had 751 downloads of the arm64 APK and 150 of the universal one by 2027-01-01. The repo has 67 stars and 6 forks.

**Integrations and data flows**: keyless catalogs (Commons, Wallhaven, Bing, NASA, Lemmy, user-added https servers), YouTube through NewPipeExtractor and a bundled yt-dlp, TikTok embeds, Firebase for community uploads (not live), Open-Meteo for weather, and in the full build a Stability AI generator that no longer works. What people saved from Pexels and Pixabay still loads from those hosts. Outbound hosts are listed in `docs/security/network-endpoints.json`. Library data stays on the phone.

## Competitive Landscape

| Product | Does well | Learn | Avoid |
| --- | --- | --- | --- |
| [Paperize](https://github.com/Anthonyy232/Paperize) | Fast local rotation. v5.0.0 (2027-01-01) adds folders as albums, ordered rotation with "Continue rotation from here", and a Quick Settings pause ([v5.0.0](https://github.com/Anthonyy232/Paperize/releases/tag/v5.0.0)) | "Tap the current Home or Lock wallpaper to see the full photo and copy its filename", which is the ROADMAP's "what's on each screen now" item. Aura already has ordered rotation (`schedulerShuffle`), shared pictures coming in (`service/ExternalMediaDispatcher.kt`) and a What's new notice | Its reset: "The new library starts empty and automatic changes are off" after the update. v5 also "requires Android 12 or newer" |
| [Peristyle](https://github.com/Hamza417/Peristyle) | Color dots on thumbnails and sorting by color ([v9.9.0](https://github.com/Hamza417/Peristyle/releases/tag/v9.9.0), 2026-12-25) | Users ask which wallpaper is on screen ([#343](https://github.com/Hamza417/Peristyle/issues/343)) | Building per-orientation sets for one request ([#348](https://github.com/Hamza417/Peristyle/issues/348)) |
| [Rift](https://github.com/dipesht16/Rift) | Different framing for lock and home that blends on unlock ([v2.1.7](https://github.com/dipesht16/Rift/releases/tag/v2.1.7)) | v2.1.10 (2026-12-29) tracks a wallpaper revision so a switch never mixes two wallpapers' layers, and tells Xiaomi users to pick "Set both" because the system picker ignores "Lock screen" alone ([v2.1.10](https://github.com/dipesht16/Rift/releases/tag/v2.1.10)) | Carrying two models for one effect. v2.1.9 pairs ML Kit's segmentation with Depth Anything V2 ([v2.1.9](https://github.com/dipesht16/Rift/releases/tag/v2.1.9)) |
| [UndeadWallpaper](https://github.com/maocide/UndeadWallpaper) | Video wallpapers with per-clip temperature, tint and hue ([changelog](https://github.com/maocide/UndeadWallpaper/blob/master/CHANGELOG.md)) | Passing the clip's frame rate to the surface | Video only |
| [WallForge](https://github.com/feiniaonn/WallForge) | A separate video or web wallpaper per screen on Android 14 and later ([v0.1.3](https://github.com/feiniaonn/WallForge/releases/tag/v0.1.3), 2026-12-31) | Every Aura crop still writes the same `live_wallpaper.mp4` (`ui/screens/videowallpapers/VideoCropScreen.kt:750`), which the ROADMAP's per-crop file item fixes | Web wallpapers and their attack surface |
| [doodle-android](https://github.com/patzly/doodle-android) | Live wallpapers where "Permanent animations (when tilting the device) are optional" and the parallax moves on page swipe ([README](https://raw.githubusercontent.com/patzly/doodle-android/main/README.md)) | Backs the ROADMAP item that holds Aura's parallax still under Remove animations | Its last release was v6.0.0 on 2024-10-31 |
| [WallYou](https://github.com/you-apps/WallYou) | Grid previews loaded at tile size ([v17.1](https://github.com/you-apps/WallYou/releases/tag/v17.1)) | Moved its sources into a shared library ([commit](https://github.com/you-apps/WallYou/commit/9a4a1175d443ded0a79129047d31413c0f67492e)) | Its code is GPL-3.0, and copying it into Aura's MIT source would change those files' license |
| [Muzei](https://github.com/muzei/muzei) | The source plugin system Kolorette and others read | Users want Muzei to feed other live wallpapers ([#900](https://github.com/muzei/muzei/issues/900), 2026-12-29) and to save the current picture ([#669](https://github.com/muzei/muzei/issues/669)) | A provider only Muzei can read ([MuzeiArtProvider.kt](https://github.com/muzei/muzei/blob/main/muzei-api/src/main/java/com/google/android/apps/muzei/api/provider/MuzeiArtProvider.kt)) |
| [KLWP and KWGT](https://docs.kustom.rocks/) | Widgets and wallpapers built from variables | Apps can push variables with `SEND_VAR` ([docs](https://docs.kustom.rocks/docs/developers/send_variables_broadcast/)) | Paid unlocks |
| [Zedge](https://investor.zedge.net/) | The biggest catalog of tones and wallpapers | Subscriptions rose 31 percent to about 1.4 million ([Q1 FY2027 script](https://irp.cdn-website.com/53275870/files/uploaded/SCRIPT.pdf)) | Paid items that can't be saved as files ([Reddit](https://old.reddit.com/r/androidapps/comments/1q7hnw8/zedge_wallpaper_cant_be_downloaded/nygo09k/)) |
| [Backdrops](https://www.backdrops.io/), [Walli](https://walliapp.com/), [Tapet](https://tapet.app/) | Original art packs, wallpapers that change "by the hour, with your battery", and patterns "designed by real human beings" | Tapet is the closest match to Aura's drawn patterns. Aura already has time-of-day tint and charging-only rotation | Subscriptions and paid unlocks. Users who left Zedge over AI art say Backdrops has it now too ([Reddit](https://old.reddit.com/r/androidapps/comments/1scu5cf/best_wallpaper_app_in_april_2026/oee5gtj/)) |
| [Panels](https://panels.art) | Artist wallpapers sold by subscription | It shut down on 2025-12-31 and published its code as [WallApp](https://github.com/panels-art/WallApp) under Apache 2.0, a reference for a Compose wallpaper app | A paid catalog that depends on one team staying together |
| Pixel, Android 17 QPR2 | An accent color slider and wallpapers that switch between light and dark ([9to5Google](https://9to5google.com/2026/11/10/android-17-qpr2-pixel/)) | The light and dark switch is a system picker feature with no new app API in the SDK 37.2 diff | Rebuilding what the phone already does |

**Nearby projects.** None of these is a phone wallpaper app, but each does one thing Aura could use.

| Project | What Aura can use |
| --- | --- |
| Frames and CandyBar dashboards | Publishers keep one JSON file with each picture's name, author and collections, so "you can add wallpapers without publishing an app update" ([template](https://raw.githubusercontent.com/jahirfiquitiva/dashboards-wikis/main/templates/Add-Wallpapers.md)). Aura's own source reader drops those fields. ROADMAP P3 |
| immich-photo-frame (MIT) | Picks albums from a home Immich server, "remembers your choice", and pans and zooms Ken Burns style ([README](https://raw.githubusercontent.com/dave-palt/immich-photo-frame/main/README.md), [license](https://api.github.com/repos/dave-palt/immich-photo-frame)). ROADMAP P3 for both |
| AerialViews | Reads pictures from "Samba, WebDAV or custom feeds" ([README](https://raw.githubusercontent.com/theothernt/AerialViews/master/README.md)) |
| WinDynamicDesktop | Times each theme by the sun's height, "from when the sun is 6 degrees below to 6 degrees above the horizon" ([wiki](https://github.com/t1m0thyj/WinDynamicDesktop/wiki/Creating-custom-themes)). ROADMAP P3 for the timing |
| Lively | Windows wallpapers that "Leverage Machine Learning inference" and play Shadertoy links ([README](https://raw.githubusercontent.com/lively-community/lively/core-separation/README.md)) |
| PyMusicLooper (MIT) | Finds "seamless loop points within any audio file" ([README](https://raw.githubusercontent.com/arkrow/PyMusicLooper/master/README.md), [license](https://api.github.com/repos/arkrow/PyMusicLooper)). ROADMAP P3 |
| wallpaper-engine-baker | Its "Generation checks loop seams, image quality, composition and hardware decoding" ([README](https://raw.githubusercontent.com/isshiki-works/wallpaper-engine-baker/main/README.md)). ROADMAP P3 for the seam check |
| RingtoneHaptics | Exports OGG ringtones with an `ANDROID_HAPTIC` channel that show up in the Pixel sound picker ([README](https://raw.githubusercontent.com/enslaved2die/RingtoneHaptics/main/README.md)). It's CC BY-NC-SA ([LICENSE](https://raw.githubusercontent.com/enslaved2die/RingtoneHaptics/main/LICENSE)), so Aura can learn the format but can't copy the code. Open Question 2 |

**What users say.** In the nine r/androidapps threads about Zedge read on 2026-12-31, AI art was the top complaint (four threads), followed by Backdrops going the same way (two). A commenter pointed out that "Wallhaven.cc explicitly bans AI art" ([comment](https://old.reddit.com/r/androidapps/comments/1qq0mup/got_a_good_wallpaper_app_that_doesnt_allow_ai/o2fyvdg/)), and another that Zedge's paid wallpapers can only be applied, never downloaded ([comment](https://old.reddit.com/r/androidapps/comments/1q7hnw8/zedge_wallpaper_cant_be_downloaded/nygo09k/)). Reddit search needs a login, so these counts come from a small sample. **Likely**.

**Developer and forum threads.** A Hacker News thread about Pixel ringtones says "the low frequencies are too much for the tiny pixel speakers" and that "every tone, except 103, has a pop noise early on in the playback" ([HN](https://hn.algolia.com/api/v1/items/43090182)). Another asks for alarms that "start w/ silent screen flash/vibration, wait 3 seconds, subtle beep" before the ringing ([HN](https://hn.algolia.com/api/v1/items/39658299)), and a third commenter writes "We've kept our phones on vibrate for a decade and a half now." ([HN](https://hn.algolia.com/api/v1/items/33427691)). On Lemmy, one person would buy "one wallpaper for $1 (or a pack of few for $3)" if 70 to 90 percent went to the artist ([Lemmy](https://lemmy.world/api/v3/comment/list?post_id=20148048&sort=Top&limit=50&max_depth=3)). Stack Overflow holds the platform traps. "Software rendering doesn't support RuntimeShader" ([SO](https://api.stackexchange.com/2.3/questions/77950965?site=stackoverflow&filter=withbody)). A light wallpaper needs a hint before the launcher switches to dark labels ([SO](https://api.stackexchange.com/2.3/questions/76708309?site=stackoverflow&filter=withbody)). A developer found `setActualDefaultRingtone` reaching "sim one" only ([SO](https://api.stackexchange.com/2.3/questions/70924295?site=stackoverflow&filter=withbody)), which is what a SIM with its own ringtone looks like, since the call sets the default. And an unanswered question from 2026-11-15 asks how to set a lock screen picture "without resetting the OEM lock screen style" ([SO](https://api.stackexchange.com/2.3/questions/80016822?site=stackoverflow&filter=withbody)). A Lobsters search turned up nothing on wallpaper or ringtone apps. The quotes are **Verified**. How common each problem is stays **Likely**.

## Reported Issues

**Open**

| Issue | Symptom | State |
| --- | --- | --- |
| [#55](https://github.com/SysAdminDoc/Aura/issues/55) (2026-12-13) | Ringtone and notification search returns very few results | ROADMAP P1. Paging is written and committed locally, not yet on `main` or tested |
| [#54](https://github.com/SysAdminDoc/Aura/issues/54) (2026-12-10) | Live wallpaper colors for Kolorette | ROADMAP P2 (Muzei). Kustom's `SEND_VAR` is a second route, in the ROADMAP's automation broadcast item |
| [#53](https://github.com/SysAdminDoc/Aura/issues/53) (2026-12-10) | Wallpapers stuck at the top of Newest | Fixed on `main` (Newest sorts by date), not released or checked on a phone |
| [#52](https://github.com/SysAdminDoc/Aura/issues/52) (2026-11-20) | Reddit wallpapers stopped | Fixed on `main` (Reddit retired, Commons first), not released or checked on a phone |
| [#50](https://github.com/SysAdminDoc/Aura/issues/50) (2026-11-11) | How to hide a wallpaper | Answered by the maintainer on 2026-12-06 with no reply since, so it's past the three day close |
| [#47](https://github.com/SysAdminDoc/Aura/issues/47) (2026-07-30) | More languages | The umbrella. Only `values` and `values-zh` exist. ROADMAP P3 for browser translation |

No pull requests are open and nothing new was filed since #55. The fork [Chloemlla/Aura](https://github.com/Chloemlla/Aura) is 158 commits ahead and 287 behind ([compare](https://api.github.com/repos/SysAdminDoc/Aura/compare/main...Chloemlla:Aura:main)). Its own `main` last changed on 2026-10-02, and its pushes since then copy Aura's `main` onto an `upstream` branch, most recently `7893a6d3` on 2027-01-01.

## Security, Privacy, and Reliability

**Broken now**
- **The AI generator. Verified.** Stability AI's release notes say that as of 2026-12-10 at 11:59 PM EST "every endpoint under /v2beta/stable-image" is retired and "Requests to these endpoints no longer succeed". The API "now focuses on audio" ([release notes](https://docs.stability.ai/release-notes)). Aura's full build posts to `v2beta/stable-image/generate/core` (`app/src/full/java/com/freevibe/data/remote/stability/StabilityAiApi.kt:19`), and the README still lists "Prompt-created wallpapers after the user accepts the disclosure and supplies a provider key". Anyone who turns it on gets an error. FOSS builds don't have it.

- **The weather wallpaper's shader presets. Likely, Needs live validation.** The weather engine draws on `holder.lockCanvas()` (`service/WeatherWallpaperService.kt:469`), a software canvas that can't run `RuntimeShader`, and a preset that throws falls back to a static gradient for good (`service/AgslShaderGallery.kt:200-211`). So on `main` the AGSL presets probably never animate. Noted on NX-1.

**Notices**
- **The yt-dlp payload. Verified.** yt-dlp's README at 2026.12.12 says "The zipimport Unix executable (`yt-dlp`) and release tarball (`yt-dlp.tar.gz`) contain" ISC-licensed code from meriyah and MIT-licensed code from astring ([README](https://raw.githubusercontent.com/yt-dlp/yt-dlp/2026.12.12/README.md)). Aura's bundled copy is that file: the `bundledPayloadSha256` in `docs/security/ytdlp-cve-policy.json` matches the `yt-dlp` line in the release's [SHA2-256SUMS](https://github.com/yt-dlp/yt-dlp/releases/download/2026.12.12/SHA2-256SUMS). The license screen lists yt-dlp as Unlicense only (`ui/screens/licenses/LicensesScreen.kt:62`). The two notices do travel inside the file, in `yt_dlp_ejs/yt/solver/lib.min.js`, but nowhere a user would read them. The same payload holds Python 3.12 with its bundled libraries and QuickJS (`libqjs.so`), and `docs/legal/native-compliance.md` already notes they "need version/source disclosure". The generated notices cover Maven coordinates only. The youtubedl-android entry links to yausername's repo, while Aura builds against JunkFood02's GPL-3.0 fork (`app/build.gradle.kts:436`), and `docs/legal/native-compliance.md:25-26` links yausername's tree for the same artifacts.

**Will break on the next upstream release** (carried from 2026-12-31, still true at `7893a6d3`)
- **yt-dlp video downloads. Verified.** Aura names the download `….mp4.pending` (`service/VideoWallpaperStorage.kt:307`) and passes it as `-o` (`ui/screens/videowallpapers/VideoDownloadActions.kt:179`). yt-dlp's README says a template that doesn't end in `.%(ext)s` "will bypass important security checks and lead to inconsistent behavior" ([PR 18277](https://github.com/yt-dlp/yt-dlp/pull/18277), merged 2026-12-17). ROADMAP P1.
- **NewPipeExtractor audio. Verified.** [PR 1568](https://github.com/TeamNewPipe/NewPipeExtractor/pull/1568), merged 2026-12-31, removes `StreamInfo.getAudioStreams()`, which `resolveNewPipeAudio` calls (`data/repository/YouTubeRepository.kt:477`). 0.27.3 (2026-12-30) still has it.
- **yt-dlp keeps moving.** YouTube fixes shipped in 2026.11.23, 2026.12.06 and 2026.12.12, and no release has followed since. ROADMAP P3 puts an Update action on the error messages.

**Libraries in the APK.** An OSV query over all 898 components in `gradle/verification-metadata.xml` found 15 with advisories. Three ship in the APK (they're in `docs/legal/dependency-notices.lock.json`):
- jackson-core and jackson-databind 2.18.9 (through youtubedl-android): [GHSA-p6pp-m3f8-5c89](https://github.com/advisories/GHSA-p6pp-m3f8-5c89) and [GHSA-wv8q-qhhj-9h54](https://github.com/advisories/GHSA-wv8q-qhhj-9h54), both fixed in 2.18.11, which the Gradle P1 already targets. **Verified**.
- jsoup 1.22.2 (through NewPipeExtractor 0.26.5): [GHSA-65r4-943x-97jj](https://github.com/advisories/GHSA-65r4-943x-97jj), high, fixed in 1.23.2. NewPipeExtractor 0.27.3 pins jsoup 1.24.1 ([libs.versions.toml](https://raw.githubusercontent.com/TeamNewPipe/NewPipeExtractor/v0.27.3/gradle/libs.versions.toml)), so the ROADMAP's NewPipe 0.27 item clears it. **Verified**.
- guava 33.3.1-android: [GHSA-xxph-c9ww-hj94](https://github.com/advisories/GHSA-xxph-c9ww-hj94) is about Java deserialization of Guava's hash maps, and Aura never deserializes Java-serialized data from outside. No item. **Likely**.
- The other twelve (Bouncy Castle 1.80.2, jdom2 2.0.6, httpclient 4.5.6, jose4j 0.9.5, commons-lang3 3.16.0, wire-runtime 6.4.0, okio 2.10.0, the JRE builds of guava and an old Kotlin Gradle plugin) are absent from the notices lock, so they sit on the build's own classpath and never ship. **Verified**.

**npm.** GitHub lists 44 open alerts: 14 on `functions/package-lock.json` and 30 on the root lock. The newest is a node-tar DoS ([GHSA-5vw7-xqq4-x9hg](https://github.com/advisories/GHSA-5vw7-xqq4-x9hg), 2026-12-29), root only, through firebase-tools. The functions pin firebase-functions 7.3.2 (`functions/package.json`), which still does `logger.warn("Request body is missing data.", req.body)` ([source](https://raw.githubusercontent.com/firebase/firebase-functions/v7.3.2/src/common/providers/https.ts)). 7.4.1 stops logging the body ([release](https://github.com/firebase/firebase-functions/releases/tag/v7.4.1)). The functions have never been deployed, so no body was logged. **Verified**.

**Firebase SDKs.** Aura is on BoM 34.17.0. Newer SDKs fix App Check token requests "that never completed when the AppCheckProvider didn't return a token" (App Check 20.1.1) and "truncated uploads that were reported as successful" (Storage 23.0.1) ([release notes](https://firebase.google.com/support/release-notes/android)). BoM 35.0.0 moved every library up a major version and removed only the ML model downloader, which Aura doesn't use. Uploads aren't live, since the project has no Storage bucket. **Verified**.

**Build range.** Kotlin 2.4.21's Gradle plugin is fully supported only up to Gradle 9.7.0 and AGP 9.3.1 ([Kotlin docs](https://kotlinlang.org/docs/gradle-configure-project.html)), and Aura runs AGP 9.5.0 on Gradle 9.8.2. Noted on the Gradle P1.

**Platform changes**
- Android 17 QPR2 reports Memory Limiter kills as `REASON_MEMORY_LIMITER` ([Android blog](https://developer.android.com/blog/posts/android-17-qpr-2-is-live-in-aosp)), while `service/AndroidMemoryLimiter.kt` matches the description text only. ROADMAP P3. **Needs live validation**.
- Android 18 Beta 2 came out on 2026-12-17. Its background memory limits, explicit share grants and the 2027 contacts access are on the ROADMAP. Its new HEIF to JPEG step in the Photo Picker is a user choice that needs "no code changes" ([release notes](https://developer.android.com/about/versions/18/release-notes)). **Verified**.

**Privacy**: no tracking, no crash SDK, careful backup exclusions, an opt-in automation receiver with a throttle. Retiring the generator also removes a user API key Aura keeps in the Keystore and one outbound host.

**Recovery and rollback**: yt-dlp updates keep the last good copy, rotation has Undo, history can restore, and backups cover the library. Retiring the generator has to keep every wallpaper it already made, with its AI label.

## Architecture Assessment

**Boundaries**
- The generator already sits behind a backend interface (`app/src/full/java/com/freevibe/data/repository/StabilityGeneratedWallpaperBackend.kt`, `app/src/full/java/com/freevibe/di/GeneratedWallpaperModule.kt`), with a FOSS stand-in in `app/src/foss/`. Retiring it means removing the backend, the screen, the settings and the key binding, while `AiWallpaperRepository.kt` and the AI label on saved items stay for what's already on the phone. That repository takes the backend in its constructor (`data/repository/AiWallpaperRepository.kt:34`), and Favorites and the root navigation call into it, so the saved-file side has to come apart from generation first.
- The license screen mixes 33 hand-written entries (`ui/screens/licenses/LicensesScreen.kt`) with generated Maven notices. Nothing checks the hand-written ones against the payloads, which is how yt-dlp's ISC and MIT parts and the fork's link slipped.
- `data/legal/ProviderCapability.kt` remains the right place for source decisions, and a Commons sound source belongs on the existing `WIKIMEDIA` entry.
- Success is recorded on the yt-dlp process, not on the file it produced (`VideoDownloadActions.kt:182-183`). The download should count as done only after `validatePreparedMotionFile` accepts the file.
- YouTube audio has two extractors with different futures. Keep `resolveNewPipeAudio` small so the next NewPipe release is a one-function change.

**Techniques worth borrowing**
- Loudness. EBU R 128 s1 adds a Maximum Short-term Loudness so short clips don't end up "overly dynamic" ([EBU](https://tech.ebu.ch/files/live/sites/tech/files/shared/r/r128s1.pdf)), and libebur128 "Implements M, S and I modes" along with true peak ([README](https://raw.githubusercontent.com/jiixyj/libebur128/master/README.md)). `service/AudioLevels.kt` measures integrated loudness and sample peaks only. ROADMAP P3.
- Theme colors. Material Color Utilities (Apache 2.0, [license](https://api.github.com/repos/material-foundation/material-color-utilities)) can "Rank colors for suitability for theming" ([README](https://raw.githubusercontent.com/material-foundation/material-color-utilities/main/README.md)), which is how the phone picks its seed. Aura's preview uses androidx.palette (`service/ColorExtractor.kt:88`). ROADMAP P3.
- Depth for the FOSS build. "Depth-Anything-V2-Small model is under the Apache-2.0 license" ([README](https://raw.githubusercontent.com/DepthAnything/Depth-Anything-V2/main/README.md)), and the family runs "from 25M to 1.3B params" ([paper](https://arxiv.org/abs/2406.09414)). In `foss`, where ML Kit's segmentation is a stub (`app/src/foss/java/com/google/mlkit/vision/segmentation/subject/SubjectSegmentation.kt`), it could bring back depth-driven parallax. Smart crop and depth portraits read a subject mask, which takes a segmentation model instead. Noted on the ML Kit P3.
- HDR on screen. Android shows an Ultra HDR picture at full range only after the window's color mode is set ([docs](https://developer.android.com/media/grow/ultra-hdr/display)), and Aura never sets it. ROADMAP P3.
- Gain maps as a hiding place. DRJanus puts a second picture in the gain map, and it "evades detection by all six tested commercial moderation services and nine vision-language models" ([arXiv 2611.25469](https://arxiv.org/abs/2611.25469)). A ROADMAP P3 checks whether Aura's uploads keep a gain map.
- The weather wallpaper's shaders. It draws on `holder.lockCanvas()` (`service/WeatherWallpaperService.kt:469`), a software canvas, and a preset that throws falls back to a static gradient for good (`service/AgslShaderGallery.kt:200-211`). Since "Software rendering doesn't support RuntimeShader" ([SO](https://api.stackexchange.com/2.3/questions/77950965?site=stackoverflow&filter=withbody)), the AGSL presets on `main` probably never animate. Noted on NX-1. **Likely**, **Needs live validation**.

**Refactor candidates**: `VideoWallpapersScreen.kt` (2,228 lines), `SoundsScreen.kt` (1,929) and `WallpapersScreen.kt` (1,922). The main source set has 366 Kotlin files, the flavors 30, and the unit tests 326.

**Test gaps**
- No test pins the yt-dlp options Aura passes, so the output name change would go unnoticed.
- No test ties the license screen to the bundled payload, so a yt-dlp update can change what the notices must say.
- Backup rules are checked by a contract test, not by a real backup and restore.

**Coverage check**
- Security, testing, docs, distribution, offline, migration and upgrades are covered above or by open ROADMAP items.
- Observability: per-source metrics, Rotation health and Diagnostics exist, and the Memory Limiter item keeps the kill count honest.
- Accessibility: the open TalkBack, large text and contrast items, plus the parallax item for Remove animations.
- Languages: #47, the widget messages item and the browser translation item.
- Plugins: Muzei publishing, the Muzei source ABI and the automation broadcast.
- Multi-user: left out on purpose. Aura is a single-user app on one phone.
- Ringtone apps: neither this pass nor the 2026-12-31 one found a maintained open-source ringtone editor. Ringdroid stopped after 2.7.4, and Zedge is the commercial reference.
- Foldables: Aura has no fold-aware code (no `WindowInfoTracker` or `FoldingFeature`), and nobody has reported a fold problem. The emulator pass on the ROADMAP now also sets wallpapers through a fold and an unfold.

## Rejected Ideas

- **Moving the generator to another image API**: Stability's API no longer makes images, AI art is the top complaint in the wallpaper threads read on 2026-12-31, and each provider would need its own terms review and key flow. The backend interface keeps it a one-class change if the owner wants it later.
- **Generated ringtones through Stable Audio 3.0**: it's the only thing Stability's API still sells ([release notes](https://docs.stability.ai/release-notes)), it costs credits, and it's the same AI content people are leaving other apps over.
- **Reusing Panels' WallApp code**: it's a Kotlin Multiplatform app with AdMob ads ([README](https://raw.githubusercontent.com/panels-art/WallApp/main/README.md)), so there's little Aura could lift.
- **Guava's deserialization advisory as an item**: Aura never reads Java-serialized data from outside.
- **More creators for the TikTok ringtone lead**: decided 2026-12-31 to keep one account (`data/repository/TikTokSoundRepository.kt:39`), since each creator is a rights question no API answers.
- **WallYou's shared source library**: GPL-3.0. Aura links two GPL-3.0 libraries (youtubedl-android, NewPipeExtractor) but keeps its own source MIT, and taking WallYou's sources into it would undo that.
- **Smithsonian Open Access as a default source**: it needs a key, and the demo key allows 10 requests.
- **NASA's media library for sounds**: mostly podcasts and launch feeds, with no license field.
- **ESA audio**: ESA's music isn't under CC BY, though its images and videos are ([ESA/Hubble](https://esahubble.org/copyright/)).
- **Commons' `Category:Ringtone`**: 21 files with mixed licenses, one GPL.
- **The hidden `vibration_uri` ringtone parameter**: it's not public API.
- **Audio-reactive wallpapers**: a wallpaper that listens to the microphone all day costs battery and trust ([ShaderEditor #214](https://github.com/markusfisch/ShaderEditor/issues/214)).
- **Sorting favorites by color and a life-calendar pattern**: one peer app and one Show HN. Revisit if an Aura user asks.
- **Carried forward from 2026-12-22**: a Reddit app registration, Unsplash (bars wallpaper apps), Openverse sounds (ten searches a day), Freesound (keys can't stay secret in an APK), Internet Archive "CC0" ringtones (uploader claims), Mastodon tags (no license field), PO tokens for Android and iOS clients (removed upstream), a "Hide AI" switch (Wallhaven's list has no AI flag), coins and subscriptions, JPEG XL, orientation folders and linked pairs.

- **A learned quality score for the feeds** ([arXiv 2408.17057](https://arxiv.org/abs/2408.17057), [arXiv 2409.01212](https://arxiv.org/abs/2409.01212)): a model in the APK to demote a few blurry Lemmy and own-source posts, while `ui/screens/wallpapers/WallpaperFeedQuality.kt` already flags low-resolution pictures. Revisit if people report blurry feeds.
- **On-device 2x upscaling** ([arXiv 2303.04336](https://arxiv.org/abs/2303.04336)): the paper describes an architecture, this pass found no packaged Android model to ship, and the resolution hint already warns about small pictures.
- **PDQ hashes in place of dHash** ([PDQ](https://raw.githubusercontent.com/meta/ThreatExchange/main/pdq/README.md)): its quality score would stop featureless pictures from matching each other, but nobody has reported a wrong match from the dHash in `service/WallpaperContentFingerprints.kt`.
- **A warning that a lock screen picture resets the phone maker's clock style**: the only source is an unanswered question ([SO](https://api.stackexchange.com/2.3/questions/80016822?site=stackoverflow&filter=withbody)). It needs a check on a Samsung first.
- **A "support this artist" link**: creator profiles already carry a website link (`data/model/CreatorProfileUpdate.kt`) that can point at a tip page, and Aura stays out of payments.
- **Importing WinDynamicDesktop themes** ([README](https://raw.githubusercontent.com/t1m0thyj/WinDynamicDesktop/main/README.md)): many are Apple's pictures, which would leave the license question with each user. The sun timing went in as its own item.
- **Dark text hints for the weather wallpaper**: all six shader presets are dark (`service/AgslShaderGallery.kt:77-171`), and Android's three-color constructor already sets `HINT_SUPPORTS_DARK_THEME` for a dark primary ([WallpaperColors.java](https://raw.githubusercontent.com/aosp-mirror/platform_frameworks_base/android-12.0.0_r1/core/java/android/app/WallpaperColors.java)), so a dark-text hint would never fire. Revisit if a light preset ships.
- **A separate gentle start ringtone preset**: it's the haptic question plus a long fade-in, so it waits on Open Question 2.
- **Dead ends**: Ringdroid, whose README's last release note is for 2.7.4 ([README](https://raw.githubusercontent.com/google/ringdroid/master/README.md)). Variety's quotes overlay ([README](https://raw.githubusercontent.com/varietywalls/variety/master/README.md)), and its Content-Disposition fix ([0.9.3](https://api.github.com/repos/varietywalls/variety/releases/tags/0.9.3)), which doesn't apply because Aura never reads that header. Lively's Shadertoy links, which are desktop GLSL and would need porting to AGSL. WallFlow, which "Supports wallhaven.cc and Reddit" ([README](https://raw.githubusercontent.com/ammargitham/WallFlow/main/README.md)) and hasn't changed since 2023. Palette-Cycle ([list](https://raw.githubusercontent.com/offa/android-foss/master/README.md), [README](https://raw.githubusercontent.com/ManApart/palette-cycle/master/readme.md)), whose art comes from someone else's demos. Peristyle's trigger intent ([README](https://raw.githubusercontent.com/Hamza417/Peristyle/master/README.md)), Dark Mode Live Wallpaper's theme switch ([README](https://raw.githubusercontent.com/cvzi/darkmodewallpaper/main/README.md)) and phones without live wallpapers ([HN](https://hn.algolia.com/api/v1/items/45657059)), which Aura already handles in `service/TaskerActionReceiver.kt`, `service/SystemThemeListener.kt` and `ui/LiveWallpaperLauncher.kt:163`. The light-sensor dark mode switch ([list](https://raw.githubusercontent.com/pcqpcq/open-source-android-apps/master/categories/personalization.md)), which is system theming. GenCrop ([arXiv 2312.12080](https://arxiv.org/abs/2312.12080)), which has no mobile model. ColorBlendr, which needs root, Shizuku or wireless ADB ([README](https://raw.githubusercontent.com/Mahmud0808/ColorBlendr/master/README.md)). And awesome-audio-dsp, which "has moved to Codeberg" ([README](https://raw.githubusercontent.com/BillyDM/awesome-audio-dsp/main/README.md)) and lists no loudness tools.
- **Live wallpaper liveness fixes from Stack Overflow** ([SO](https://api.stackexchange.com/2.3/questions/73521644?site=stackoverflow&filter=withbody), [SO](https://api.stackexchange.com/2.3/questions/79349823?site=stackoverflow&filter=withbody)): `service/LiveWallpaperLiveness.kt` and its monitor already cover them.

## Sources

All read on 2026-12-31 or 2027-01-01.

**Platform and vendor docs**
- https://developer.android.com/about/versions/18/release-notes
- https://developer.android.com/blog/posts/android-17-qpr-2-is-live-in-aosp
- https://developer.android.com/media/grow/ultra-hdr/display
- https://developer.android.com/reference/android/media/RingtoneManager
- https://developer.android.com/jetpack/androidx/releases/core
- https://raw.githubusercontent.com/aosp-mirror/platform_frameworks_base/android-12.0.0_r1/core/java/android/app/WallpaperColors.java
- https://api.muzei.co/reference/index.html
- https://firebase.google.com/support/release-notes/android
- https://kotlinlang.org/docs/gradle-configure-project.html
- https://docs.stability.ai/release-notes
- https://docs.kustom.rocks/docs/developers/send_variables_broadcast/
- https://tech.ebu.ch/files/live/sites/tech/files/shared/r/r128s1.pdf
- https://9to5google.com/2026/11/10/android-17-qpr2-pixel/

**Upstream libraries Aura ships**
- https://raw.githubusercontent.com/yt-dlp/yt-dlp/2026.12.12/README.md
- https://github.com/yt-dlp/yt-dlp/releases/download/2026.12.12/SHA2-256SUMS
- https://github.com/yt-dlp/yt-dlp/pull/18277
- https://github.com/TeamNewPipe/NewPipeExtractor/pull/1568
- https://raw.githubusercontent.com/TeamNewPipe/NewPipeExtractor/v0.27.3/gradle/libs.versions.toml
- https://github.com/firebase/firebase-functions/releases/tag/v7.4.1
- https://raw.githubusercontent.com/firebase/firebase-functions/v7.3.2/src/common/providers/https.ts
- https://dl.google.com/android/maven2/com/google/firebase/firebase-bom/maven-metadata.xml
- https://github.com/zxing/zxing/releases/tag/zxing-3.6.0
- https://github.com/Kotlin/kotlinx.serialization/releases/tag/v1.13.0
- https://repo1.maven.org/maven2/io/mockk/mockk/maven-metadata.xml

**Security advisories**
- https://github.com/advisories/GHSA-p6pp-m3f8-5c89
- https://github.com/advisories/GHSA-wv8q-qhhj-9h54
- https://github.com/advisories/GHSA-65r4-943x-97jj
- https://github.com/advisories/GHSA-xxph-c9ww-hj94
- https://github.com/advisories/GHSA-5vw7-xqq4-x9hg

**Competing and peer apps**
- https://github.com/Anthonyy232/Paperize/releases/tag/v5.0.0
- https://raw.githubusercontent.com/Anthonyy232/Paperize/main/README.md
- https://github.com/Hamza417/Peristyle/releases/tag/v9.9.0
- https://github.com/Hamza417/Peristyle/issues/343
- https://github.com/Hamza417/Peristyle/issues/348
- https://raw.githubusercontent.com/Hamza417/Peristyle/master/README.md
- https://github.com/dipesht16/Rift/releases/tag/v2.1.7
- https://github.com/dipesht16/Rift/releases/tag/v2.1.9
- https://github.com/dipesht16/Rift/releases/tag/v2.1.10
- https://github.com/maocide/UndeadWallpaper/blob/master/CHANGELOG.md
- https://github.com/feiniaonn/WallForge/releases/tag/v0.1.3
- https://raw.githubusercontent.com/patzly/doodle-android/main/README.md
- https://github.com/you-apps/WallYou/releases/tag/v17.1
- https://github.com/you-apps/WallYou/commit/9a4a1175d443ded0a79129047d31413c0f67492e
- https://github.com/muzei/muzei/blob/main/muzei-api/src/main/java/com/google/android/apps/muzei/api/provider/MuzeiArtProvider.kt
- https://github.com/muzei/muzei/issues/900
- https://github.com/muzei/muzei/issues/669
- https://raw.githubusercontent.com/panels-art/WallApp/main/README.md
- https://panels.art
- https://www.backdrops.io/
- https://walliapp.com/
- https://tapet.app/
- https://investor.zedge.net/
- https://irp.cdn-website.com/53275870/files/uploaded/SCRIPT.pdf

**Nearby projects and lists**
- https://raw.githubusercontent.com/jahirfiquitiva/dashboards-wikis/main/templates/Add-Wallpapers.md
- https://raw.githubusercontent.com/dave-palt/immich-photo-frame/main/README.md
- https://api.github.com/repos/dave-palt/immich-photo-frame
- https://raw.githubusercontent.com/immich-app/immich/v2.0.0/server/src/controllers/album.controller.ts
- https://raw.githubusercontent.com/immich-app/immich/v2.0.0/server/src/controllers/asset-media.controller.ts
- https://raw.githubusercontent.com/theothernt/AerialViews/master/README.md
- https://github.com/t1m0thyj/WinDynamicDesktop/wiki/Creating-custom-themes
- https://raw.githubusercontent.com/t1m0thyj/WinDynamicDesktop/main/README.md
- https://raw.githubusercontent.com/lively-community/lively/core-separation/README.md
- https://raw.githubusercontent.com/arkrow/PyMusicLooper/master/README.md
- https://api.github.com/repos/arkrow/PyMusicLooper
- https://raw.githubusercontent.com/isshiki-works/wallpaper-engine-baker/main/README.md
- https://raw.githubusercontent.com/enslaved2die/RingtoneHaptics/main/README.md
- https://raw.githubusercontent.com/enslaved2die/RingtoneHaptics/main/LICENSE
- https://raw.githubusercontent.com/jiixyj/libebur128/master/README.md
- https://raw.githubusercontent.com/material-foundation/material-color-utilities/main/README.md
- https://api.github.com/repos/material-foundation/material-color-utilities
- https://raw.githubusercontent.com/DepthAnything/Depth-Anything-V2/main/README.md
- https://raw.githubusercontent.com/meta/ThreatExchange/main/pdq/README.md
- https://raw.githubusercontent.com/google/ringdroid/master/README.md
- https://raw.githubusercontent.com/varietywalls/variety/master/README.md
- https://api.github.com/repos/varietywalls/variety/releases/tags/0.9.3
- https://raw.githubusercontent.com/ammargitham/WallFlow/main/README.md
- https://raw.githubusercontent.com/ManApart/palette-cycle/master/readme.md
- https://raw.githubusercontent.com/offa/android-foss/master/README.md
- https://raw.githubusercontent.com/cvzi/darkmodewallpaper/main/README.md
- https://raw.githubusercontent.com/pcqpcq/open-source-android-apps/master/categories/personalization.md
- https://raw.githubusercontent.com/Mahmud0808/ColorBlendr/master/README.md
- https://raw.githubusercontent.com/BillyDM/awesome-audio-dsp/main/README.md
- https://raw.githubusercontent.com/BlizzardAn225/HyperOS3ScrollSetter/main/README.md
- https://raw.githubusercontent.com/timschneeb/awesome-shizuku/master/README.md
- https://github.com/markusfisch/ShaderEditor/issues/214
- https://esahubble.org/copyright/

**Papers**
- https://arxiv.org/abs/2611.25469
- https://arxiv.org/abs/2406.09414
- https://arxiv.org/abs/2408.17057
- https://arxiv.org/abs/2409.01212
- https://arxiv.org/abs/2303.04336
- https://arxiv.org/abs/2312.12080

**Community**
- https://hn.algolia.com/api/v1/items/43090182
- https://hn.algolia.com/api/v1/items/39658299
- https://hn.algolia.com/api/v1/items/33427691
- https://hn.algolia.com/api/v1/items/45657059
- https://lemmy.world/api/v3/comment/list?post_id=20148048&sort=Top&limit=50&max_depth=3
- https://api.stackexchange.com/2.3/questions/77950965?site=stackoverflow&filter=withbody
- https://api.stackexchange.com/2.3/questions/76708309?site=stackoverflow&filter=withbody
- https://api.stackexchange.com/2.3/questions/70924295?site=stackoverflow&filter=withbody
- https://api.stackexchange.com/2.3/questions/80016822?site=stackoverflow&filter=withbody
- https://api.stackexchange.com/2.3/questions/71414373?site=stackoverflow&filter=withbody
- https://api.stackexchange.com/2.3/questions/73521644?site=stackoverflow&filter=withbody
- https://api.stackexchange.com/2.3/questions/79349823?site=stackoverflow&filter=withbody
- https://old.reddit.com/r/androidapps/comments/1q7hnw8/zedge_wallpaper_cant_be_downloaded/nygo09k/
- https://old.reddit.com/r/androidapps/comments/1qq0mup/got_a_good_wallpaper_app_that_doesnt_allow_ai/o2fyvdg/
- https://old.reddit.com/r/androidapps/comments/1scu5cf/best_wallpaper_app_in_april_2026/oee5gtj/

**Aura's tracker**
- https://github.com/SysAdminDoc/Aura/issues/47
- https://github.com/SysAdminDoc/Aura/issues/50
- https://github.com/SysAdminDoc/Aura/issues/52
- https://github.com/SysAdminDoc/Aura/issues/53
- https://github.com/SysAdminDoc/Aura/issues/54
- https://github.com/SysAdminDoc/Aura/issues/55
- https://api.github.com/repos/SysAdminDoc/Aura/compare/main...Chloemlla:Aura:main

## Open Questions

1. **Retire the AI generator or move it to another provider?** Recommend: retire it (ROADMAP P1 has the reasons). It changes what the full build offers, so it needs the owner's yes.
2. **Is a ringtone with a haptic track worth building?** Android plays an `ANDROID_HAPTIC` channel in an OGG ringtone on phones that support it, and RingtoneHaptics already makes such files for the Pixel sound picker. Aura has the pieces: the OGG writer (`service/AudioTrimmer.kt`, `service/OggComments.kt`) and vibration patterns that only play in preview today (`service/SoundVibration.kt`). A gentle start preset (silence, a buzz, then a long fade-in) would build on the same file. Recommend: test one file on a Galaxy and a Pixel before filing an item, because support depends on the phone. **Needs live validation**.
