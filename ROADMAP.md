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
  Why: parallax wallpapers, smart crop, and depth portraits rest on a Play-services beta artifact published 2023-11-06 and never promoted to stable. If it is withdrawn or crashes, three advertised features stop working in the `full` flavor — and they are already absent from `foss`, which the README feature table does not mention, in the very artifact IzzyOnDroid would ship.
  Evidence: `app/build.gradle.kts:345-349` pins the `play-services-mlkit-subject-segmentation` beta as `fullImplementation` with a comment noting no bundled artifact exists; `SmartCropDetector.kt`, `DepthPortraitComposer.kt`, `ParallaxWallpaperService.kt`; `app/src/foss/java/com/google/mlkit/vision/segmentation/subject/SubjectSegmentation.kt` is a stub; README's feature table does not distinguish the flavors.
  Touches: `docs/distribution/` (a dependency-risk record), README feature table, `tools/fdroid_preflight.py`, `SmartCropDetector.kt`, `DepthPortraitComposer.kt`, `ParallaxWallpaperService.kt`.
  Acceptance: a record names the artifact, its 2023 publish date, the three features that depend on it, and the chosen response if it is withdrawn or crashes; all three features degrade visibly rather than silently when segmentation is unavailable, and tests cover those paths; the README states which features the FOSS build omits; the preflight asserts the README statement matches the `foss` source set.
  Complexity: S

  Note 2026-08-23: upstream issue googlesamples/mlkit#1017 reports an uncatchable API 36 SIGSEGV in the exact beta1 artifact. Before choosing a fallback, run the full release build through `SmartCropDetector`, `DepthPortraitComposer`, and `ParallaxWallpaperService` on API 36; if reproduced, prevent inference on affected devices until a patched artifact or tested replacement is available. Confidence: Needs live validation in Aura.
  Note 2026-12-22: the artifact is still 16.0.0-beta1 from 2023.

- [ ] P3 — Claim the distribution and discovery surfaces that are currently empty
  Why: Aura is the highest-starred FOSS Android ringtone project under GitHub `topic:ringtone`, a topic that is nearly empty. It is on no awesome-list, and `offa/android-foss` has a one-entry wallpaper section and no live-wallpaper or ringtone section at all. This is the cheapest reach available and it needs no code.
  Evidence: `offa/android-foss` wallpaper section lists one app; `vvolas/Awesome-Live-Wallpaper` is Android-specific and dead since 2016; `w3teal/awesome-ringtone` does not list Aura.
  Touches: no app code; README topics, external PRs, `docs/distribution/channel-strategy.md`.
  Acceptance: `docs/distribution/channel-strategy.md` records which lists were submitted to and when, with links; GitHub topics are set. Topics and external PRs are GitHub writes, so each one waits for Matt's go-ahead.
  Complexity: S
  Note 2026-12-22: topics are set. Recommend: submit to `pcqpcq/open-source-android-apps` first, because its only bar is a public source link. Obtainium's catalog asks for 100 stars, and Aura has 64.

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

- [ ] P1 — Finish turning license terms into action limits
  Why: a picture that bars derivatives can't open in the editor now, and credit and license stay with it in history, the cache and collections. Sharing and edited copies still ignore the license.
  Touches: `WallpaperLicensePolicy.kt`, the detail screens' share actions, the editor's save and share paths, string resources, tests.
  Acceptance: an item whose license bars redistribution can't be shared as a file; an edited copy of a CC BY-SA picture carries the author, the license and a "changed" note when it's saved or shared; every blocked action says why, in the app's language (the policy's reasons are English text in code).
  Complexity: M
  Note 2026-12-22: Commons brings CC BY-SA pictures into the default feed, so edited copies need the same license and credit when shared.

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

- [ ] P3 — Define a plugin source ABI that Muzei sources can use (NX-5)
  Why: carried over from the Next tier. It waited on the toolchain upgrade.
  Complexity: L
  Note 2026-12-22: "Publish the current wallpaper to Muzei" covers the opposite direction for #54. Do that first and keep this one for reading other apps' Muzei sources.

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
  Touches: `gradle/wrapper/`, `app/build.gradle.kts`, `functions/package.json` and its lock file, `settings.gradle.kts`, `gradle/verification-metadata.xml`, `docs/legal/dependency-notices.lock.json`.
  Acceptance: the wrapper runs 9.9.4 with its published checksum; the resolved graph shows jackson-core and jackson-databind at 2.18.11 or later and protobufjs at 7.6.6; JitPack is limited to the NewPipe groups with `includeGroup`; both flavors build and the touched tests pass.
  Complexity: S

- [ ] P1 — Settle Pexels and Pixabay against their terms
  Why: Pexels says wallpaper apps aren't allowed even with a personal key, and Pixabay's terms of 2026-10-20 bar standalone wallpaper distribution. Aura still offers both.
  Evidence: https://help.pexels.com/hc/en-us/articles/4405588861721; https://www.pexels.com/api/documentation/; https://pixabay.com/service/terms/; `ProviderCapability.kt:434,463`; `ProviderDisclosure.kt:216` links a terms page that's gone.
  Recommend: retire both through `legacy(...)`, because the terms are explicit and Commons and Wallhaven fill the gap. Risk: people who added keys lose a source. Fallback: keep Pixabay for existing keys and ask it for written permission.
  Touches: `ProviderCapability.kt`, `ProviderDisclosure.kt`, `WallpaperRepository.kt`, `VideoWallpapersViewModel.kt`, `VideoFeedActions.kt`, `FreeVibeWidget.kt` (the "pixabay" source), API key settings, onboarding style queries, README, tests.
  Acceptance: no request goes to either service; saved items keep opening with their credit; stored keys are deleted on upgrade, the way retired Freesound keys were; a widget set to Pixabay moves to Popular.
  Complexity: M
  Note 2026-12-27: half written and never compiled, kept off `main` with the YouTube paging work.

