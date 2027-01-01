# Aura Roadmap

Actionable work only. Historical and completed roadmap material is archived in CHANGELOG.md; blocked work is kept in Roadmap_Blocked.md.

## Research-Driven Additions

### P3

- [ ] P3 — Put spacing on tokens and give text buttons a rectangular press shape
  Why: the design-token pass moved every corner shape and colour literal onto tokens behind `tools/design_token_check.py`, but spacing is still literal dp values, and text buttons still clip their press ripple to Material's pill.
  Evidence: `Arrangement.spacedBy` uses 2, 3, 4, 5, 6, 7, 8, 10, 12, 14 and 16 dp, and padding and spacer values add 9, 18, 20 and 24 dp (census 2026-10-13: 146 `spacedBy(8.dp)`, 64 at 12, 34 at 10, the rest scattered); 156 `TextButton(` calls take the default shape.
  Touches: a new `ui/theme/Spacing.kt`, the screens that use off-scale values, `tools/design_token_check.py` and its test, Roborazzi baselines.
  Acceptance: an `AuraSpacing` scale lives in `ui/theme/`; off-scale values move to the nearest step with screenshots compared before and after; the gate rejects new literal spacing in `spacedBy` and padding outside the scale; every `TextButton` passes an `AuraShapes` token and the gate checks it like the container buttons.
  Complexity: M

