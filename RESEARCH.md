# Research — Aura

Date: 2026-12-31 — replaces all prior research.

Confidence labels: **Verified** (seen in the code, the tracker, or a live request or primary page on 2026-12-31), **Likely** (strong inference or several sources, not reproduced), **Assumption** (needs an owner decision), **Needs live validation** (needs a phone or account test). Code paths are under `app/src/main/java/com/freevibe/` unless they start with another folder. Code was read at `942735db` on `main`, 76 commits past v6.47.0.

## Executive Summary

The supply problems from the 2026-12-22 pass are fixed on `main` at `942735db`. Reddit is retired, Commons fills Popular, Wallhaven is on, NASA moved to its new endpoint and old yt-dlp copies get replaced at first start. None of it has run on a phone or shipped, so v6.47.0 users still have the broken feeds. The new risks are upstream. yt-dlp has started deprecating the kind of output name Aura uses for video downloads, and NewPipeExtractor merged a change today that removes the audio stream call Aura's sound previews use. Both break quietly when the next release lands. On the opportunity side, the only licensed sounds in Aura are the bundled Originals, and Commons has hundreds of short CC BY sound effects that would fill the notification sound gap people complain about.

Top opportunities, in order:

1. Check the December batch on a phone and release it (#52, #53). **Verified** in code, **Needs live validation**.
2. Give yt-dlp's video download a file name that ends in `.%(ext)s`. **Verified**.
3. Stay on NewPipeExtractor 0.27.x until the audio stream call moves to its replacement. **Verified**.
4. Move to Gradle 9.9.4 and refresh the lock files, which clears all nine websocket-driver alerts, the critical one included. **Verified**.
5. Read more than the first page of YouTube sound results (#55). Half written on `refs/wip/aura-drain-sound`. **Verified**.
6. Settle Pexels and Pixabay, whose terms bar wallpaper apps. **Verified** terms, owner decision.
7. Offer short Commons sound effects as notification sounds. **Verified**.
8. Publish the current wallpaper to Muzei, with Kustom's variable broadcast as a second route (#54). **Needs live validation**.
9. Finish the license action limits. A fork already wrote the localized reasons. **Verified**.
10. Count Memory Limiter kills by the exit reason Android 17 QPR2 added. **Verified** in docs, **Needs live validation**.

## Product Map

**Core workflows**
- Browse, search, filter and apply wallpapers to the home screen, lock screen or both, with separate crops per screen (`ui/screens/wallpapers/`, `service/WallpaperApplier.kt`).
- Browse or import videos, trim and crop them, then run one or a list as a live wallpaper (`ui/screens/videowallpapers/`, `service/VideoWallpaperService.kt`).
- Find, trim and set ringtones, notification sounds, alarms and contact ringtones (`ui/screens/sounds/`, `service/SoundApplier.kt`).
- Rotate wallpapers on a schedule or trigger, offline from saved pictures, with Undo and Next in the change notification (`service/AutoWallpaperWorker.kt`, `service/RotationChangeNotification.kt`).
- Keep favorites, collections, history, theme packs and backups, and let Tasker or adb trigger rotation (`service/TaskerActionReceiver.kt`).

**Personas**
- The customizer who changes looks often and wants fresh pictures without ads.
- The ringtone user who wants a known tune, or a short clean tone, in under a minute.
- The set-and-forget user who relies on rotation and the daily pick.
- The FOSS user who installs from GitHub or Obtainium and avoids Google services (`foss` flavor).

**Platforms and distribution**: Android 8.0 and later, target 37, `full` and `foss` flavors, GitHub releases with per-ABI APKs and a `SHA256SUMS` file. v6.47.0 (2026-12-06) had 722 downloads of the arm64 APK by 2026-12-31. The repo has 67 stars and 6 forks.

**Integrations and data flows**: keyless catalogs (Commons, Wallhaven, Bing, NASA, Lemmy, user-added https servers), user-key catalogs (Pexels, Pixabay), YouTube through NewPipeExtractor and yt-dlp, TikTok embeds, Firebase for community uploads (not live), Open-Meteo for weather. Outbound hosts are listed in `docs/security/network-endpoints.json`. Library data stays on the phone.

## Competitive Landscape

| Product | Does well | Learn | Avoid |
| --- | --- | --- | --- |
| [Paperize](https://github.com/Anthonyy232/Paperize) | Fast local rotation. With 50,000 photos, the median queue refill fell from 2.22 s to 2.4 ms ([PR 681](https://github.com/Anthonyy232/Paperize/pull/681)) | Folders as albums and rotation by name or date ([PR 681](https://github.com/Anthonyy232/Paperize/pull/681)), plus dragging the visible part of a wide picture ([PR 668](https://github.com/Anthonyy232/Paperize/pull/668)) | Copying its "may arrive late" notice ([PR 671](https://github.com/Anthonyy232/Paperize/pull/671)), since Aura's Rotation health screen already covers it |
| [Peristyle](https://github.com/Hamza417/Peristyle) | Color dots on thumbnails and sorting by color ([v9.9.0](https://github.com/Hamza417/Peristyle/releases/tag/v9.9.0), 2026-12-25) | Users ask which wallpaper is on screen ([#343](https://github.com/Hamza417/Peristyle/issues/343)) | Building per-orientation sets for one request ([#348](https://github.com/Hamza417/Peristyle/issues/348)) |
| [UndeadWallpaper](https://github.com/maocide/UndeadWallpaper) | Video wallpapers with per-clip temperature, tint and hue ([changelog](https://github.com/maocide/UndeadWallpaper/blob/master/CHANGELOG.md), 2026-12-29) | Passing the clip's frame rate to the surface | Video only |
| [WallForge](https://github.com/feiniaonn/WallForge) | A separate video or web wallpaper per screen on Android 14 and later ([v0.1.3](https://github.com/feiniaonn/WallForge/releases/tag/v0.1.3), 2026-12-31) | Aura's engine keeps each screen's described file on Android 16 (`service/VideoWallpaperService.kt:181-202`), but every crop writes the same `live_wallpaper.mp4` (`ui/screens/videowallpapers/VideoCropScreen.kt:750`) | Web wallpapers and their attack surface |
| [Rift](https://github.com/dipesht16/Rift) | Different framing for lock and home that blends on unlock ([v2.1.7](https://github.com/dipesht16/Rift/releases/tag/v2.1.7)) | Aura already has split crops | Depth models in a wallpaper app ([v2.1.9](https://github.com/dipesht16/Rift/releases/tag/v2.1.9)) |
| [WallYou](https://github.com/you-apps/WallYou) | Grid previews loaded at tile size ([v17.1](https://github.com/you-apps/WallYou/releases/tag/v17.1)) | Moved its sources into a shared library ([commit](https://github.com/you-apps/WallYou/commit/9a4a1175d443ded0a79129047d31413c0f67492e)) | Its code is GPL-3.0, so Aura (MIT) can't take it |
| [Muzei](https://github.com/muzei/muzei) | The source plugin system Kolorette and others read | Users want Muzei to feed other live wallpapers ([#900](https://github.com/muzei/muzei/issues/900), 2026-12-29) and to save the current picture ([#669](https://github.com/muzei/muzei/issues/669), 11 reactions) | A provider only Muzei can read ([MuzeiArtProvider.kt](https://github.com/muzei/muzei/blob/main/muzei-api/src/main/java/com/google/android/apps/muzei/api/provider/MuzeiArtProvider.kt)) |
| [KLWP and KWGT](https://docs.kustom.rocks/) | Widgets and wallpapers built from variables | Apps can push variables with `SEND_VAR` ([docs](https://docs.kustom.rocks/docs/developers/send_variables_broadcast/)), and 3.83 fixed Samsung wallpaper colors ([changelog](https://docs.kustom.rocks/docs/downloads/changelog-klwp/)) | Paid unlocks |
| [Zedge](https://investor.zedge.net/) | The biggest catalog of tones and wallpapers | Subscriptions rose 31 percent to about 1.4 million ([Q1 FY2027 script](https://irp.cdn-website.com/53275870/files/uploaded/SCRIPT.pdf)), and it now runs an AI data business ([investor page](https://investor.zedge.net/)) | Paid items that can't be saved as files ([Reddit](https://old.reddit.com/r/androidapps/comments/1q7hnw8/zedge_wallpaper_cant_be_downloaded/nygo09k/)) |
| [Backdrops](https://www.backdrops.io/) | Original art in paid packs | Users who left Zedge over AI art say Backdrops has it now too ([Reddit](https://old.reddit.com/r/androidapps/comments/1scu5cf/best_wallpaper_app_in_april_2026/oee5gtj/)) | Selling "original" while the feed fills with AI |
| [Walli](https://walliapp.com/) | Wallpapers that change "by the hour, with your battery" | Aura already has time-of-day tint and charging-only rotation | Subscriptions |
| [Tapet](https://tapet.app/) | Patterns "designed by real human beings", drawn at the screen's exact size | The closest match to Aura's drawn patterns, sold as not AI | Paid unlocks |
| Pixel, Android 17 QPR2 | An accent color slider and wallpapers that switch between light and dark ([9to5Google](https://9to5google.com/2026/11/10/android-17-qpr2-pixel/), [Android blog](https://developer.android.com/blog/posts/android-17-qpr-2-is-live-in-aosp)) | The light and dark switch is a system picker feature with no new app API in the SDK 37.2 diff | Rebuilding what the phone already does |

**What users say in 2026.** In the nine r/androidapps threads about Zedge read for this pass, AI art was the top complaint (four threads), followed by Backdrops going the same way (two). One wanted phone makers' own sounds ([1s9lktl](https://old.reddit.com/comments/1s9lktl/)), and one was tired of "long and boring tones" ([1q234vl](https://old.reddit.com/comments/1q234vl/)). A commenter pointed out that Wallhaven bans AI art ([comment](https://old.reddit.com/r/androidapps/comments/1qq0mup/got_a_good_wallpaper_app_that_doesnt_allow_ai/o2fyvdg/)), and another warned that "any app that allows user uploads is probably going to be crawling with AI now" ([comment](https://old.reddit.com/r/androidapps/comments/1qq0mup/got_a_good_wallpaper_app_that_doesnt_allow_ai/o2i8mew/)). Reddit search needed a login and the archives were down, so these counts come from a small sample. **Likely**.

## Reported Issues

**Open**

| Issue | Symptom | State |
| --- | --- | --- |
| [#55](https://github.com/SysAdminDoc/Aura/issues/55) (2026-12-13) | Ringtone and notification search returns very few results | Paging is half written on `refs/wip/aura-drain-sound` and never compiled. ROADMAP P1 |
| [#54](https://github.com/SysAdminDoc/Aura/issues/54) (2026-12-10) | Live wallpaper colors for Kolorette | ROADMAP P2. Kustom's `SEND_VAR` is a second route for Kustom users |
| [#53](https://github.com/SysAdminDoc/Aura/issues/53) (2026-12-10) | Wallpapers stuck at the top of Newest | Fixed on `main` (Newest sorts by date), not released or checked on a phone |
| [#52](https://github.com/SysAdminDoc/Aura/issues/52) (2026-11-20) | Reddit wallpapers stopped | Fixed on `main` (Reddit retired, Commons first), not released or checked on a phone |
| [#50](https://github.com/SysAdminDoc/Aura/issues/50) | How to hide a wallpaper | Answered by the maintainer on 2026-12-06 with no reply since, so it qualifies for the three day close |
| [#47](https://github.com/SysAdminDoc/Aura/issues/47) | More languages | The umbrella. Only `values` and `values-zh` exist |

No pull requests are open. The fork [Chloemlla/Aura](https://github.com/Chloemlla/Aura) is 158 commits ahead and MIT. Its [684b319](https://github.com/Chloemlla/Aura/commit/684b31981bbb74265887ef0f1a18e6a2e3e2b187) (2026-09-02) puts localized reasons on license-blocked actions, which is the open part of a ROADMAP P1.

## Security, Privacy, and Reliability

**Breaks quietly on the next upstream release**
- **yt-dlp video downloads. Verified.** Aura names the download `….mp4.pending` (`service/VideoWallpaperStorage.kt:307`) and passes it as `-o` (`ui/screens/videowallpapers/VideoDownloadActions.kt:179`). yt-dlp's README now says a template that doesn't end in `.%(ext)s` "will bypass important security checks and lead to inconsistent behavior", and that later versions "may" add the extension themselves ([README](https://github.com/yt-dlp/yt-dlp/blob/master/README.md); [PR 18277](https://github.com/yt-dlp/yt-dlp/pull/18277), merged 2026-12-17). The bundled 2026.12.12 predates it. When it lands, the file goes elsewhere, and `recordExtractionSuccess()` at line 183 has already run.
- **NewPipeExtractor audio. Verified.** [PR 1568](https://github.com/TeamNewPipe/NewPipeExtractor/pull/1568), merged 2026-12-31, removes `StreamInfo.getAudioStreams()` to make room for YouTube's SABR protocol. `resolveNewPipeAudio` calls it (`data/repository/YouTubeRepository.kt:477`). 0.27.3 (2026-12-30) still has it.
- **yt-dlp keeps moving.** YouTube fixes shipped in 2026.11.23, 2026.12.06 and 2026.12.12. Format 18 is fading ([#18337](https://github.com/yt-dlp/yt-dlp/issues/18337)), and a maintainer notes YouTube is harder on IPv6 addresses ([#18226](https://github.com/yt-dlp/yt-dlp/issues/18226)). Aura's error messages already point at the update row in Settings, but only as text. **Verified**.

**Supply chain** (GitHub lists 44 open alerts, all in npm lock files)
- `functions/package-lock.json` has 14 (1 critical, 7 high). Nine are websocket-driver 0.7.5, all fixed by 0.8.3. It comes through firebase-admin 13.10.0, `@firebase/database` and faye-websocket 0.11.4, which accepts `websocket-driver >=0.5.1`, so a lock refresh is enough. The advisories are about servers parsing frames, and Firebase uses it as a client, so reach is low ([GHSA-v36f-rjg3-3v46](https://github.com/advisories/GHSA-v36f-rjg3-3v46), [GHSA-7487-9gcw-9w8w](https://github.com/advisories/GHSA-7487-9gcw-9w8w)). **Likely** on reach, **Verified** on the fix. The functions have never been deployed.
- The root `package-lock.json` has 30 (1 critical, 21 high), mostly `tar` below 8 through firebase-tools 15.34.2. firebase-tools 16.0.1 is out.
- Gradle 9.8.2 and jackson 2.18.9 are covered by the ROADMAP P1 ([GHSA-cxp5-3px4-pw24](https://github.com/advisories/GHSA-cxp5-3px4-pw24) is fixed in 2.18.11, and jackson-core [GHSA-p6pp-m3f8-5c89](https://github.com/advisories/GHSA-p6pp-m3f8-5c89) also reaches 2.18.9). jsoup 1.22.2 comes through NewPipeExtractor 0.26.5.
- Kotlin 2.4.21's Gradle plugin is fully supported only up to Gradle 9.7.0 and AGP 9.3.1 ([Kotlin docs](https://kotlinlang.org/docs/gradle-configure-project.html)). Aura runs AGP 9.5.0 on Gradle 9.8.2, outside the tested range, and 2.5.0 doesn't cover it either. AGP 9.5 needs Gradle 9.6.0 or later ([AGP 9.5 notes](https://developer.android.com/build/releases/agp-9-5-0-release-notes)).
- Aura is on Firebase BoM 34.17.0. Version 35.3.0 (2026-12-09) has a Storage fix for "truncated uploads that were reported as successful" ([release notes](https://firebase.google.com/support/release-notes/android)). Aura uploads through `putFile` and `putBytes` (`data/repository/UploadRepository.kt:150`, `data/repository/WallpaperUploadRepository.kt:147`). Uploads aren't live, since the project has no Storage bucket.

**Platform changes**
- Android 17 QPR2 (SDK 37.2, 2026-12-03) reports Memory Limiter kills as `REASON_MEMORY_LIMITER`, where 37.0 and 37.1 used `REASON_OTHER` with "MemoryLimiter:AnonSwap" in the description ([Android blog](https://developer.android.com/blog/posts/android-17-qpr-2-is-live-in-aosp)). `service/AndroidMemoryLimiter.kt` matches the description only, on purpose. **Needs live validation** to see whether 37.2 keeps the text.
- The same release delivers self-broadcasts in-process and drops them if the process dies. Aura's only one (`data/local/PreferencesManager.kt:778`) follows a preference write, so a lost broadcast loses nothing. **Verified**.
- Android 18 doesn't send `TRIM_MEMORY_UI_HIDDEN` while a foreground service keeps the process alive ([features and changes](https://developer.android.com/about/versions/18/features-and-changes)). Aura has no `onTrimMemory` or `ComponentCallbacks2` of its own. Covered by a note on the ROADMAP's Android 18 item.
- Contact ringtones need the 2027 contacts access, and share intents need explicit read grants. Both are on the ROADMAP.

**Privacy**: no tracking, no crash SDK, careful backup exclusions, an opt-in automation receiver with a throttle. The new "tell automation apps" item would broadcast what's applied to any app that listens, so it has to stay off by default and say so.

**Recovery and rollback**: yt-dlp updates keep the last good copy, rotation has Undo, history can restore, and backups cover the library. The open gap is still the default ringtone that the phone resets (ROADMAP P2).

## Architecture Assessment

**Boundaries**
- `data/legal/ProviderCapability.kt` remains the right place for source decisions. A Commons sound source is one more media type on the existing `WIKIMEDIA` entry (line 243), and its license handling belongs in `SoundLicensePolicy.kt` next to the CC rules already there.
- Success is recorded on the yt-dlp process, not on the file it produced (`VideoDownloadActions.kt:182-183`), and recording it throws away the rollback copy of a pending extractor update (`service/YtDlpUpdateManager.kt:201-208`). The download should count as done only after `validatePreparedMotionFile` accepts the file.
- Cropped videos all write one file, `live_wallpaper.mp4` (`ui/screens/videowallpapers/VideoCropScreen.kt:750`), so two screens can't hold two different crops.
- YouTube audio has two extractors with different futures. NewPipeExtractor is moving to SABR and changing its stream API, and yt-dlp is the one that gets fixes every week. Keep `resolveNewPipeAudio` small so the next NewPipe release is a one-function change.
- No process-level memory hooks exist. Coil and Media3 manage their own caches, which is fine while the UI is visible and unclear once only a service runs.

**Refactor candidates**: `VideoWallpapersScreen.kt` (2,230 lines), `WallpapersScreen.kt` (1,961) and `SoundsScreen.kt` (1,929). The main source set has 368 Kotlin files and the tests 325.

**Test gaps**
- No test pins the yt-dlp options Aura passes, so the output name change would go unnoticed.
- Backup rules are checked by a contract test, not by a real backup and restore. AGP 9.5.0's experimental backup test can do the second on a device.

**Documentation gaps**: the README's Kotlin badge said 2.1.0 while the build uses 2.4.21, and it said AGP 9.5.0 "needs" Gradle 9.8.2, which is only the version pinned. Both were corrected in `264271d3`.

**Coverage check**
- Security, testing, docs, distribution, offline, migration and upgrades are covered above or by open ROADMAP items.
- Observability: per-source metrics, Rotation health and Diagnostics exist, and the Memory Limiter item keeps the kill count honest.
- Accessibility: the open TalkBack, large text and contrast items.
- Languages: #47, the widget messages item, and the history card's fixed 12 hour date pattern.
- Plugins: Muzei publishing, the Muzei source ABI, and the new automation broadcast.
- Multi-user: left out on purpose. Aura is a single-user app on one phone.

## Rejected Ideas

- **WallYou's shared source library**: GPL-3.0, and Aura is MIT ([WallYou](https://github.com/you-apps/WallYou)).
- **Smithsonian Open Access as a default source**: it needs a key, and the demo key allows 10 requests ([search](https://api.si.edu/openaccess/api/v1.0/search?q=landscape)).
- **NASA's media library for sounds**: 140 audio items, mostly podcasts and launch feeds, with no license field ([search](https://images-api.nasa.gov/search?media_type=audio&page_size=100)). NASA's ringtone page links to SoundCloud, which needs a key.
- **ESA audio**: ESA's music isn't under CC BY, though its images and videos are ([ESA/Hubble](https://esahubble.org/copyright/)).
- **Commons' `Category:Ringtone`**: 21 files with mixed licenses, one GPL.
- **Commons audio search**: it answered `cirrussearch-too-busy-error` every time, so browse by category.
- **The hidden `vibration_uri` ringtone parameter**: it's not public API ([AOSP](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/android17-qpr2-release/media/java/android/media/Utils.java)).
- **Audio-reactive wallpapers**: a wallpaper that listens to the microphone all day costs battery and trust ([ShaderEditor #214](https://github.com/markusfisch/ShaderEditor/issues/214)).
- **Sorting favorites by color and a life-calendar pattern**: one peer app and one Show HN ([HN](https://hn.algolia.com/api/v1/search?query=live%20wallpaper&tags=story&numericFilters=created_at_i%3E1767243600)). Revisit if an Aura user asks.
- **Carried forward from 2026-12-22**: registering a Reddit app (closed, ends March 2027), Unsplash (bars wallpaper apps), Openverse sounds (ten searches a day), Freesound (keys can't stay secret in an APK), Internet Archive "CC0" ringtones (uploader claims), Mastodon tags (no license field), PO tokens for Android and iOS clients (removed upstream), a "Hide AI" switch (Wallhaven's list has no AI flag), coins and subscriptions, JPEG XL, orientation folders and linked pairs.

## Sources

**Aura**
- https://github.com/SysAdminDoc/Aura/issues/47
- https://github.com/SysAdminDoc/Aura/issues/50
- https://github.com/SysAdminDoc/Aura/issues/52
- https://github.com/SysAdminDoc/Aura/issues/53
- https://github.com/SysAdminDoc/Aura/issues/54
- https://github.com/SysAdminDoc/Aura/issues/55
- https://github.com/Chloemlla/Aura/commit/684b31981bbb74265887ef0f1a18e6a2e3e2b187

**YouTube extraction**
- https://github.com/yt-dlp/yt-dlp/pull/18277
- https://github.com/yt-dlp/yt-dlp/blob/master/README.md
- https://github.com/yt-dlp/yt-dlp/releases/tag/2026.12.12
- https://github.com/yt-dlp/yt-dlp/releases/tag/2026.12.06
- https://github.com/yt-dlp/yt-dlp/releases/tag/2026.11.23
- https://github.com/yt-dlp/yt-dlp/issues/18226
- https://github.com/yt-dlp/yt-dlp/issues/18337
- https://github.com/TeamNewPipe/NewPipeExtractor/pull/1568
- https://github.com/TeamNewPipe/NewPipeExtractor/releases/tag/v0.27.3
- https://github.com/TeamNewPipe/NewPipeExtractor/releases/tag/v0.27.2
- https://github.com/Brainicism/bgutil-ytdlp-pot-provider/releases/tag/2.0.0

**Android platform and build**
- https://developer.android.com/blog/posts/android-17-qpr-2-is-live-in-aosp
- https://developer.android.com/about/versions/18/features-and-changes
- https://developer.android.com/blog/posts/the-first-beta-of-android-18
- https://developer.android.com/sdk/api_diff/37.1/changes/android.provider.MediaStore
- https://developer.android.com/build/releases/agp-9-5-0-release-notes
- https://kotlinlang.org/docs/gradle-configure-project.html
- https://github.com/androidx/media/releases/tag/1.12.0-beta01
- https://github.com/androidx/media/releases/tag/1.12.0-rc02
- https://github.com/google/dagger/releases/tag/dagger-2.61
- https://firebase.google.com/support/release-notes/android

**Security**
- https://github.com/advisories/GHSA-v36f-rjg3-3v46
- https://github.com/advisories/GHSA-7487-9gcw-9w8w
- https://github.com/advisories/GHSA-cxp5-3px4-pw24
- https://github.com/advisories/GHSA-p6pp-m3f8-5c89

**Sources of pictures and sounds**
- https://commons.wikimedia.org/w/api.php?action=query&generator=categorymembers&gcmtitle=Category:Audio_files_by_Gravity_Sound&gcmtype=file&gcmlimit=100&prop=imageinfo&iiprop=size|extmetadata&iiextmetadatafilter=LicenseShortName&format=json&formatversion=2
- https://metmuseum.github.io/
- https://collectionapi.metmuseum.org/public/collection/v1.1/search?isPublicDomain=true&hasImages=true&q=landscape
- https://www.loc.gov/apis/json-and-yaml/working-within-limits/
- https://data.rijksmuseum.nl/policy/
- https://esahubble.org/copyright/
- https://esawebb.org/copyright/
- https://esawebb.org/images/potw/feed/
- https://esahubble.org/images/potw/feed/
- https://api.si.edu/openaccess/api/v1.0/search?q=landscape
- https://images-api.nasa.gov/search?media_type=audio&page_size=100
- https://www.nasa.gov/nasa-brand-center/images-and-media/
- https://api.artic.edu/api/v1/artworks/search?q=landscape&query%5Bterm%5D%5Bis_public_domain%5D=true&limit=1&fields=id,title,is_public_domain
- https://openaccess-api.clevelandart.org/api/artworks/?q=landscape&cc0=1&has_image=1&limit=1

**Peers and integrations**
- https://github.com/Anthonyy232/Paperize/pull/681
- https://github.com/Anthonyy232/Paperize/pull/678
- https://github.com/Anthonyy232/Paperize/pull/671
- https://github.com/Anthonyy232/Paperize/pull/668
- https://github.com/Anthonyy232/Paperize/issues/244
- https://github.com/Hamza417/Peristyle/releases/tag/v9.9.0
- https://github.com/Hamza417/Peristyle/issues/343
- https://github.com/Hamza417/Peristyle/issues/348
- https://github.com/maocide/UndeadWallpaper/blob/master/CHANGELOG.md
- https://github.com/feiniaonn/WallForge/releases/tag/v0.1.3
- https://github.com/dipesht16/Rift/releases/tag/v2.1.7
- https://github.com/dipesht16/Rift/releases/tag/v2.1.9
- https://github.com/you-apps/WallYou/releases/tag/v17.1
- https://github.com/you-apps/WallYou/commit/9a4a1175d443ded0a79129047d31413c0f67492e
- https://github.com/muzei/muzei/issues/900
- https://github.com/muzei/muzei/issues/669
- https://github.com/muzei/muzei/blob/main/muzei-api/src/main/java/com/google/android/apps/muzei/api/provider/MuzeiArtProvider.kt
- https://docs.kustom.rocks/docs/developers/send_variables_broadcast/
- https://docs.kustom.rocks/docs/downloads/changelog-klwp/
- https://tasker.joaoapps.com/pluginslibrary.html
- https://github.com/markusfisch/ShaderEditor/issues/214
- https://github.com/offa/android-foss/blob/master/CONTRIBUTING.md
- https://github.com/pcqpcq/open-source-android-apps/blob/master/categories/personalization.md

**Commercial and community**
- https://investor.zedge.net/
- https://irp.cdn-website.com/53275870/files/uploaded/SCRIPT.pdf
- https://www.backdrops.io/
- https://walliapp.com/
- https://tapet.app/
- https://9to5google.com/2026/11/10/android-17-qpr2-pixel/
- https://old.reddit.com/comments/1qq0mup/
- https://old.reddit.com/comments/1scu5cf/
- https://old.reddit.com/comments/1q7hnw8/
- https://old.reddit.com/comments/1q234vl/
- https://old.reddit.com/comments/1s9lktl/
- https://hn.algolia.com/api/v1/search?query=live%20wallpaper&tags=story&numericFilters=created_at_i%3E1767243600

## Open Questions

1. **Should Pexels and Pixabay be retired?** Recommend: yes, because Pexels says wallpaper apps aren't allowed even with a personal key and Pixabay's 2026-10-20 terms bar wallpaper distribution. The change is half written on `refs/wip/aura-drain-next`. Risk: people who added a key lose a source. Fallback: keep Pixabay for existing key holders and ask it for written permission.
2. **Should Commons sound effects be on by default?** Recommend: yes, because the source is keyless, every file states its license and it would be Aura's only licensed online sound source. Risk: Commons search is often too busy, so the section must browse categories only. Fallback: ship it off with a switch in Settings > Services.
3. **Should the TikTok ringtone lead stay at one creator?** It reads one account and gets about 12 clips (`data/repository/TikTokSoundRepository.kt:39`). Recommend: leave it, because each added creator is a rights question no API answers. Fallback: drop the lead if that account stops posting.
4. **Is a ringtone with a haptic track worth building?** Android plays an `ANDROID_HAPTIC` channel in an OGG ringtone on phones that support it. Recommend: test one file on a Galaxy and a Pixel before filing an item, because support depends on the phone. **Needs live validation**.