### P2

- [ ] P2 — Publish the current wallpaper to Muzei so Kolorette can follow it
  Why: Kolorette takes its colors from Muzei's image provider, which only Muzei can own. Aura can supply that image as a Muzei source.
  Reported: #54
  Evidence: https://github.com/muzei/muzei/blob/main/muzei-api/src/main/java/com/google/android/apps/muzei/api/MuzeiContract.kt; Aura's live engines already publish colors through `onComputeColors`, and Kustom reads those as `wpcolor1` (https://docs.kustom.rocks/docs/reference/functions/si/). Needs live validation.
  Touches: a `MuzeiArtProvider` from `muzei-api`, `WallpaperHistoryManager.kt`, `AndroidManifest.xml`, a setting that's off by default, `docs/`, tests.
  Acceptance: on a phone, a Kustom widget using `$si(wpcolor1)$` is checked against each of Aura's three live wallpapers and the result recorded; with Muzei installed and Aura picked as its source, Muzei's artwork changes within a minute of an Aura apply, and a Kustom widget in Kolorette's setup follows it; nothing is shared while the setting is off.
  Complexity: M

- [ ] P2 — Make onboarding's style picks and promises true
  Why: styles search Wallhaven now that it's on by default, but the Commons pictures in Popular still ignore them, and onboarding never says which sources are on.
  Evidence: `onboarding_style_body` and `onboarding_ready_body` in `strings.xml`; `WallpaperRepository.getDiscover` sends the style query to Wallhaven, Pixabay and Pexels only.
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

- [ ] P2 — Bundle Android's own ringtones as a classics pack
  Why: the only offline sounds are 25 Aura Originals, and Android's own tones are Apache-2.0, so they can ship inside the app.
  Evidence: https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/data/sounds/Android.bp declares `Android-Apache-2.0`; the ringtone folder holds about 50 OGG files in 5.9 MB.
  Touches: `app/src/main/res/raw/`, `assets/aura_originals_manifest.json` or a sibling manifest, the Sounds screen, `NOTICE`, `docs/legal/`, tests. Settles the open curation question in `Roadmap_Blocked.md` N-5.
  Acceptance: a "Classics" group plays, trims and applies with no network; every file's license is checked against its own folder and credited in-app and in `NOTICE`; the arm64 APK grows by less than 8 MB.
  Complexity: S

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

- [ ] P2 — Test the live services against Android 18's memory limits
  Why: Android 18 applies soft memory limits to apps running media or special-use services with nothing on screen, which is how Aura's rotation trigger and sound preview run.
  Evidence: https://developer.android.com/about/versions/18/features-and-changes; `AndroidManifest.xml:179,193`.
  Touches: an Android 18 beta emulator, `RotationTriggerService.kt`, `AudioPlaybackService.kt`, every `ACTION_SEND` intent, `FreeVibeApp.kt` StrictMode setup.
  Acceptance: with `adb shell am memory-limiter manual <pid> 120MB`, rotation and background preview keep running for 30 minutes or the measured peak is recorded with a fix; every share intent sets `FLAG_GRANT_READ_URI_PERMISSION`; debug builds turn on `detectImplicitUriPermissionGrant()`.
  Complexity: S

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

- [ ] P3 — Explain the 2027 install changes in the README
  Why: phones will ask for a one-time 24 hour step before installing apps from unverified developers, and Aura is installed from GitHub.
  Evidence: https://support.google.com/android/answer/17588095; https://developer.android.com/developer-verification/guides/faq; `docs/distribution/developer-verification.md`.
  Touches: `README.md` install section, `docs/distribution/developer-verification.md`.
  Acceptance: the install section says in three sentences or fewer what the step is, when it starts, and that it's done once per phone; the doc carries the dates from Google's pages.
  Complexity: S

- [ ] P3 — Take the routine library updates in one batch
  Why: small fixes have piled up since the last refresh and none of them needs code changes.
  Evidence: https://github.com/androidx/media/releases/tag/1.11.2; https://github.com/coil-kt/coil/releases/tag/3.7.0; https://developer.android.com/jetpack/androidx/releases/paging; https://github.com/google/ksp/releases/tag/2.3.16
  Touches: `gradle/libs.versions.toml`, `gradle/verification-metadata.xml`, `docs/legal/dependency-notices.lock.json`.
  Acceptance: Media3 1.11.2, activity 1.13.1, Paging 3.5.3, Coil 3.7.0 and KSP 2.3.16 are in; both flavors build and the touched tests pass. Leave Material 3 1.5, Hilt 2.61, Kotlin 2.5 and Media3 1.12 for their own changes.
  Complexity: S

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

- [ ] P3 — Move to Media3 1.12 once it's stable
  Why: the Videos tab opens the next clip early with Media3's preload manager now, and 1.12 fixes a leak in it.
  Evidence: https://github.com/androidx/media/releases/tag/1.12.0-rc02
  Touches: `gradle/libs.versions.toml`, `gradle/verification-metadata.xml`, `docs/legal/dependency-notices.lock.json`, `VideoPreviewPlayers.kt`.
  Acceptance: the stable 1.12 is in, the video preview tests pass, and ten minutes of scrolling the Videos tab on a phone shows no memory growth.
  Complexity: S