- [ ] P3 — Emit a CycloneDX SBOM from the resolved dependency graph
  Why: the EU Cyber Resilience Act requires a machine-readable SBOM of at least top-level dependencies from 2027-12-11; Aura's readiness doc deferred this until the toolchain upgrade, which has landed, and the CycloneDX Gradle plugin reads the resolved graph, so the `commons-io`/`jackson`/`commons-compress` constraints appear correctly.
  Evidence: `docs/distribution/sbom-readiness.json` (`status: deferredUntilN1ToolchainUpgrade`, `futureSbomArtifacts`); `app/build.gradle.kts` constraints block; CycloneDX Gradle plugin.
  Touches: `app/build.gradle.kts` or a convention plugin, `tools/sbom_readiness_check.py`, release artifact bundle.
  Acceptance: a release task emits `SBOM.cyclonedx.json` covering the release runtime graph plus native payloads; the pinned constraint versions appear as resolved; the artifact is published with the release and checked by the bundle gate.
  Complexity: M
  Note 2026-12-22: record that the youtubedl-android natives have no published build provenance (https://github.com/yausername/youtubedl-android/issues/363), and list the bundled yt-dlp as its own component.

- [ ] P3 — Strengthen dependency verification with trusted PGP keys
  Why: `gradle/verification-metadata.xml` exists with 1364 components but sets `verify-signatures=false`, so it is checksum-only and must be rewritten on every version bump — which is why it drifts; trusted keys survive upgrades and Gradle now reports key rotation separately from new dependencies.
  Evidence: `gradle/verification-metadata.xml:4-5`; the file is also CRLF-in-index (see the byte-hygiene item); JitPack `NewPipeExtractor` and a prerelease `youtubedl-android` are exactly the risk profile verification exists for.
  Touches: `gradle/verification-metadata.xml`, `tools/gradle_wrapper_check.py` or a new verification gate.
  Acceptance: signature verification is enabled with trusted keys for signed artifacts and checksums retained only for unsigned ones; a clean-clone build verifies; the regeneration command is documented.
  Complexity: M
  Note 2026-12-22: do the Gradle 9.9.4 item first. 9.8.2 skips verification for transitive snapshots (https://github.com/gradle/gradle/security/advisories/GHSA-7f7r-77ff-fr6f).

- [ ] P3 — Narrow the R8 keep rules
  Why: nine wildcard keeps preserve entire packages — including Aura's whole network layer — that the libraries' own consumer rules already cover, which defeats obfuscation of the app's own DTOs and adds dex the shrinker could remove. Small next to the native payload, but free.
  Evidence: `app/proguard-rules.pro:2-3` keeps `com.freevibe.data.remote.**` and all its members; `:9,25,26,29-32` do the same for `retrofit2`, `org.schabi.newpipe.extractor`, `org.mozilla.javascript`, `com.yausername`, `org.apache.commons.compress`, `org.apache.commons.io`; Retrofit, Moshi, and commons-* all ship consumer rules; Moshi KSP codegen needs only the generated adapters kept.
  Touches: `app/proguard-rules.pro`, release verification.
  Acceptance: each remaining keep names a class or a narrow member set with a comment stating what breaks without it; a release build passes the JVM suite, the Roborazzi suite, and a manual pass over every provider; dex method count and APK size before and after are recorded.
  Complexity: S

- [ ] P3 — Record the ML Kit dependency risk and decide a fallback
  Why: parallax wallpapers, smart crop, and depth portraits rest on a Play-services beta artifact published 2023-11-06 and never promoted to stable. If it is withdrawn or crashes, three advertised features stop working in the `full` flavor — and they are already absent from `foss`, which the README feature table does not mention.
  Evidence: `app/build.gradle.kts:345-349` pins the `play-services-mlkit-subject-segmentation` beta as `fullImplementation` with a comment noting no bundled artifact exists; `SmartCropDetector.kt`, `DepthPortraitComposer.kt`, `ParallaxWallpaperService.kt`; `app/src/foss/java/com/google/mlkit/vision/segmentation/subject/SubjectSegmentation.kt` is a stub; README's feature table does not distinguish the flavors.
  Touches: `docs/distribution/` (a dependency-risk record), README feature table, `SmartCropDetector.kt`, `DepthPortraitComposer.kt`, `ParallaxWallpaperService.kt`.
  Acceptance: a record names the artifact, its 2023 publish date, the three features that depend on it, and the chosen response if it is withdrawn or crashes; all three features degrade visibly rather than silently when segmentation is unavailable, and tests cover those paths; the README states which features the FOSS build omits.
  Complexity: S
  Note 2027-01-01: Depth Anything V2's "Depth-Anything-V2-Small model is under the Apache-2.0 license" (https://raw.githubusercontent.com/DepthAnything/Depth-Anything-V2/main/README.md), and it's the smallest of a family that runs "from 25M to 1.3B params" (https://arxiv.org/abs/2406.09414). A depth map can drive parallax, and Rift pairs one with ML Kit for that (https://github.com/dipesht16/Rift/releases/tag/v2.1.9), but smart crop and depth portraits read a subject mask (`SmartCropDetector.kt:35` asks ML Kit for a foreground confidence mask), so `foss` would also need an open segmentation model. Either one means a model download and an inference runtime, so weigh the size first.

  Note 2026-08-23: upstream issue googlesamples/mlkit#1017 reports an uncatchable API 36 SIGSEGV in the exact beta1 artifact. Before choosing a fallback, run the full release build through `SmartCropDetector`, `DepthPortraitComposer`, and `ParallaxWallpaperService` on API 36; if reproduced, prevent inference on affected devices until a patched artifact or tested replacement is available. Confidence: Needs live validation in Aura.
  Note 2026-12-22: the artifact is still 16.0.0-beta1 from 2023.

- [ ] P3 — Claim the distribution and discovery surfaces that are currently empty
  Why: Aura is the highest-starred FOSS Android ringtone project under GitHub `topic:ringtone`, a topic that is nearly empty. It is on no awesome-list, and `offa/android-foss` has a one-entry wallpaper section and no live-wallpaper or ringtone section at all. This is the cheapest reach available and it needs no code.
  Evidence: `offa/android-foss` wallpaper section lists one app; `vvolas/Awesome-Live-Wallpaper` is Android-specific and dead since 2016; `w3teal/awesome-ringtone` does not list Aura.
  Touches: no app code; README topics, external PRs, `docs/distribution/channel-strategy.md`.
  Acceptance: `docs/distribution/channel-strategy.md` records which lists were submitted to and when, with links; GitHub topics are set. Topics and external PRs are GitHub writes, so each one waits for Matt's go-ahead.
  Complexity: S
  Note 2026-12-22: topics are set. Recommend: submit to `pcqpcq/open-source-android-apps` first, because its only bar is a public source link. Obtainium's catalog asks for 100 stars, and Aura has 64.
  Note 2026-12-31: Aura has 67 stars. `offa/android-foss` asks for six months of development, which Aura passed in August, and already lists CallShield from the same owner. `pcqpcq/open-source-android-apps` still doesn't list Aura in its personalization category (https://github.com/offa/android-foss/blob/master/CONTRIBUTING.md; https://github.com/pcqpcq/open-source-android-apps/blob/master/categories/personalization.md).

## Research-Driven Additions — 2026-09-04

Evidence for every item below is in RESEARCH.md (2026-09-04 pass).

### P2

- [ ] P2 — Run the API 35 half of the device-blocked backlog
  Why: two items sit in `Roadmap_Blocked.md` under "Blocker: Physical Device / Emulator" purely for want of an instrumentation target, and an emulator that can run both was available on this machine.
  Evidence: `Roadmap_Blocked.md` blocks the Room 1→8 migration chain because `MigrationTestHelper` is instrumentation-only, and records the resume recipe — `createVersion1Database()` built the way `createVersion8Database()` already is, then `runMigrationsAndValidate(TEST_DB, 16, true, *DatabaseMigrations.ALL_MIGRATIONS)`; `adb devices -l` returned an Android 15 / API 35 `x86_64` emulator on 2026-09-04 and `app/build.gradle.kts:201` keeps `x86_64` in the split set; `docs/distribution/native-alignment.json` records `AudioTrimmerInstrumentedTest` already running on an API 35 x86_64 emulator.
  Touches: `app/src/androidTest/java/com/freevibe/data/local/DatabaseMigrationTest.kt`, `app/schemas/`, `Roadmap_Blocked.md`, `docs/qa/`.
  Acceptance: the migration chain from a hand-authored version 1 schema through to the current version runs and passes on an API 35 emulator, with the run recorded in `docs/qa/` including the AVD image and the date; the items are removed from the device blocker or, if they genuinely still need hardware, the blocker entry names the API level and the capability that is missing rather than "a device".
  Complexity: M
  Note 2026-12-22: v6.47.0 shipped the version 1 migration test. What's left is the recorded API 35 run.

### P3

- [ ] P3 — Share the media file, not only its source URL
  Why: sharing a wallpaper or a sound currently sends a link the recipient has to open, which is the least useful half of the action, and the app already contains the pattern that would fix it.
  Evidence: `WallpaperDetailScreen.kt:624-629` and `SoundDetailScreen.kt:563,581` build `Intent(ACTION_SEND)` with `type = "text/plain"` and only the source page URL; `CollectionExporter.kt:130-138` already builds an `ACTION_SEND` with a FileProvider URI and `FLAG_GRANT_READ_URI_PERMISSION`.
  Touches: `app/src/main/java/com/freevibe/ui/screens/wallpapers/WallpaperDetailScreen.kt`, `app/src/main/java/com/freevibe/ui/screens/sounds/SoundDetailScreen.kt`, `app/src/main/java/com/freevibe/service/CollectionExporter.kt` (extract the shared helper), `res/xml/file_paths.xml`, string resources, tests.
  Acceptance: sharing offers the file itself when a local copy exists and falls back to the link when it does not, with attribution text preserved in both cases; the intent carries `FLAG_GRANT_READ_URI_PERMISSION` and a correct MIME type; nothing outside the app's own FileProvider paths is ever exposed; tests cover a downloaded item, a not-yet-downloaded item, and a chooser with no target.
  Complexity: S
  Note 2026-12-22: target 38 ends implicit read grants, so the explicit flag in the acceptance is now required (https://developer.android.com/about/versions/18/features-and-changes).

## Audit Findings — 2026-09-13

### P3

- [ ] P3 — Replace OEM emoji category art with adaptive app-owned visuals
  Category: visual
  Where: app/src/main/java/com/freevibe/ui/screens/categories/CategoriesScreen.kt:27-52,71-119
  Problem: Platform emoji and fixed columns vary by OEM and become cramped on narrow/enlarged displays.
  Evidence: The category model embeds emoji strings and the grid does not derive columns from available width. This route is reachable in both themes.
  Fix: Use a coherent app vector set with themed tints and GridCells.Adaptive at a tested minimum width. Keep a non-color selected indicator.
  Acceptance: Samsung/AOSP, light/dark, 320 dp, tablet, and 200-percent screenshots use consistent art without clipped labels; semantics omit decorative emoji.
  Confidence: Verified
  Effort: S

## Deep Audit Additions — 2026-09-25

### P3

- [ ] P3 — Keep a hidden duplicate's attribution on the wallpaper card that stays
  Category: ux
  Where: `app/src/main/java/com/freevibe/ui/screens/wallpapers/WallpaperFeedQuality.kt` (`coalesceContentDuplicates`); `Wallpaper` model; wallpaper detail credits
  Problem: when two posts carry the same image, the feed now shows it once and drops the second post. The dropped post's author and source page aren't shown anywhere.
  Fix: carry the hidden posts as attribution aliases on the card that stays, and list them in the detail screen's credits.
  Acceptance: a coalesced card's detail screen names every post that carried the image, each linking to its own source page.
  Effort: S

## Drain Leftovers — 2026-09-30

Remainders of items closed in the 2026-09-30 drain whose full acceptance did not land.

### P2

- [ ] P2 — Let motion wallpapers join collections, and prove saved videos on a phone
  Why: videos can be favorited and open from Favorites > Videos, but a collection still takes pictures only, and none of the video favorites work has run on a device.
  Evidence: since database version 21 each collection item keeps a media type, author, source page and license, and `CollectionItem.kt` can build a video entry, but no screen adds one; `library_favorites_body` doesn't mention videos; Pexels and Pixabay favorites keep their stored file address and never look it up again by ID; codec and rotation aren't stored, and the library backup entry has no `views` field.
  Touches: `CollectionRepository`, the add-to-collection sheet, `VideoFavorite.kt`, `FavoritesScreen.kt`, both exporters and the export format docs, string resources, a device session.
  Acceptance: a video can be added to a collection from its card and from Favorites > Videos, shows there with the rest and applies from it, and survives a backup round trip; on a phone a YouTube video favorited from the card and the preview is under Videos after a restart, applies and downloads from there with the same license prompts as the feed, and TalkBack reads the tab.
  Complexity: M

- [ ] P2 — Measure first-play latency and resolve counts for on-demand sound previews on a phone
  Why: Sounds now resolves YouTube previews only for visible rows plus one lookahead (`SoundPreviewWarmup`). JVM tests prove the budget, cancellation and shared concurrency, but no device run has compared first-play latency or counted `Audio preview resolved` log lines against the old eager fan-out (ten resolutions in about eight seconds on API 29).
  Touches: debug build on the S22 or S25, logcat `YouTubeRepo` lines, a short timing script.
  Acceptance: opening Ringtones logs no more than about eight resolutions before any tap; scrolling adds only the newly visible rows; time from tapping a top-row preview to audio is no worse than the previous release on the same phone.
  Complexity: S

### P3

- [ ] P3 — Carry the large-text pass to the rest of the feeds
  Why: helper text in Settings, Library and the wallpaper search now wraps at 200 percent, but the pass stopped at the surfaces the audit named. Short labels were left on one line on purpose, and some of them won't fit either.
  Evidence: `CountBadge`, the browse rail labels and the feed header title still cap at one line; line caps in the other settings section files weren't touched; there are no 200 percent scenarios for the Sounds or Videos feeds in `ProductionRouteState.kt`; `docs/qa/accessibility-release-gate.json` records only `noClippedText` for the three large-text cells and leaves the other four checks and most of the matrix empty.
  Touches: `ui/components/LargeTextLayout.kt` callers, the remaining settings sections, `ProductionRouteState.kt`, `ProductionRouteStateScreenshotTest.kt`, the accessibility gate JSON and its check.
  Acceptance: a Sounds and a Videos feed baseline at 200 percent are recorded with no ellipsis; the feed header and browse rail either fit or drop to a layout that does; every settings section uses the scale-aware line cap; the gate's large-text cells carry all five checks.
  Complexity: S

- [ ] P3 — Make the wallpaper grid screenshots independent of image load timing
  Why: the grid screenshot tiles point at images that never load in a JVM test. One verify run in three caught the tiles before the load had failed, so unchanged code produced two different pictures and the run failed with nothing wrong.
  Evidence: three runs on 2026-10-13 at `9730be42`. A verify run failed on `wallpapers_grid_success_amoled_1280x800.png` with empty dark tiles, then a record run and a second verify both matched the committed broken-image baseline. `ProductionRouteState.kt` `WallpapersGridState()` feeds both grid baselines.
  Touches: `app/src/main/java/com/freevibe/ui/qa/ProductionRouteState.kt`, `app/src/test/java/com/freevibe/ui/qa/ProductionRouteStateScreenshotTest.kt`, the grid baselines under `app/src/test/screenshots/`.
  Acceptance: the grid scenarios render through a test image loader that settles before capture (a fixed bitmap or a fixed error), ten verify runs in a row pass, and the baselines show the state the scenario is named for.
  Complexity: S

- [ ] P3 — Cover both AV1 answers in the video download path
  Why: every test that builds the Videos tab hands it an `Av1CodecSupport` that says no. The branch that asks YouTube for AV1 and the one that refuses an AV1 original have no test.
  Touches: `VideoDownloadActions.kt` (the format selector and the check before Apply), `VideoWallpapersViewModelTest.kt` or a test of its own.
  Acceptance: with AV1 decoding, the YouTube format selector allows AV1 and an AV1 original applies; without it, the selector leaves AV1 out and Apply stops with the "can't play AV1" message; a Download keeps the file either way.
  Complexity: S

- [ ] P3 — Prove the wallpaper detail pager no longer recomposes per drag frame
  Why: the page offset read moved into `graphicsLayer`, but nothing measures recomposition, so a later edit can move it back unnoticed.
  Touches: `WallpaperDetailScreen.kt`, a Compose test with a recomposition counter.
  Acceptance: a test drags the pager across a page and asserts page content recomposes a bounded number of times, independent of frame count.
  Complexity: S

- [ ] P3 — Settle the root npm audit residue
  Why: after the firebase-tools 15.31.0 bump, `npm audit` at the repo root still reports 10 findings that come through firebase-tools itself.
  Touches: root `package.json`/`package-lock.json`, the dependency gate's accepted-advisory list.
  Acceptance: each remaining advisory is fixed or recorded with a reason in the gate.
  Complexity: S
  Note 2026-12-22: firebase-tools 16.0.0 clears the `tar` findings and needs Java 25 for the emulators (https://github.com/firebase/firebase-tools/releases/tag/v16.0.0).
  Note 2026-12-31: GitHub counted 30 open alerts on the root `package-lock.json` (1 critical, 21 high), mostly `tar` below 8 through firebase-tools. firebase-tools 16.0.1 is out. The critical one is websocket-driver, which the lock refresh in the Gradle 9.9.4 item clears. firebase-tools is developer tooling and never reaches the APK, which is why this stays P3.

- [ ] P3 — Finish the debug-build StrictMode and LeakCanary pass
  Why: debug builds run StrictMode and LeakCanary, and the violations they log on a real device haven't been listed.
  Touches: repo notes, `FreeVibeApp.kt`.
  Acceptance: the violations seen during a device session are recorded and each has a fix or an open item.
  Complexity: S

## Unblocked — 2026-11-30

These sat in `Roadmap_Blocked.md` behind the toolchain upgrade or a missing test device. The upgrade has landed (AGP 9.5, Kotlin 2.4, compileSdk 37) and a test phone and emulators are free, so they're ordinary work again.

### P1

- [ ] P1 — Run the Android 17 emulator pass
  Why: target 37 shipped without these four checks, and all they needed was an API 37 image.
  Touches: an API 37 emulator in phone, tablet and foldable profiles, repo notes.
  Acceptance: the contact picker opens, sets a ringtone and clears it; tablet, foldable and landscape screenshots of the main routes show nothing clipped or stretched; logcat and `dumpsys audio` show no AudioHardening refusal while a sound previews and a ringtone applies; every provider loads with no cleartext or local-network denial.
  Complexity: M
  Note 2026-12-22: add a contacts query check, since target 37 enforces strict contacts SQL (https://developer.android.com/about/versions/17/behavior-changes-17).
  Note 2027-01-01: on the foldable profile, also apply a picture and a video wallpaper, fold and unfold, and check the crop on each screen and that the live wallpaper keeps drawing through the surface change. Aura has no fold-aware code, so this is the first look.

- [ ] P1 — Run the background-work packet on a phone
  Why: `docs/background-work-device-evidence.md` lists the captures for job quota, rotation triggers, Data Saver and battery behavior, and none of them has been run on Android 16.
  Touches: a phone on Android 16 or later with a debug build, `docs/background-work-device-evidence.md`.
  Acceptance: rotation still fires with the TOP-started and foreground-service quota overrides on, in a restricted standby bucket and with Data Saver on, or each refusal has a stop reason and an open item; the battery and vitals output is saved with the run; every override is reset afterwards.
  Complexity: M
  Note 2026-12-22: add `adb shell cmd audio set-enable-hardening throw` to the run (https://developer.android.com/about/versions/17/changes/bg-audio).

- [ ] P1 — Validate YouTube PO tokens against a self-hosted provider
  Why: the bgutil plugin, its install guard and the provider setting shipped in v6.36.0, but no provider endpoint has been stood up to test them against.
  Touches: a bgutil provider the phone can reach over HTTPS, Settings, the Sounds screen.
  Acceptance: a video that fails without a PO token searches and plays with the provider set, and the degraded state shows when the provider is down.
  Complexity: M
  Note 2026-12-27: yt-dlp 2026.12.12 is in the app now. It passed 15 of 20 test requests without a token, but YouTube is starting to require one from that client too (https://github.com/TeamNewPipe/NewPipe/issues/13824), so this item still matters. NewPipeExtractor 0.27 keeps PO tokens for the web client only (https://github.com/TeamNewPipe/NewPipeExtractor/releases/tag/v0.27.0).
  Note 2026-12-31: bgutil 2.0.0 binds its server to localhost unless told otherwise, so a provider the phone can reach needs an explicit bind address. Aura bundles plugin 1.3.1 (`YouTubeYtDlpRequestFactory.kt:158`), so test it against a 2.x server or move both (https://github.com/Brainicism/bgutil-ytdlp-pot-provider/releases/tag/2.0.0).

- [ ] P1 — Finish turning license terms into action limits
  Why: a picture that bars derivatives can't open in the editor now, and credit and license stay with it in history, the cache and collections. Sharing and edited copies still ignore the license.
  Touches: `WallpaperLicensePolicy.kt`, the detail screens' share actions, the editor's save and share paths, string resources, tests.
  Acceptance: an item whose license bars redistribution can't be shared as a file; an edited copy of a CC BY-SA picture carries the author, the license and a "changed" note when it's saved or shared; every blocked action says why, in the app's language (the policy's reasons are English text in code).
  Complexity: M
  Note 2026-12-22: Commons brings CC BY-SA pictures into the default feed, so edited copies need the same license and credit when shared.
  Note 2026-12-31: the fork at https://github.com/Chloemlla/Aura did the localized reasons in commit 684b31981bbb74265887ef0f1a18e6a2e3e2b187 (2026-09-02, "gate wallpaper actions on the license policy with localized reasons"). It's MIT, so compare it before writing new code and credit it if any of it is used.

### P2

- [ ] P2 — Find what hides the Sounds tab from the legacy NewPipe test on Android 17
  Why: on a Galaxy S25 (Android 17) on 2026-12-05, `NewPipeLegacySearchInstrumentedTest#soundsDestinationOpensOnLegacyAndroid` timed out waiting for the Sounds tab. The test already marks onboarding done and launch asks for no permission, so something else holds the screen or the accessibility tree.
  Touches: `NewPipeLegacySearchInstrumentedTest`, a screen dump taken while it waits.
  Acceptance: the test passes on the S25 from a fresh install, and fails if the Sounds destination is removed.
  Complexity: S

- [ ] P2 — Check the HLS crop export size on Samsung encoders
  Why: on the S25 on 2026-12-05, `Media3VideoExportInstrumentedTest#cropOfAnHlsPlaylistReadsItsSegments` expected a 32 by 32 export and got 128 by 128. Either the phone's encoder rounds tiny sizes up or the crop path ignores the requested size.
  Touches: `Media3VideoExportInstrumentedTest`, the Media3 crop export path.
  Acceptance: the cause is known; a real crop exports at the requested size on the S25, and the test asserts what the app promises rather than one encoder's minimum.
  Complexity: S

- [ ] P2 — Soak feed-to-immersive video playback for two minutes on Android 16
  Why: v6.36.0 fixed the SurfaceView resize that set off two BufferQueue timeout streams, and the original two-minute logcat soak was never repeated on a debuggable Android 16 build.
  Touches: a phone on Android 16 with a debug build, the Videos feed, immersive playback.
  Acceptance: two minutes of feed then immersive playback with no sustained `dequeueBuffer` timeout or codec-configuration failure in logcat.
  Complexity: S

- [ ] P2 — Record GridScrollBenchmark timings with and without the baseline profile
  Why: the profile was regenerated on 2026-10-31 and the list models are all stable, but no frame timing has been recorded for either.
  Touches: `:baselineprofile`, a physical phone, `docs/performance/baseline-profile.md`.
  Acceptance: `:baselineprofile:connectedFullBenchmarkAndroidTest` runs on a phone, and the startup and frame numbers for Wallpapers, Videos, Sounds and Library go in the doc with and without the profile.
  Complexity: S

- [ ] P2 — Finish the 200 percent font, display-size and contrast matrix
  Why: the `primaryMatrix` in `docs/qa/accessibility-release-gate.json` takes no waiver and stays red until every cell has evidence.
  Touches: every required route and nested dialog in AMOLED, dark and light at 200 percent, Accessibility Scanner.
  Acceptance: each cell has a capture plus a contrast and touch-target result.
  Complexity: M

- [ ] P2 — Check the widgets and live wallpapers with TalkBack
  Why: neither the widget actions nor the live-wallpaper settings have had a TalkBack pass.
  Touches: the Glance widgets, keyguard placement, the launcher's widget picker.
  Acceptance: every widget action is announced and reachable, the widget places on the lock screen where the launcher allows it, and its picker entry reads right in each shipped language.
  Complexity: S

- [ ] P2 — Move the live wallpaper engine to a GL/AGSL pipeline on Media3 ExoPlayer (NX-1)
  Why: carried over from the Next tier. It waited on the toolchain upgrade.
  Complexity: L
  Note 2026-12-27: a dimmed MP4 wallpaper goes through Media3's GL effects now. GIF, parallax and weather wallpapers, and an MP4 with dimming off, still draw their own way.
  Note 2027-01-01: the weather wallpaper draws its AGSL presets on `holder.lockCanvas()` (`service/WeatherWallpaperService.kt:469`), a software canvas, and "Software rendering doesn't support RuntimeShader" (https://api.stackexchange.com/2.3/questions/77950965?site=stackoverflow&filter=withbody). A preset that throws falls back to its static gradient for good (`service/AgslShaderGallery.kt:200-211`), so on `main` the presets probably never animate. `lockHardwareCanvas()`, there since Android 8.0, fixes that without waiting for the GL pipeline, as long as each surface keeps the one kind of canvas it first handed out and every frame redraws the whole surface. Needs live validation.

- [ ] P2 — Lock screen depth: tuck the clock behind the subject and add lock screen Glance widgets (NX-2)
  Why: carried over from the Next tier. It waited on the toolchain upgrade.
  Complexity: L
  Note 2026-12-22: Google planned lock screen widgets for phones from Android 16 QPR1 (https://android-developers.googleblog.com/2025/03/widgets-on-lock-screen-faq.html), so confirm on a phone first. One UI 9.5 ships its own tilt effect, so do the widgets half first.

- [ ] P2 — Wire predictive back on the remaining 14 screens (NX-13)
  Why: target 37 turns predictive back on for everyone, and these screens still need the Navigation 3 move to animate it.
  Complexity: M
  Note 2026-12-22: ready to start. Navigation 3 1.2.0 has the predictive back helpers (https://developer.android.com/jetpack/androidx/releases/navigation3).

### P3

- [ ] P3 — Remove SelectedContentHolder (NX-4)
  Why: eight files still pass content through the holder. A nav-graph-scoped ViewModel on Navigation 3 replaces it.
  Complexity: M
  Note 2026-12-22: do it with NX-13, on the same Navigation 3 move.

- [ ] P3 — Tag OkHttp calls for source diagnostics
  Why: `SourceMetrics` exists, but each repository still works out for itself which request belongs to which purpose. This waited on an OkHttp upgrade, and 5.5.1 is in.
  Touches: the repository request builders, the metrics interceptor.
  Acceptance: every provider request carries a purpose tag the interceptor reads, with a test per repository.
  Complexity: S
  Note 2026-12-22: largely shipped in `cda41d2d` (`RequestPurpose.kt`, about 30 tagged calls). What's left is a check that every repository tags its non-catalog calls.

- [ ] P3 — Plan the move to Room 3
  Why: Room is on 2.8.5. Room 3 is the stable line, and it's KSP-only and coroutine-first with package renames, so it needs a migration plan.
  Acceptance: a slice plan, then every schema version still migrating cleanly on Room 3.
  Complexity: M
  Note 2026-12-22: start at 3.0.3 or later, which fixes a `@Transaction` crash (https://developer.android.com/jetpack/androidx/releases/room3).

## Issue Intake (2026-12-27)

Open on GitHub: #47 (translation call, help wanted), #50, #52, #53, #54 and #55. #50 is fixed on main and waits on its reporter. #52 and #53 are fixed on main and get an answer after the phone check below. #54 is the Muzei item and #55 the YouTube paging item. #47 stays open as the umbrella for further languages, and the one wording review it still wants is in `Roadmap_Blocked.md`.

## Research-Driven Additions — 2026-12-22

Sources and measurements are in `RESEARCH.md`.

### P1

- [ ] P1 — Read more than one page of YouTube sound results
  Why: search shows a handful of sounds because it reads one page and then says there's nothing more.
  Reported: #55
  Evidence: measured on 2026-12-22 with Aura's own filters, first 20 results against first 120: "mario ringtone" kept 12 then 78, "nokia ringtone" 6 then 56, "star wars ringtone" 18 then 104. YouTube's Videos filter (`EgIQAfABAQ==`) beat the current `8AEB` at 120 results on every query. "bollywood ringtone" kept only 6 of 120, because the junk list drops "hindi", "telugu" and "pack" and any title with `#`. `YouTubeRepository.kt:147-157,216-223,226-300,454-463`; `SoundBrowseViewModel.kt:330-332,402`.
  Touches: `YouTubeRepository.kt`, `SoundBrowseViewModel.kt`, `SoundBrowseQueries.kt`, string resources, tests.
  Acceptance: a search for "mario ringtone" shows at least 60 sounds after scrolling; scrolling loads further pages until YouTube has no more; a language name or a `#` alone never hides a result; when filters hide results, the list says how many and offers to show them; ringtone and notification tabs page the same way.
  Complexity: M
  Note 2026-12-27: half written and never compiled. The unfinished code is kept off `main`, so start from it instead of from scratch.

- [ ] P1 — Move to Gradle 9.9.4 and close the open build and library advisories
  Why: Gradle 9.8.2 falls under nine advisories fixed by 9.9.4, and the jackson pin described as a security floor is below the fixed version.
  Evidence: https://github.com/gradle/gradle/releases/tag/v9.9.4; https://github.com/gradle/gradle/security/advisories/GHSA-3cfg-jpcr-gfp3; https://github.com/advisories/GHSA-cxp5-3px4-pw24 (fixed in 2.18.11); https://github.com/advisories/GHSA-vr58-973w-rrxh (fixed in 7.6.6); `settings.gradle.kts:26`; `app/build.gradle.kts:287-288`; `functions/package.json:18`.
  Touches: `gradle/wrapper/`, `app/build.gradle.kts`, `functions/package.json` and its lock file, the root `package-lock.json`, `settings.gradle.kts`, `gradle/verification-metadata.xml`, `docs/legal/dependency-notices.lock.json`.
  Acceptance: the wrapper runs 9.9.4 with its published checksum; the resolved graph shows jackson-core and jackson-databind at 2.18.11 or later and protobufjs at 7.6.6; JitPack is limited to the NewPipe groups with `includeGroup`; neither lock file holds websocket-driver below 0.8.3, and `npm audit --prefix functions` reports no high or critical finding; both flavors build and the touched tests pass.
  Complexity: S
  Note 2026-12-31: Kotlin 2.4.21 is fully supported only up to Gradle 9.7.0 and AGP 9.3.1, and 2.5.0 only to Gradle 9.8.1 and AGP 9.4.1, so Aura already builds outside the tested range and a Gradle warning about it isn't a regression (https://kotlinlang.org/docs/gradle-configure-project.html). GitHub lists nine open websocket-driver alerts, the critical GHSA-v36f-rjg3-3v46 among them, all fixed by 0.8.3. The Firebase chain pins faye-websocket 0.11.4, which accepts `websocket-driver >=0.5.1`, so refreshing the two lock files clears them with no firebase-admin major. The root lock file and the audit check are now in Touches and Acceptance.
  Note 2027-01-01: firebase-functions 7.4.1 (2026-12-15) says "Callable and task queue functions no longer log the request body when it is missing" (https://github.com/firebase/firebase-functions/releases/tag/v7.4.1). The 7.3.2 that `functions/package.json` pins still passes `req.body` to `logger.warn` (https://raw.githubusercontent.com/firebase/firebase-functions/v7.3.2/src/common/providers/https.ts), so take 7.4.1 with the lock file refresh. The functions have never been deployed, so nothing was logged.

### P2

- [ ] P2 — Publish the current wallpaper to Muzei so Kolorette can follow it
  Why: Kolorette takes its colors from Muzei's image provider, which only Muzei can own. Aura can supply that image as a Muzei source.
  Reported: #54
  Evidence: https://github.com/muzei/muzei/blob/main/muzei-api/src/main/java/com/google/android/apps/muzei/api/MuzeiContract.kt; Aura's live engines already publish colors through `onComputeColors`, and Kustom reads those as `wpcolor1` (https://docs.kustom.rocks/docs/reference/functions/si/). Needs live validation.
  Touches: a `MuzeiArtProvider` from `muzei-api`, `WallpaperHistoryManager.kt`, `AndroidManifest.xml`, a setting that's off by default, `docs/`, tests.
  Acceptance: on a phone, a Kustom widget using `$si(wpcolor1)$` is checked against each of Aura's three live wallpapers and the result recorded; with Muzei installed and Aura picked as its source, Muzei's artwork changes within a minute of an Aura apply, and a Kustom widget in Kolorette's setup follows it; nothing is shared while the setting is off.
  Complexity: M
  Note 2026-12-31: Kustom also reads variables that apps send with `org.kustom.action.SEND_VAR` (https://docs.kustom.rocks/docs/developers/send_variables_broadcast/), which "Tell automation apps when Aura changes the wallpaper" would add. KLWP 3.83 (2026-12-29) fixed wallpaper colors reading as transparent on Samsung One UI, so do the `wpcolor1` check on a Samsung with 3.83 or later (https://docs.kustom.rocks/docs/downloads/changelog-klwp/). Kolorette's route only works while Muzei is the active wallpaper, since other apps read Muzei's current artwork through it (https://github.com/muzei/muzei/blob/main/muzei-api/src/main/java/com/google/android/apps/muzei/api/MuzeiContract.kt). A normal Aura apply sets the system wallpaper and would replace Muzei (`WallpaperApplier.kt:900-903`), so with Aura picked as Muzei's source an apply has to go to Muzei instead. Check that on a phone before promising the one-minute update.
  Note 2027-01-01: Muzei's API "makes it possible for any app to provide wallpapers to Muzei via just a few steps" (https://api.muzei.co/reference/index.html), so the same provider could also offer the user's favorites or one collection.

- [ ] P2 — Make onboarding's style picks and promises true
  Why: styles search Wallhaven now that it's on by default, but the Commons pictures in Popular still ignore them, and onboarding never says which sources are on.
  Evidence: `onboarding_style_body` and `onboarding_ready_body` in `strings.xml`; `WallpaperRepository.getDiscover` sends the style query to Wallhaven only (`WallpaperRepository.kt:748-749`).
  Touches: `WallpaperRepository.kt`, the onboarding screen, string resources in every locale, tests.
  Acceptance: from default preferences, picking "nature" puts pictures from the matching Commons category or Wallhaven query in the first 20 cards; onboarding names the sources that are on.
  Complexity: S

- [ ] P2 — Translate the widget's messages
  Why: widget taps show "Shuffling…" and "Failed:" in English in every language, and the failure text is a raw exception message.
  Evidence: `FreeVibeWidget.kt:454-500`.
  Touches: `FreeVibeWidget.kt`, `values/` and `values-zh/` strings, a test.
  Acceptance: every widget message comes from string resources; a failure names the cause in plain words (no connection, source off, source refused) with no exception text.
  Complexity: S

- [ ] P2 — Bring back a default ringtone the phone dropped
  Why: Aura checks only at boot and after an app update, while a Galaxy owner reports the default ringtone resetting several times a day. A deleted sound file fails silently too.
  Evidence: `RingtoneRestorationReceiver.kt`; https://community.samsung.com/us/conversations/galaxy-z-series/custom-downloaded-ringtones-from-zedge-defaults-back-to-the-galaxy-bells-ringtone/us_3695182; https://github.com/FossifyOrg/Clock/issues/202
  Touches: `RingtoneRestorationReceiver.kt`, an existing daily worker, `SoundApplier.kt`, the notification channel, string resources, tests.
  Acceptance: when the system ringtone, notification or alarm sound is no longer the one Aura set and is the phone's stock default, a daily check offers one tap to put it back; a sound the user picked elsewhere is never replaced or flagged; a sound whose file is gone is reported by name; the check can be switched off.
  Complexity: M
  Note 2026-12-31: SDK 37.1 adds `MediaStore.queryDeletedFiles`, which may tell a deleted sound file apart from one Aura can't read. Check what it returns before relying on it (https://developer.android.com/sdk/api_diff/37.1/changes/android.provider.MediaStore).

- [ ] P2 — Bundle Android's own ringtones as a classics pack
  Why: the only offline sounds are 25 Aura Originals, and Android's own tones are Apache-2.0, so they can ship inside the app.
  Evidence: https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/data/sounds/Android.bp declares `Android-Apache-2.0`; the ringtone folder holds about 50 OGG files in 5.9 MB.
  Touches: `app/src/main/res/raw/`, `assets/aura_originals_manifest.json` or a sibling manifest, the Sounds screen, `NOTICE`, `docs/legal/`, tests. Settles the open curation question in `Roadmap_Blocked.md` N-5.
  Acceptance: a "Classics" group plays, trims and applies with no network; every file's license is checked against its own folder and credited in-app and in `NOTICE`; the arm64 APK grows by less than 8 MB.
  Complexity: S
  Note 2026-12-31: people still ask where to find phone makers' own notification sounds (https://old.reddit.com/comments/1s9lktl/).

- [ ] P2 — Run screenshot tests on the real screens
  Why: all 21 screenshot tests draw hand-assembled fixtures, so a broken screen still passes, and the fixtures ship in the app.
  Evidence: `ProductionRouteStateScreenshotTest.kt`; `ui/qa/ProductionRouteState.kt` (746 lines, main source set).
  Touches: `ui/qa/` (move to the test or debug source set), the screenshot tests, screen entry points that take state, the baselines.
  Acceptance: Wallpapers, Videos, Sounds, Library and Settings baselines render the same composable the navigation graph shows, fed with fake state; no `ui.qa` class remains in a release APK; breaking the real grid fails a baseline.
  Complexity: M

- [ ] P2 — Move to NewPipeExtractor 0.27
  Why: 0.26.5 brings in jsoup 1.22.2, which has a memory exhaustion advisory fixed in 1.23.2, and it still uses the YouTube clients that upstream removed.
  Evidence: https://github.com/advisories/GHSA-65r4-943x-97jj; https://github.com/TeamNewPipe/NewPipeExtractor/releases/tag/v0.27.0; https://github.com/TeamNewPipe/NewPipeExtractor/releases/tag/v0.27.2. It doesn't fix the playback cutoff: https://github.com/TeamNewPipe/NewPipe/issues/14146
  Touches: `app/build.gradle.kts`, `YouTubeRepository.kt`, the PO token provider code that calls the removed ANDROID and IOS methods, core library desugaring, `gradle/verification-metadata.xml`, tests.
  Acceptance: the resolved graph shows jsoup 1.23.2 or later; search and a 30 second sound preview work on Android 8 and Android 17; the PO token setting still works for the web client or its removed parts are gone from settings.
  Complexity: M
  Note 2026-12-31: NewPipeExtractor PR #1568, merged 2026-12-31, removes `StreamInfo.getAudioStreams()`, which `resolveNewPipeAudio` calls (`data/repository/YouTubeRepository.kt:477`). Stay on 0.27.x for this item, and move that call to the replacement API before taking the release after 0.27.3 (https://github.com/TeamNewPipe/NewPipeExtractor/pull/1568).
  Note 2027-01-01: 0.27.3 pins jsoup 1.24.1 (https://raw.githubusercontent.com/TeamNewPipe/NewPipeExtractor/v0.27.3/gradle/libs.versions.toml), which is past the 1.23.2 fix for GHSA-65r4-943x-97jj.

- [ ] P2 — Test the live services against Android 18's memory limits
  Why: Android 18 applies soft memory limits to apps running media or special-use services with nothing on screen, which is how Aura's rotation trigger and sound preview run.
  Evidence: https://developer.android.com/about/versions/18/features-and-changes; `AndroidManifest.xml:179,193`.
  Touches: an Android 18 beta emulator, `RotationTriggerService.kt`, `AudioPlaybackService.kt`, every `ACTION_SEND` intent, `FreeVibeApp.kt` StrictMode setup and its process callbacks.
  Acceptance: with `adb shell am memory-limiter manual <pid> 120MB`, rotation and background preview keep running for 30 minutes or the measured peak is recorded with a fix; every share intent sets `FLAG_GRANT_READ_URI_PERMISSION`; debug builds turn on `detectImplicitUriPermissionGrant()`.
  Complexity: M
  Note 2026-12-31: Android 18 doesn't send `TRIM_MEMORY_UI_HIDDEN` while a foreground service keeps the process alive. Aura registers no `onTrimMemory` or `ComponentCallbacks2` of its own, so nothing trims its image caches when the screen goes off with the rotation trigger running. Add a cache release on `ON_STOP` as part of this item, which makes it M (https://developer.android.com/about/versions/18/features-and-changes).

- [ ] P2 — Move contact ringtones to the 2027 contacts access
  Why: apps that target the next Android version can't write contacts directly, so per-contact ringtones would throw.
  Evidence: https://developer.android.com/blog/posts/reliable-way-to-add-and-edit-contacts-android (2026-10-21) lists contact ringtone apps as "Likely yes" for `MANAGE_CONTACTS`, which arrives in Android 17 QPR2; `ContactRingtoneService.kt:183,216,303-307`.
  Touches: `ContactRingtoneService.kt`, `ContactPickerScreen.kt`, `AndroidManifest.xml`, privacy docs, `ContactPermissionContractTest`, tests.
  Acceptance: where the new access exists, Aura asks for it only from the contact ringtone screen and sets, clears and restores a ringtone through it; older versions keep today's path; a refusal explains what won't work and leaves the rest of the app alone. Answers the `READ_CONTACTS` question in `Roadmap_Blocked.md`, since this access includes reading.
  Complexity: M

- [ ] P2 — Check the release APK against Play Protect
  Why: two comparable open-source wallpaper apps were flagged as harmful this autumn, and one owner blames sensitive permissions.
  Evidence: https://github.com/Anthonyy232/Paperize/issues/647; https://github.com/Hamza417/Peristyle/issues/347; https://github.com/Hamza417/Peristyle/issues/338
  Touches: a phone with Play Protect on, the release checklist, `README.md` if a flag shows.
  Acceptance: the signed v6.47.0 arm64 APK is installed on a phone with Play Protect on, with the scan result recorded by date; a flag leads to an appeal and a short README note.
  Complexity: S

### P3

- [ ] P3 — Pause and resume rotation from Quick Settings
  Why: the tile only does Next. Rotation can be paused now, but only by an automation app. Settings > Wallpapers has a row to resume it, and nothing in Aura can start a pause.
  Evidence: `RotateTileService.kt`; `ExternalAutomationGate.isRotationPaused`; https://github.com/Anthonyy232/Paperize/issues/688
  Touches: the pause state in `ExternalAutomationGate.kt` (move it somewhere shared), `AutoWallpaperWorker.kt`, `RotationTriggerService.kt`, a second tile, the rotation settings, string resources, tests.
  Acceptance: a pause tile stops scheduled and triggered changes and survives a reboot; resuming keeps the schedule, source and position; the tile and the settings screen show the paused state, including a pause that came from an automation.
  Complexity: S

- [ ] P3 — Skip a screen-off change when the screen is back on
  Why: a quick off and on changes the wallpaper in front of the user.
  Evidence: `RotationTriggerService.kt:139` queues on `ACTION_SCREEN_OFF` with no later check; https://github.com/Anthonyy232/Paperize/pull/655
  Touches: `RotationTriggerService.kt`, `AutoWallpaperWorker.kt`, tests.
  Acceptance: a screen-off change checks `PowerManager.isInteractive` just before applying and skips if the screen is on; the next screen-off tries again.
  Complexity: S

- [ ] P3 — Say when a picture is too small or the wrong shape before it's applied
  Why: Commons and museum pictures are mostly landscape, and poor fit is one of the top complaints about wallpaper apps.
  Evidence: 11 of 49 newest Commons featured pictures are portrait; https://unstar.app/blog/zedge-walli-backdrops-vellum-wlppr-wallpaper-apps-ranked-2026; no such check exists in `WallpaperApplier.kt` or the detail screen.
  Touches: `WallpaperDetailScreen.kt`, `WallpaperApplier.kt`, the Fit Canvas entry point, string resources, tests.
  Acceptance: a picture with fewer pixels than the screen after cropping shows a one-line note on the detail screen; a landscape picture offers Fit Canvas next to Apply; neither blocks applying.
  Complexity: S

- [ ] P3 — Add a museum art category
  Why: public domain paintings add a look no photo source has, with clear rights and no key.
  Evidence: https://openaccess-api.clevelandart.org/api/artworks/?q=landscape&cc0=1&has_image=1 returned 1,594 works; https://api.artic.edu/api/v1/artworks/search?q=landscape&query[term][is_public_domain]=true returned 62,347. Both are keyless.
  Touches: one new client, `ProviderCapability.kt`, `ProviderDisclosure.kt`, `ProviderNetworkPolicy.kt`, `docs/security/network-endpoints.json`, `CategoriesScreen.kt`, tests.
  Acceptance: a "Museum art" category pages through CC0 works from the Cleveland Museum of Art with title, artist, year and museum credit; works smaller than 1080 pixels on the short side are skipped.
  Complexity: M
  Note 2026-12-31: The Met's Open Access API is keyless and asks for no more than 80 requests a second. Its old `v1/search` was retired on 2026-10-01, and `v1.1/search` reaches only the first 10,000 results and ignores `isPublicDomain` (a landscape search returns 34,776 with or without it), so check the flag on each object (https://metmuseum.github.io/; https://collectionapi.metmuseum.org/public/collection/v1.1/search?isPublicDomain=true&hasImages=true&q=landscape). The Library of Congress is keyless too, but blocks for an hour past 20 requests a minute (https://www.loc.gov/apis/json-and-yaml/working-within-limits/). The Rijksmuseum marks some works CC BY 4.0 rather than public domain, so read each work's rights (https://data.rijksmuseum.nl/policy/).

- [ ] P3 — Tell Galaxy owners why their notification sound didn't change
  Why: One UI hides per-app notification sounds behind an advanced switch, so a sound Aura set can seem ignored.
  Evidence: https://community.samsung.com/uk/conversations/galaxy-s26-series/all-apps-playing-same-notification-sound-one-ui-8-5/eu_14317545 (2,388 views)
  Touches: the notification sound success message, string resources, a manufacturer check, a test.
  Acceptance: after setting a notification sound on a Samsung phone, the message offers a link to notification settings and names the "Manage notification categories for each app" switch; other phones see no change.
  Complexity: S

- [ ] P3 — Add bug and broken-source issue forms
  Why: the only template is for crashes, so reports like #52 and #55 arrive without the version, enabled sources or search words.
  Evidence: `.github/ISSUE_TEMPLATE/crash_report.yml`.
  Touches: `.github/ISSUE_TEMPLATE/`.
  Acceptance: a bug form asks for app version, Android version and steps; a "source stopped working" form adds the source name and the message shown; feature requests stay free-form.
  Complexity: S

- [ ] P3 — Host translations where people can edit them in a browser
  Why: new languages need a pull request today. Paperize reached 38 languages after moving to Crowdin.
  Reported: #47
  Evidence: https://github.com/Anthonyy232/Paperize/releases/tag/v4.3.0; `CONTRIBUTING.md:89-98`; `values-zh/` splits strings across two files.
  Recommend: a Crowdin open-source project, because a close peer proved it. Risk: one more account to look after. Fallback: keep pull requests and post a starter file per language in #47.
  Touches: `crowdin.yml`, merging `strings_recent_features.xml` into `strings.xml` per locale, `CONTRIBUTING.md`.
  Acceptance: a contributor can translate a string without cloning the repo; a synced language builds with no duplicate or missing-placeholder errors; the README lists languages above 80 percent.
  Complexity: S

- [ ] P3 — Take the routine library updates in one batch
  Why: small fixes have piled up since the last refresh and none of them needs code changes.
  Evidence: https://github.com/androidx/media/releases/tag/1.11.2; https://github.com/coil-kt/coil/releases/tag/3.7.0; https://developer.android.com/jetpack/androidx/releases/paging; https://github.com/google/ksp/releases/tag/2.3.16
  Touches: `gradle/libs.versions.toml`, `gradle/verification-metadata.xml`, `docs/legal/dependency-notices.lock.json`.
  Acceptance: Media3 1.11.2, activity 1.13.1, Paging 3.5.3, Coil 3.7.0 and KSP 2.3.16 are in; both flavors build and the touched tests pass. Leave Material 3 1.5, Hilt 2.61, Kotlin 2.5 and Media3 1.12 for their own changes.
  Complexity: S
  Note 2026-12-31: AGP 9.5.3, Lifecycle 2.11.1 and Robolectric 4.18.1 also fit this batch. Compose BOM 2026.12.00 maps Material 3 1.5.0, so it goes with the Material 3 change. DataStore 1.3.0 is a minor release and Roborazzi 1.85.0 is well past the 1.77.0 in use and may move screenshot baselines, so give each its own change.
  Note 2027-01-01: zxing 3.6.0 fixes a "QR decode failure for small/native-size images" (https://github.com/zxing/zxing/releases/tag/zxing-3.6.0), which matters for collection import (`service/CollectionExporter.kt:460-464`). kotlinx.serialization 1.13.0 is based on Kotlin 2.4.10 and reverts a breaking change from 1.12.0 (https://github.com/Kotlin/kotlinx.serialization/releases/tag/v1.13.0). core-ktx 1.20.0 (2026-12-16, https://developer.android.com/jetpack/androidx/releases/core) and MockK 1.14.13 (https://repo1.maven.org/maven2/io/mockk/mockk/maven-metadata.xml) fit the batch too. Aura pins 3.5.4, 1.12.0, 1.19.1 and 1.14.11.

## Drain Leftovers — 2026-12-27

What's left of the December batch, plus problems found while building it.

### P1

- [ ] P1 — Check the December batch on a phone before a release
  Why: everything merged on 2026-12-27 passed its JVM tests, and none of it has run on a phone yet.
  Reported: #52, #53
  Touches: a phone on Android 16 or later, one on Android 17, and Android 8 to 11 (an emulator will do), with a debug build.
  Acceptance, sources: a fresh install fills Popular from Commons, and search, all 16 categories, Newest, NASA, Lemmy and the daily pick each load; an upgrade from v6.47.0 with Reddit favorites and a Reddit rotation keeps the favorites and moves the rotation to Popular; an added server on the home network loads after Android 17's local network prompt.
  Acceptance, YouTube: a fresh install and an upgrade from v6.47.0 both report yt-dlp 2026.12.12; an 81 second clip previews to its last second and downloads at full length.
  Acceptance, rotation: in airplane mode a scheduled change and an unlock change apply a saved wallpaper; with nothing saved, one `auto_wallpaper_catch_up` job waits and runs on reconnect; an upgrade keeps its next fire time; Undo and Next work with Aura's process dead; a tapped rotation runs on Android 8 to 11; `ExternalAutomationInstrumentedTest` passes.
  Acceptance, live wallpapers: 30 minutes of dimmed MP4 playback shows no drop in frame rate and no memory growth; the "First frame in" log lines at `b68f02fe` and on `main` are compared and written down; `WallpaperGainmapInstrumentedTest` passes; a fragmented MP4 with no stated length applies on Android 8 and Android 10.
  Acceptance, sounds and downloads: a download cut by airplane mode resumes with a 206 and leaves one copy; killing Aura mid-download brings back a card TalkBack reads and Retry finishes; a restore with two contacts of the same name changes neither; a sound profile's hours end and the earlier ringtone comes back; turning the phone mid-edit keeps the editor and its pick; TalkBack says each preview start and stop once.
  Complexity: M

### P2

- [ ] P2 — Keep the remaining phone-bound records out of Android backup
  Why: Android's own backup still copies records that describe one phone, so a new phone starts with the old one's download trash, boot observations and live wallpaper receipts.
  Evidence: `res/xml/data_extraction_rules.xml` and `res/xml/backup_rules.xml` don't exclude the preference files `database_downgrade_receipt`, `live_wallpaper_liveness`, `live_wallpaper_receipts`, `freevibe_download_trash`, `rotation_boot_observations`, `rotation_trigger_recovery`, `freevibe_sound_feed_cache`, `source_metrics_degradation` and `widget_preview_state`.
  Touches: both rules files, `BackupRulesContractTest`.
  Acceptance: each file is excluded from cloud backup and device transfer or has a written reason to travel, and the test fails when a new preference file is in neither list.
  Complexity: S
  Note 2026-12-31: AGP 9.5 adds an experimental backup and restore test (`android.experimental.enableBackupTest`) that backs up and restores on a connected device and checks the data, which could prove these exclusions on a phone (https://developer.android.com/build/releases/agp-9-5-0-release-notes).

- [ ] P2 — Hold the theme switch's wallpaper to Wi-Fi only
  Why: when the phone changes between light and dark, Aura applies the night variant again and can download the full picture on mobile data, even with Wi-Fi only on.
  Evidence: `SystemThemeListener.applyLastNightVariantWallpaper` calls `applyByLocator` with no network check. Rotation asks `RotationNetworkGate` first.
  Touches: `SystemThemeListener.kt`, `RotationNetworkGate.kt`, tests.
  Acceptance: on mobile data with Wi-Fi only on, or with no connection, a theme change uses a copy that's already on the phone or leaves the wallpaper alone; on Wi-Fi it works as today.
  Complexity: S

- [ ] P2 — Count a source that times out as failing
  Why: a source that hangs until its time limit looks healthy in Settings > Diagnostics, so nobody can tell why a feed is slow or short.
  Evidence: `SourceMetrics.recordFailure` returns early on `CancellationException`, and the `TimeoutCancellationException` that `withTimeoutOrNull` throws in `WallpaperRepository` is one.
  Touches: `SourceMetrics.kt`, the metrics call sites in `WallpaperRepository.kt`, tests.
  Acceptance: a source that runs past its limit records a failure named as a timeout; leaving the screen mid-load still records nothing.
  Complexity: S

- [ ] P2 — Let the widget's Shuffle use any source that's on
  Why: plain Shuffle on the widget only asks Wallhaven, so with Wallhaven off it finds nothing.
  Evidence: `applyRandom` in `FreeVibeWidget.kt` calls `getWallhaven` directly.
  Touches: `FreeVibeWidget.kt`, `WallpaperRepository.kt`, tests. Do it with "Translate the widget's messages".
  Acceptance: Shuffle picks from the sources switched on in Settings; with every source off it says so; with Wi-Fi only on and mobile data, it doesn't download.
  Complexity: S

- [ ] P2 — Re-record the screenshots the December batch changed
  Why: the settings, wallpaper grid and video error baselines still show the old source list and Reddit wording.
  Touches: the baselines under `app/src/test/screenshots/`. Do "Make the wallpaper grid screenshots independent of image load timing" first.
  Acceptance: each new baseline is looked at before it's committed, and a verify run passes.
  Complexity: S

### P3

- [ ] P3 — Bring dropped cards back when Discover returns to For You
  Why: a Discover filter thins the list that's already loaded, so going back to For You leaves the gaps until the next refresh.
  Evidence: `WallpaperStyleActions.setDiscoverFilter` ranks the list the last filter left behind.
  Touches: `WallpaperStyleActions.kt`, `WallpaperBrowseViewModel.kt`, tests.
  Acceptance: switching to a filter and back to For You shows every card that was there before, in its old spot, with no network request.
  Complexity: S

- [ ] P3 — Close the Reddit sign-in entry in `Roadmap_Blocked.md`
  Why: it waits for a Reddit client ID, and Reddit is retired as a source. Recommend: delete the entry and its line in the "How to unblock" table, because nothing in the app would use the ID. Risk: none for users, since saved Reddit pictures don't need it. Fallback: keep it until Reddit ends public access in March 2027.
  Touches: `Roadmap_Blocked.md`.
  Acceptance: no blocked item asks for a Reddit registration.
  Complexity: S

## Research-Driven Additions — 2026-12-31

From the research pass of 2026-12-31.

### P1

- [ ] P1 — Give yt-dlp's video download a file name that ends in `.%(ext)s`
  Why: yt-dlp now warns on output templates that don't end in `.%(ext)s` or an allowed fixed extension, says such templates skip its security checks, and may add the extension itself in a later release. Aura's YouTube video download hands yt-dlp a name ending in `.mp4.pending`, and `pending` isn't an allowed extension, so a later yt-dlp would write beside the path Aura reads. Aura also records the extractor run as a success before its own file check, so a corrupt download can confirm a bad extractor update and throw away the rollback copy.
  Evidence: https://github.com/yt-dlp/yt-dlp/pull/18277 (merged 2026-12-17); https://github.com/yt-dlp/yt-dlp/blob/master/README.md ("will bypass important security checks and lead to inconsistent behavior"); `ui/screens/videowallpapers/VideoDownloadActions.kt:179-183`; `service/VideoWallpaperStorage.kt:307,314`; `service/YtDlpUpdateManager.kt:201-208` (`recordExtractionSuccess()` calls `cleanupRollback()`).
  Touches: `VideoDownloadActions.kt`, `VideoWallpaperStorage.kt`, `YtDlpUpdateManager.kt`, tests.
  Acceptance: the `-o` template ends in `.%(ext)s` and the finished file is moved onto the path `prepareDownloadedVideo` expects, with stray siblings removed on every exit; extraction success is recorded only after `validatePreparedMotionFile` accepts the file; a missing, empty or corrupt output counts as an extraction failure, keeps the rollback copy and falls back to the stream download once; a unit test pins the template; with a yt-dlp nightly built after 2026-12-17, a YouTube video download logs no deprecation warning.
  Complexity: S

### P2

- [ ] P2 — Offer short Commons sound effects as notification sounds
  Why: the only licensed sounds in Aura are the bundled Aura Originals. The online sources that are on (YouTube and TikTok) carry no license per sound. Commons has hundreds of short, licensed effects, and people asking where to get tones complain that the usual ones are "long and boring" or want stock-phone sounds.
  Evidence: of the first 100 files in `Category:Audio files by Gravity Sound` (966 files), all 100 were CC BY 4.0, the median was 2.1 seconds and 64 ran under 10 seconds (https://commons.wikimedia.org/w/api.php?action=query&generator=categorymembers&gcmtitle=Category:Audio_files_by_Gravity_Sound&gcmtype=file&gcmlimit=100&prop=imageinfo&iiprop=size|extmetadata&iiextmetadatafilter=LicenseShortName&format=json&formatversion=2); `Category:Audio files of sound effects` holds 231 more with mixed CC licenses; Commons audio search answered `cirrussearch-too-busy-error` while category listing worked; https://old.reddit.com/comments/1q234vl/; https://old.reddit.com/comments/1s9lktl/. `ProviderCapability.kt:243` lists Commons for wallpapers only. `BundledContentProvider.kt:16,33-35` holds the CC0 Originals. A sound that's applied but not saved keeps only its URI (`SoundApplier.kt:249`), and `LibraryExporter.kt:44-59` has no record of an applied sound's credit.
  Touches: `CommonsRepository.kt`, `WikimediaCommonsApi.kt`, `ProviderCapability.kt`, `ProviderDisclosure.kt`, `SoundLicensePolicy.kt`, `SoundBrowseViewModel.kt`, `SoundsScreen.kt`, `SoundApplyActions.kt`, `SoundEditorViewModel.kt`, `SoundApplier.kt`, `LibraryExporter.kt`, strings in every locale, tests. The hosts are already in `docs/security/network-endpoints.json`.
  Acceptance: a notification sounds section lists Commons files under 10 seconds from those two categories, by category listing only, with author and license on each card; GPL, unknown and non-commercial licenses are skipped; a CC BY or BY-SA sound applied without saving it, directly and after a trim, keeps its author, source page, license and a "changed" mark for the trim through an export and a restore; preview, trim and set as notification work with YouTube and TikTok off; a busy or failed Commons answer shows a retry, not an empty list.
  Complexity: L
  Decided 2026-12-31: the section is on by default, since Commons needs no key and every file states its license. It browses categories only, because Commons search is often too busy to answer.

- [ ] P2 — Give each cropped video its own file so home and lock can play different ones
  Why: WallForge 0.1.3 (2026-12-31) sets a separate video for each screen on Android 14 and later. Aura's engine keeps the file the system described for its surface on Android 16 and later, but every crop writes to the same `live_wallpaper.mp4`, so a second cropped video replaces the first on both screens.
  Evidence: https://github.com/feiniaonn/WallForge/releases/tag/v0.1.3; `service/VideoWallpaperService.kt:181-202`; `ui/screens/videowallpapers/VideoCropScreen.kt:750`; `service/VideoWallpaperStorage.kt:202` stores the path; `VideoWallpaperEngineTest.kt:891` already covers a described path on its own.
  Touches: `VideoCropScreen.kt`, `VideoWallpaperStorage.kt`, the cleanup that removes video files no surface or playlist uses, README, tests, a phone on Android 16 or later.
  Acceptance: each crop gets its own file, and a file stays while any screen, playlist or history entry still points at it; on a phone, cropped video A on the lock screen and cropped video B on the home screen both keep playing after a reboot and after a third video is picked in Aura; the same holds for uncropped videos and for a picker that's cancelled; the README says which Android versions support it.
  Complexity: M

### P3

- [ ] P3 — Add ESA/Webb and ESA/Hubble pictures to Space
  Why: both publish a picture of the week under CC BY 4.0 with no key. Aura's Space category is a search for "space galaxy nebula" across Commons and Wallhaven, with no astronomy source behind it.
  Evidence: https://esahubble.org/copyright/; https://esawebb.org/copyright/; https://esawebb.org/images/potw/feed/ (its enclosure is a 219,397 byte "screen" JPEG with no credit); https://esahubble.org/images/potw/feed/ answered with a stale weekly feed to a research User-Agent and a current one to a browser's; `ui/screens/categories/CategoriesScreen.kt:38`; `data/repository/WallpaperRepository.kt:362-374` routes searches to Commons and Wallhaven only.
  Touches: one new client, `ContentSource` in `Models.kt`, `WallpaperRepository.kt`, `ProviderCapability.kt`, `ProviderDisclosure.kt`, `ProviderNetworkPolicy.kt`, `docs/security/network-endpoints.json`, `CategoriesScreen.kt`, Diagnostics, tests.
  Acceptance: Space shows the latest ESA/Webb and ESA/Hubble pictures with the credit line from each image page, unchanged; pictures under 1080 pixels on the short side are skipped; a feed older than 30 days counts as failing in Diagnostics; only pictures are offered (ESA's music isn't under CC BY, and its videos are out of scope).
  Complexity: M

- [ ] P3 — Count Memory Limiter kills by the exit reason Android 17 QPR2 adds
  Why: from SDK 37.2 the platform reports these kills as `REASON_MEMORY_LIMITER`. Earlier versions put "MemoryLimiter:AnonSwap" in the description, and that text is all Aura matches, so the diagnostics count could drop to zero on QPR2 phones without anyone noticing.
  Evidence: https://developer.android.com/blog/posts/android-17-qpr-2-is-live-in-aosp; `service/AndroidMemoryLimiter.kt:14-31`.
  Touches: `AndroidMemoryLimiter.kt`, the diagnostics code that calls it, tests.
  Acceptance: an exit with reason 17, or with the marker in its description, counts once; a unit test covers both and an exit with neither; on a QPR2 phone or emulator a forced memory-limiter kill shows in Settings > Diagnostics. Needs live validation for the last part.
  Complexity: S

- [ ] P3 — Mark what's on each screen now in Wallpaper History
  Why: people in three peer apps ask which wallpaper is showing and where it came from. Aura's history lists every apply with its date and screen, and `WallpaperHistoryManager.showing()` already works out the newest entry per screen for rotation, but the History screen doesn't show it, and nothing checks that Android still has that wallpaper.
  Evidence: https://github.com/Anthonyy232/Paperize/issues/244 (10 comments); https://github.com/Hamza417/Peristyle/issues/343; https://github.com/muzei/muzei/issues/669 (11 reactions); `service/WallpaperHistoryManager.kt:41-46`; `ui/screens/settings/WallpaperHistoryScreen.kt:146-250`; `WallpaperManager.getWallpaperId(which)` (https://developer.android.com/reference/android/app/WallpaperManager#getWallpaperId(int)).
  Touches: `WallpaperHistoryScreen.kt`, `WallpaperHistoryManager.kt`, `WallpaperApplier.kt` (to store Android's wallpaper ID per screen after each apply), `FreeVibeWidget.kt` (its Shuffle applies without going through history), strings in `values/` and `values-zh/`, tests.
  Acceptance: the entry `showing()` picks for home and for lock carries "On home now" and "On lock now" (or one "On both now"); a later apply, rotation and widget Shuffle included, moves the label; when another app has set that screen since (its wallpaper ID moved), no label shows; card dates follow the phone's 12 or 24 hour setting (line 154 uses a fixed `MMM d, h:mm a`).
  Complexity: M
  Note 2027-01-01: Paperize 5.0.0 (2027-01-01) added "Tap the current Home or Lock wallpaper to see the full photo and copy its filename." (https://github.com/Anthonyy232/Paperize/releases/tag/v5.0.0).

- [ ] P3 — Tell automation apps when Aura changes the wallpaper
  Why: Tasker, MacroDroid and Kustom can tell Aura to rotate, but Aura never says what it applied, so a widget can't show the artist and a task can't react to a change. Kustom reads variables other apps send with `org.kustom.action.SEND_VAR`, and Tasker's plugin library has event conditions for this.
  Evidence: https://docs.kustom.rocks/docs/developers/send_variables_broadcast/; https://tasker.joaoapps.com/pluginslibrary.html; `service/TaskerActionReceiver.kt` only receives; README "Automation"; `Wallpaper` has an uploader and source page but no title (`data/model/Models.kt:42-66`).
  Touches: `WallpaperApplyCoordinator.kt`, `WallpaperApplier.kt`, `AutoWallpaperWorker.kt`, `FreeVibeWidget.kt`, the Undo path in `RotationChangeNotification.kt`, a setting beside External automation, `docs/external-automation.md`, README, tests.
  Acceptance: off by default, and the setting says other apps will see what's applied; when on, each successful apply sends exactly one `com.freevibe.event.WALLPAPER_CHANGED` with screen, source, credit and a title (the source's title, else the uploader and source name), plus a Kustom broadcast readable as `$br(aura, title)$`; no local file path is ever sent; nothing is sent while it's off.
  Complexity: M

- [ ] P3 — Put an Update action on the "update the YouTube extractor" messages
  Why: yt-dlp shipped YouTube fixes on 2026-11-23, 2026-12-05 and 2026-12-12, and Aura's error messages tell people to go find the update row in Settings themselves.
  Evidence: https://github.com/yt-dlp/yt-dlp/releases/tag/2026.11.23; https://github.com/yt-dlp/yt-dlp/releases/tag/2026.12.06; https://github.com/yt-dlp/yt-dlp/releases/tag/2026.12.12; `ytdlp_video_url_update_hint`, `youtube_stream_refused` and `sounds_youtube_unavailable_message` in `strings.xml`. Two of them are plain toasts (`ui/screens/videowallpapers/VideoDownloadActions.kt:74-76,120-132`), one is screen state (`ui/screens/sounds/SoundPlaybackActions.kt:218`), and the consent dialog lives inside `SettingsSoundSection.kt:79`.
  Touches: `VideoDownloadActions.kt`, `SoundPlaybackActions.kt`, the screens that show their errors, `SettingsSoundSection.kt` (pull the consent dialog out so another screen can open it), strings in every locale, tests including `VideoDownloadActionsTest.kt`.
  Acceptance: each of the three messages shows as a snackbar with an Update action that opens the consent dialog; the consent still has to be given each time; the action is hidden while YouTube features are off or an update is already running.
  Complexity: M

- [ ] P3 — Hold the parallax wallpaper still when Remove animations is on
  Why: the weather wallpaper already calms down when Android's Remove animations setting is on, but the parallax wallpaper keeps tilting with the phone, and motion that follows the device is a common trigger for people who turn that setting on.
  Evidence: `service/WeatherWallpaperService.kt:272-281` reads `Settings.Global.ANIMATOR_DURATION_SCALE` and its own `reduce_animations` switch; `service/ParallaxWallpaperService.kt` reads neither.
  Touches: `ParallaxWallpaperService.kt`, tests.
  Acceptance: with Remove animations on, the parallax wallpaper shows its picture with no tilt or drift; turning the setting off brings the tilt back without reapplying; video wallpapers keep playing as chosen.
  Complexity: S
  Note 2027-01-01: doodle-android makes the same call, "Permanent animations (when tilting the device) are optional" (https://raw.githubusercontent.com/patzly/doodle-android/main/README.md).

- [ ] P3 — Take the larger library updates one change each
  Why: the routine batch leaves several updates "for their own changes", and none of them has an item, so they never get done.
  Evidence: Kotlin 2.5.0 (2026-12-02, https://github.com/JetBrains/kotlin/releases/tag/v2.5.0); Hilt 2.61 (https://github.com/google/dagger/releases/tag/dagger-2.61); Compose BOM 2026.12.00, which maps Material 3 1.5.0; DataStore 1.3.0; Roborazzi 1.85.0 (2026-12-30). `gradle/libs.versions.toml` pins Kotlin 2.4.21, Hilt 2.60.1, the 2026.09.00 BOM, DataStore 1.2.1 and Roborazzi 1.77.0.
  Touches: `gradle/libs.versions.toml`, `gradle/verification-metadata.xml`, `docs/legal/dependency-notices.lock.json`, the screenshot baselines for Material 3 and Roborazzi.
  Acceptance: each update lands as its own commit with both flavors building and the touched tests passing; the Material 3 and Roborazzi changes re-record only baselines a person has looked at; Kotlin 2.5 goes with a matching KSP, and a Gradle warning about the tested AGP range is noted, not treated as a failure.
  Complexity: M
  Note 2027-01-01: Firebase BoM 35.3.0 is still the newest (https://dl.google.com/android/maven2/com/google/firebase/firebase-bom/maven-metadata.xml), and `Roadmap_Blocked.md` already asks for it before uploads go live, so this is that change. The pin is `app/build.gradle.kts:419` (34.17.0), outside this item's Touches. In the 35 line, App Check 20.1.1 "Fixed App Check token requests that never completed when the AppCheckProvider didn't return a token" and Storage 23.0.1 "Fixed truncated uploads that were reported as successful." The only library the 35.0.0 major release dropped is the ML model downloader, which "was removed from the BoM" and which Aura doesn't use (https://firebase.google.com/support/release-notes/android). Give it its own change, with the resolved Storage and `foss` graph checks the blocked note asks for.

## Research-Driven Additions — 2027-01-01

From the 2027-01-01 research pass. Evidence and reasoning are in RESEARCH.md.

### P1

- [ ] P1 — Retire the Stability AI wallpaper generator, whose API stopped answering on 2026-12-10
  Why: Stability AI retired every `/v2beta/stable-image` endpoint on 2026-12-10, so every request the full build's generator sends fails, while the README and Settings still offer it.
  Evidence: https://docs.stability.ai/release-notes ("Requests to these endpoints no longer succeed."); `app/src/full/java/com/freevibe/data/remote/stability/StabilityAiApi.kt:19` posts to `v2beta/stable-image/generate/core`; README line 51 and the "AI-generated" row of the provider table.
  Touches: `app/src/full/java/com/freevibe/data/remote/stability/`, `data/repository/StabilityGeneratedWallpaperBackend.kt`, `di/GeneratedWallpaperModule.kt`, `ui/GeneratedWallpaperRoute.kt`, `ui/screens/aigenerate/`, `ui/screens/settings/GeneratedWallpaperProviderSettings.kt` and `data/local/GeneratedWallpaperCredentialBinding.kt` (all under `app/src/full/java/com/freevibe/`), the FOSS stand-ins in `app/src/foss/`, `data/repository/AiWallpaperRepository.kt` (its constructor takes the generation backend, `:34`), `ui/screens/favorites/FavoritesViewModel.kt`, `ui/FreeVibeRoot.kt:562` (`generatedWallpaperRoute`), `tools/provider_credential_storage_check.py` (it requires a Stability row, `:491`), `app/build.gradle.kts`, `app/src/full/res/values*/strings.xml`, `data/legal/ProviderCapability.kt`, `data/legal/ProviderDisclosure.kt`, `data/model/ProviderNetworkPolicy.kt`, `data/local/ProviderCredentialStore.kt`, `docs/security/network-endpoints.json`, README, the privacy policy, tests.
  Acceptance: both flavors compile and `tools/provider_credential_storage_check.py` passes without a Stability row; `AiWallpaperRepository` manages saved generated wallpapers with no generation backend behind it; the full build no longer shows the generator, its Settings row or its key field; `stability_ai_key` is in `RETIRED_CREDENTIALS` (`data/local/ProviderCredentialStore.kt:29`), so an upgraded phone drops the stored key at startup the way Pexels' and Pixabay's were dropped; wallpapers made before still open, apply and rotate and keep their AI label; `api.stability.ai` is gone from `docs/security/network-endpoints.json`; no source file mentions `v2beta/stable-image`; README and CHANGELOG say the generator was retired and why.
  Complexity: M
  Recommend: retire it, because Stability's API now only makes audio, AI art was the top complaint in the 2026 wallpaper app threads, and the generator was off by default and in the full build only. The risk is full-build users who used it losing it. If the owner wants to keep it, keep the backend interface and write one backend for a provider whose terms allow wallpaper use, after a terms review.

### P2

- [ ] P2 — Show the license texts for the yt-dlp, Python and QuickJS payload Aura ships
  Why: the bundled yt-dlp contains ISC code from meriyah and MIT code from astring, and the same payload carries Python 3.12 with its libraries and QuickJS, but Settings > About > Open source licenses lists yt-dlp as Unlicense only and shows nothing for the rest. The two notices do sit inside the file (`yt_dlp_ejs/yt/solver/lib.min.js`, lines 12 and 40), where no user will find them. The two GPL-3.0 libraries on the same path, youtubedl-android and NewPipeExtractor, also need their license text and a link to the exact source.
  Evidence: https://raw.githubusercontent.com/yt-dlp/yt-dlp/2026.12.12/README.md (license section); `docs/security/ytdlp-cve-policy.json` `bundledPayloadSha256` equals the `yt-dlp` line in https://github.com/yt-dlp/yt-dlp/releases/download/2026.12.12/SHA2-256SUMS; `ui/screens/licenses/LicensesScreen.kt:61-62`; `docs/legal/native-compliance.md` ("need version/source disclosure"); `app/build.gradle.kts:436` builds against JunkFood02's fork while the screen links yausername's repo.
  Touches: `ui/screens/licenses/LicensesScreen.kt`, a raw resource with the notice texts, `docs/legal/native-compliance.md`, the notice tools in `tools/` (`tools/native_compliance_inventory.py:86` still points at yt-dlp 2025.11.12), tests.
  Acceptance: the licenses screen shows yt-dlp with meriyah (ISC) and astring (MIT), Python 3.12 (PSF-2.0) and the libraries its payload lists, and QuickJS, each with its full notice text copied from upstream; youtubedl-android and NewPipeExtractor show the GPL-3.0 text (from the generated notices or a hand-written entry) and link the exact source Aura builds, JunkFood02's fork (https://github.com/JunkFood02/youtubedl-android) for youtubedl-android, on the screen and in `docs/legal/native-compliance.md`; the yt-dlp entry says an in-app yt-dlp update can change these parts and links the license section of the version in use; a unit test fails when `bundledPayloadSha256` changes while the notice file still records the old hash, and the native inventory check fails when the youtubedl-android version moves, since a new Python or QuickJS never changes that hash; the notice texts are read from the bundled file, not retyped.
  Complexity: M

### P3

- [ ] P3 — Show Ultra HDR pictures in HDR on the detail and preview screens
  Why: Aura keeps gain maps through apply, crop and the clock overlay, but its own screens draw in SDR, so the one place a user judges a picture before applying it hides the HDR.
  Evidence: https://developer.android.com/media/grow/ultra-hdr/display ("To display Ultra HDR images with the full dynamic range, set the window's color mode to"); no `COLOR_MODE_HDR` or `colorMode` anywhere in `app/src`; `service/WallpaperGainmap.kt`.
  Touches: `MainActivity.kt` or the window of `ui/screens/wallpapers/WallpaperDetailScreen.kt` and `WallpaperPreviewScreen.kt`, tests.
  Acceptance: on an HDR phone with Android 14 or later, an Ultra HDR picture shows brighter highlights on the detail and preview screens than on the grid, and the window goes back to its default color mode when the user leaves them; an SDR picture looks the same as before.
  Complexity: S

- [ ] P3 — Keep gain maps out of community wallpaper uploads, on the phone and on the server
  Why: a JPEG's gain map can hold a second picture that only shows in HDR. A 2026-11-18 paper hides content this way and gets past all six commercial moderation services it tested. Aura's feed cards and reporters see the SDR base, while the applied wallpaper shows the HDR rendition.
  Evidence: https://arxiv.org/abs/2611.25469 ("DRJanus evades detection by all six tested commercial moderation services and nine vision-language models"); `data/repository/WallpaperUploadRepository.kt:434-450` skips the crop when the picture already has the target shape, and `:614` writes it with `Bitmap.compress(JPEG)`, which is how Aura hands the system Ultra HDR wallpapers (`service/WallpaperApplier.kt:400-402`); `functions/src/` has a report handler and no automated check.
  Touches: `data/repository/WallpaperUploadRepository.kt`, `service/WallpaperGainmap.kt`, `functions/src/storageAttestation.ts` (it already reads the JPEG head in `readJpegDimensions`), tests.
  Acceptance: an instrumented test on Android 14 or later runs an Ultra HDR picture with the target shape through the upload encoder and records whether the bytes carry a gain map, and if they do, the encoder clears it first; the server refuses a JPEG whose head carries gain map metadata (`hdrgm` XMP or an ISO 21496-1 block), since a modified client can skip the phone's step; pictures applied from the phone's own gallery keep their HDR. Uploads aren't live yet (the project has no Storage bucket), so this lands before they are.
  Complexity: S

- [ ] P3 — Let the live wallpapers start before the first unlock, as an option
  Why: after a restart, Aura's video, weather and parallax wallpapers stay blank until the phone is unlocked, because none of them can run in direct boot.
  Evidence: `app/src/main/AndroidManifest.xml:138-171` declares the three services without `android:directBootAware`, and nothing in `app/src/main/java` uses device-protected storage; doodle-android lists "Direct boot support (immediately active after device restart)" (https://raw.githubusercontent.com/patzly/doodle-android/main/README.md).
  Touches: `AndroidManifest.xml`, the live wallpaper services, `FreeVibeApp.kt` and the singletons it injects (they start before unlock too, whatever the setting says), a device-protected copy of the current media and settings, a setting that's off by default, `docs/`, tests.
  Acceptance: a phone with a PIN restarts without a crash before the first unlock, with the setting on and with it off, because nothing that starts with the app reads credential-protected storage until `UserManager.isUserUnlocked()`; with the setting on, the live wallpaper shows on the lock screen before the first unlock; with it off, nothing is copied to device-protected storage; the setting says the current wallpaper can be read before unlock; turning it off deletes the copy.
  Complexity: L

- [ ] P3 — Keep a publisher's names, authors and collections when an own source lists them in JSON
  Why: Frames and CandyBar wallpaper publishers already host a JSON file with each picture's name, author and collections, but Aura's own source reader keeps only the picture and thumbnail addresses, so those feeds arrive unnamed and uncredited.
  Evidence: `data/repository/OwnSourceListing.kt:9` (`OwnSourcePicture(val url: HttpUrl, val thumbnail: HttpUrl? = null)`); the publisher template documents "The collections it belongs to, separated by commas" and "you can add wallpapers without publishing an app update" (https://raw.githubusercontent.com/jahirfiquitiva/dashboards-wikis/main/templates/Add-Wallpapers.md).
  Touches: `data/repository/OwnSourceListing.kt`, the own source repository and its `Wallpaper` mapping, tests.
  Acceptance: a Frames-style JSON file shows each picture with its name and author credit, and its collections as categories; a list without those fields reads the same as today; a unit test parses the template's example.
  Complexity: S

- [ ] P3 — Time wallpaper packs by the sun
  Why: pack dayparts start at fixed hours, so "Evening" begins at 5 PM in June and in December. Aura already works out sunrise and sunset for the weather wallpaper.
  Evidence: `service/WallpaperPackManager.kt:53-57` (`MORNING(6, 12, …)` through `NIGHT(21, 6, …)`); `service/SolarCalculator.kt` is used by `WeatherWallpaperService.kt` only; WinDynamicDesktop times its themes "from when the sun is 6 degrees below to 6 degrees above the horizon" (https://github.com/t1m0thyj/WinDynamicDesktop/wiki/Creating-custom-themes).
  Touches: `service/WallpaperPackManager.kt`, `service/SolarCalculator.kt`, the pack settings screen, the location Aura already keeps for weather, tests.
  Acceptance: a pack set to follow the sun applies the right daypart on the first worker run after civil dawn, sunrise, sunset and civil dusk for the saved location (the worker runs every 15 minutes at best, `service/WallpaperPackManager.kt:335-336`); `SolarCalculator` gains civil twilight, the sun 6 degrees below the horizon, next to its sunrise and sunset (`:56`); on a day the sun doesn't cross, and without a location, the pack keeps the fixed hours and says so; unit tests cover a summer, a winter and a polar day.
  Complexity: M

- [ ] P3 — Add an Immich album as a source
  Why: people who keep their photos on a home Immich server can't point Aura at an album. An own source can sign in with a user name and password (`data/remote/OwnSourceAuthInterceptor.kt:32`), but Immich wants an API key and its own album and asset calls. An album Aura reads with the user's key could feed rotation and stay private.
  Evidence: immich-photo-frame "lets you pick which album(s) to display, and remembers your choice" (https://raw.githubusercontent.com/dave-palt/immich-photo-frame/main/README.md); AerialViews reads "Samba, WebDAV or custom feeds" (https://raw.githubusercontent.com/theothernt/AerialViews/master/README.md); Immich checks `Permission.AlbumRead` for albums (https://raw.githubusercontent.com/immich-app/immich/v2.0.0/server/src/controllers/album.controller.ts) and `Permission.AssetView` and `Permission.AssetDownload` for thumbnails and originals (https://raw.githubusercontent.com/immich-app/immich/v2.0.0/server/src/controllers/asset-media.controller.ts); no Immich or WebDAV code in `app/src`.
  Touches: a new repository beside the own source one, `data/remote/OwnSourceAuthInterceptor.kt` or a sibling for the key header, `service/AutoWallpaperWorker.kt` (rotation reads own sources at `:713`), `data/local/ProviderCredentialStore.kt` for the API key, `data/legal/ProviderCapability.kt`, the sources settings, `docs/security/network-endpoints.json` (a user-entered host), tests.
  Acceptance: with a server address and a key holding `album.read`, `asset.view` and `asset.download` and nothing else, the user picks an album and its pictures appear as a source that rotation can use offline once saved; a wrong key or an unreachable server shows a clear error; the key never leaves the phone except to that server, and a redirect to another host drops it.
  Complexity: M

- [ ] P3 — Cap short-term loudness and true peak in "Even out loudness"
  Why: normalizing to -14 LUFS with a -1 dBFS sample-peak ceiling lets a ringtone's loudest three seconds jump well above its average, and sample peaks miss the overs a phone's converter makes between samples.
  Evidence: `service/AudioLevels.kt:26` (`LOUDNESS_TARGET_LUFS = -14f`) and `:75` (the ceiling reads `stepPeak`); EBU R 128 s1 adds Maximum Short-term Loudness to "avoid overly dynamic short-form programmes" (https://tech.ebu.ch/files/live/sites/tech/files/shared/r/r128s1.pdf); libebur128 "Implements M, S and I modes" and true-peak scanning (https://raw.githubusercontent.com/jiixyj/libebur128/master/README.md).
  Touches: `service/AudioLevels.kt`, `service/AudioTrimmer.kt`, the editor's loudness text, tests.
  Acceptance: a clip whose short-term maximum would pass the cap after gain gets less gain, and the editor says why; the ceiling uses a 4x oversampled true peak; unit tests match libebur128's reference values on its test files.
  Complexity: M

- [ ] P3 — Keep trimmed ringtones clean on a phone speaker
  Why: a cut that lands mid-waveform clicks, and heavy bass distorts small speakers. Pixel owners hear pops in the stock tones themselves.
  Evidence: https://hn.algolia.com/api/v1/items/43090182 ("the low frequencies are too much for the tiny pixel speakers", "every tone, except 103, has a pop noise early on in the playback"); `service/AudioTrimmer.kt:110-114` cuts without re-encoding when both fades are zero, and the only filters in `service/AudioLevels.kt` are for measuring.
  Touches: `service/AudioTrimmer.kt`, the sound editor, tests.
  Acceptance: an optional low-cut at about 120 Hz and a 5 ms de-click fade at each end apply on export, both off by default; turning either on moves a fade-free trim from the lossless cut to a re-encode, and the editor says so; a unit test checks the PCM handed to the encoder starts and ends at zero gain on both channels.
  Complexity: S

- [ ] P3 — Suggest an end point that loops cleanly for a looping ringtone
  Why: Aura writes `ANDROID_LOOP=true` so a ringtone repeats, but the user picks the end by ear, and most hand-picked ends jump when the tone starts over.
  Evidence: `service/AudioTrimmer.kt:78` (`ANDROID_LOOP=true`); `ui/screens/editor/SoundEditorViewModel.kt:839` (`shouldLoopTrimPreview`) only previews the loop; PyMusicLooper can "Automatically find seamless loop points within any audio file." (https://raw.githubusercontent.com/arkrow/PyMusicLooper/master/README.md).
  Touches: `service/AudioLevels.kt` or a new loop finder beside it, `ui/screens/editor/SoundEditorViewModel.kt`, the editor screen, tests.
  Acceptance: a "Find a loop end" action proposes an end near the current one whose last beat matches the first, and the loop preview plays it; the user can take it or keep their own; a unit test finds the period of a synthetic looped signal.
  Complexity: M

- [ ] P3 — Suggest where to cut a video wallpaper so the loop doesn't jump
  Why: the video editor has a loop window, but nothing helps the user find an end frame that matches the start, so most loops show a visible jump.
  Evidence: `service/Media3VideoExport.kt:75-77` (`videoClipWindow(loopStartMs, loopEndMs)`); `service/WallpaperContentFingerprints.kt:61` already computes a picture fingerprint; wallpaper-engine-baker's "Generation checks loop seams, image quality, composition and hardware decoding." (https://raw.githubusercontent.com/isshiki-works/wallpaper-engine-baker/main/README.md).
  Touches: `service/Media3VideoExport.kt`, the video crop or trim screen, `service/WallpaperContentFingerprints.kt`, tests.
  Acceptance: "Find a loop end" samples frames near the chosen end, scores each against the start frame on the visible crop with a color comparison, and moves the end to the best one; the existing fingerprint reads luma only (`service/WallpaperContentFingerprints.kt:62`), so it can only narrow the candidates; an optional short crossfade on export hides what's left; a unit test picks the right frame from a synthetic clip that includes a frame matching the start in luma but not in color.
  Complexity: M

- [ ] P3 — A slideshow live wallpaper that changes pictures without re-theming the phone
  Why: every static change goes through `WallpaperManager`, which makes the system rebuild its colors and can recreate open activities. A live engine that draws the rotation itself can crossfade, pan slowly, change on a double tap or when the screen turns off, and leave the theme alone.
  Evidence: Paperize offers "a crossfade between wallpapers, **Double-Tap to Change**, **Change on Screen Off**" (https://raw.githubusercontent.com/Anthonyy232/Paperize/main/README.md); immich-photo-frame's "Ken Burns: zoom in/out, pan left/right/up/down, or random" (https://raw.githubusercontent.com/dave-palt/immich-photo-frame/main/README.md); "When setting the wallpaper, it will automatically destroy and reload the current activity." (https://api.stackexchange.com/2.3/questions/71414373?site=stackoverflow&filter=withbody); none of Aura's three engines handles `COMMAND_TAP`.
  Touches: a new `WallpaperService` in `service/`, `AndroidManifest.xml`, `service/AutoWallpaperWorker.kt` (hand the next picture to the engine when it's active), `service/LiveWallpaperColors.kt`, the rotation settings, tests.
  Acceptance: with the slideshow engine set, rotation crossfades to the next picture on its schedule, on a double tap, or on screen off as chosen; the engine publishes colors only when the user asks for re-theming; battery use over a night with the screen off matches a static wallpaper's.
  Complexity: L

- [ ] P3 — Pick the Material You preview colors the way the phone does
  Why: the detail screen shows "Material You" colors picked by androidx.palette and Aura's own gray filter, while the phone picks its seed with Material Color Utilities, so the preview can promise a theme the phone won't use.
  Evidence: `service/ColorExtractor.kt:88` (`Palette.from(bitmap).maximumColorCount(16)`), `service/ColorAccentSelector.kt`, `ui/screens/wallpapers/WallpaperDetailScreen.kt:571`; Material Color Utilities can "Rank colors for suitability for theming" (https://raw.githubusercontent.com/material-foundation/material-color-utilities/main/README.md), under Apache 2.0.
  Touches: `service/ColorExtractor.kt`, `service/ColorAccentSelector.kt`, `ui/screens/wallpapers/WallpaperDetailScreen.kt`, `gradle/libs.versions.toml`, the licenses screen, tests.
  Acceptance: the preview's seed comes from MCU's quantize and score steps; for a handful of test pictures it matches the seed a Pixel picks after applying them, recorded in the test notes; the Fit canvas swatch keeps its own sampler.
  Complexity: M

- [ ] P3 — Tell dual-SIM users that a SIM with its own ringtone keeps it
  Why: Aura sets the default ringtone (`service/SystemSoundOriginals.kt:98`). A phone that gives each SIM its own ringtone keeps that one, so on a dual-SIM phone "Set as ringtone" can look like it reached only one SIM, and nothing says why. Android 17 reads those per-SIM ringtones with `getRingtoneUriForPhoneAccountHandle` and has no public setter for them.
  Evidence: "I am using setActualDefaultRingtone but it is only setting ringtone to sim one." (https://api.stackexchange.com/2.3/questions/70924295?site=stackoverflow&filter=withbody); https://developer.android.com/reference/android/media/RingtoneManager (`getRingtoneUriForPhoneAccountHandle`, added in API 37); `service/SoundApplier.kt` and `service/SystemSoundOriginals.kt` have no SIM handling.
  Touches: `service/SoundApplier.kt`, `service/SystemSoundOriginals.kt`, the apply confirmation in `ui/screens/sounds/`, strings, tests. No new permission: `READ_PHONE_STATE` stays out.
  Acceptance: on Android 11 and later, when `TelephonyManager.getActiveModemCount()` is above 1 (it needs no permission, and it's a sign of a dual-SIM phone rather than proof of two active SIMs), the confirmation after setting a ringtone adds one line saying a SIM with its own ringtone keeps it, with a button that opens the sound settings; on a single-modem phone nothing changes.
  Complexity: S

- [ ] P3 — Give Xiaomi phones their own wallpaper advice: "Set both" for live wallpapers, and HyperOS 3's fixed, darkened wallpapers
  Why: Xiaomi's system picker ignores "Lock screen" alone for a live wallpaper, so a user who picks it gets nothing. HyperOS 3 also turns off scrolling for ordinary wallpapers and darkens them, so a wide crop from Aura lands cut off and dim.
  Evidence: Rift 2.1.10 tells Xiaomi users to pick "Set both" for that reason (https://github.com/dipesht16/Rift/releases/tag/v2.1.10); "HyperOS 3 removed scrolling wallpapers from the official wallpaper-setting UI and forcibly disables scrolling for normal wallpapers at the software level." (https://raw.githubusercontent.com/BlizzardAn225/HyperOS3ScrollSetter/main/README.md); awesome-shizuku lists a tool that "Restores scrolling wallpapers and disables forced darkening on HyperOS 3/4" (https://raw.githubusercontent.com/timschneeb/awesome-shizuku/master/README.md); `service/OemBatteryGuidance.kt` already detects Xiaomi for battery advice.
  Touches: `service/OemBatteryGuidance.kt` or a sibling for wallpaper advice, `ui/LiveWallpaperLauncher.kt`, `service/WallpaperApplier.kt`, the crop screen, strings, tests.
  Acceptance: on a Xiaomi phone, Aura says to pick "Set both" before it opens the system live wallpaper picker; on HyperOS 3, the crop screen starts on a single-screen crop and a one-line note explains the darkening and where the system setting is; other phones see no change. This needs a check on a Xiaomi phone, which the test pool doesn't have.
  Complexity: S
