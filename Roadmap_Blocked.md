# Aura — Blocked Roadmap Items

> Items here wait on the owner: a console sign-in, or a billing, legal or product
> decision. Work that a build or a test device can settle belongs in ROADMAP.md.
>
> Every blocker here was re-tested on 2026-11-30. Move an item back to ROADMAP.md
> when its blocker is resolved.

---

## Blocker: External Authorization and Legal Review

Checked 2026-11-30: the repository and its local configuration hold no Reddit client
registration, no YouTube authorization record and no legal decision on the GPL components.

- **P1 — Move Reddit's core feeds to registered OAuth and deletion reconciliation**
  - Current state: Reddit is intentionally Aura's default wallpaper and video
    source. Reddit stopped serving `.rss` in November 2026, so both feeds now read
    the anonymous `.json` listings. The app and its local configuration contain no
    Reddit OAuth client ID or approved API registration.
  - Re-tested 2026-12-05 (issue #52): anonymous reads no longer work anywhere we
    tried. A multi-subreddit listing (`/r/a+b/hot.json`, which the home feed uses)
    redirects to the Reddit front page, JSON and RSS alike, whatever the user
    agent. A single-subreddit `.json` listing answers 403 "blocked by network
    security" on a home connection and on a phone's cellular data, from curl and
    from the app's own client. old.reddit.com redirects to a login wall and `.rss`
    is a 404. The app now says Reddit turned it away instead of showing an empty
    feed, and other enabled sources still fill it, but Reddit content itself
    waits on this item.
  - Blocker: Reddit must approve and issue the installed-app client identity.
    Shipping an invented or maintainer-personal identity would not satisfy the
    API terms or provide a durable release transport.
  - Resume when the release owner supplies the approved client ID and registered
    user-agent identity. Implement anonymous installed-client tokens, safe
    refresh, 401 retry, 429 backoff, paging, deletion reconciliation, diagnostics,
    and fixtures while keeping Reddit first in wallpaper and video discovery. The
    OAuth listings use the JSON shape `RedditListingParser` already reads.

- **P0 — Gate YouTube extraction and offline actions by authorization and release channel**
  - Current state: YouTube-first discovery is intentional. NewPipe and yt-dlp
    currently resolve, download, convert, and apply streams in GitHub-channel
    builds, while Play builds exclude YouTube.
  - Blocker: YouTube's terms require service permission or authorization from
    YouTube and the applicable rights holder for download behavior. The
    repository has no written authorization record that an automated change can
    truthfully substitute for.
  - Resume when the release owner provides a reviewed authorization record that
    names permitted channels and actions. Then enforce it in provider capability,
    repository, download, conversion, wallpaper, and tone paths while retaining
    official playback and attribution for unapproved actions.

- **P0 — Resolve GPL obligations for the combined APK**
  - Current state: the MIT repository packages NewPipeExtractor v0.26.5 under
    GPL-3.0-or-later and youtubedl-android 0.18.1 under GPL-3.0. FFmpeg left the
    APK on 2026-10-31, and the NewPipe pin now reads the same in the build and in
    `docs/legal/dependency-notices.lock.json`.
  - Blocker: selecting compatible distribution terms or removing the GPL
    components is a legal decision. Automated edits cannot decide whether the
    APK is a combined work or what corresponding-source and installation
    obligations apply.
  - Resume after counsel or a documented owner legal review selects the path.
    Apply that decision consistently to the app license, source archive, build
    scripts, notices, dependency locks, and release artifacts.

---

## Blocker: Needs a Native Chinese Reader

- **P3 — Native-speaker pass on the Simplified Chinese screens** (Reported: #47)
  - Current state: every key is translated and `tools/locale_parity_check.py` holds keys, placeholders, plurals and quote escaping in step with English. Nobody who reads Chinese natively has looked at the strings on a phone.
  - The translations live in two files, `values-zh/strings.xml` and `values-zh/strings_recent_features.xml`. Android merges them, so a key goes in one or the other, never both.
  - Wording to check first: the editor preset names (`editor_preset_moody`, `editor_preset_noir` as 黑色电影), "repository" as 仓库 in `settings_ytdlp_consent_*`, Do Not Disturb as 勿扰模式 in `contact_picker_dnd_*` and `settings_perm_dnd*`, `rotation_health_row_boot_receiver`, and 叠加 in `settings_wp_clock_overlay_*`.
  - Unblocks when: a native speaker reviews Chinese screenshots of browse, apply, the contact picker and the error states.
  - Checked 2026-11-30: no native reader has come forward on #47 yet. The language picker check needs no reader, so it moved to ROADMAP.md.

---

## Blocker: Firebase Console / Owner Actions

The code for these has shipped. Each one waits on the owner's Firebase console sign-in or on billing.

Re-tested 2026-11-30 with the signed-in Firebase CLI: Identity Toolkit still answers `CONFIGURATION_NOT_FOUND` to an anonymous sign-up, `firebase functions:list` finds no functions, and the project has no Storage bucket. The live database holds votes, vote counts, voters, moderation rows and one creator profile, with no uploads, reports, follows or shared collections. Against that export the upload backfill planner found nothing to backfill and the orphan report came back empty, and `firebase deploy --only database --dry-run` passed against the production project. The entries that waited only on those runs are gone.

- **P1 — Turn on Firebase Authentication so community sign-in and admin moderation work**
  - Why: Firebase Auth was never set up on `aura-1b494` (the Identity Toolkit config answers `CONFIGURATION_NOT_FOUND` and the project has no users), so `ensureSignedIn()` fails on every install and every signed-in community action fails before it reaches the backend. Since the private database rules went live on 2026-09-30, a global hide from the app also needs an account with the `admin` claim.
  - Needs: the owner signed in to the Firebase console: Authentication, Get started, then enable Anonymous. The API route (`identityPlatform:initializeAuth`) answers `BILLING_NOT_ENABLED` on Spark, while the console's own Get started doesn't need billing.
  - Then: open Aura on the phone the owner moderates from, find its new anonymous UID in the Authentication users list, and grant `admin: true` (`docs/firebase-admin-claims.md`, or Identity Toolkit `accounts:update` with `customAttributes` using the CLI login). Until then, hide content globally with `npx firebase database:set /moderation/<contentId> true --project aura-1b494`.
  - Acceptance: a fresh install signs in anonymously; an admin hide from the app lands in `/moderation`; a non-admin hide stays on that phone.
  - Moved from ROADMAP.md 2026-10-13: the console step needs the owner's sign-in.

- **P1 — Deploy the community functions, then finish the vote migration**
  - Why: production has never had a Cloud Function (the Cloud Functions, Cloud Build and Artifact Registry APIs were never enabled), so votes aren't recorded, and reports, follows, blocks, profile edits and collection links all fail. The private database rules went live on 2026-09-30 ahead of the functions. `/vote_counts` was seeded by running the backend's own `seedLegacyVoteCounts` locally against production (33 rows, 36 votes) and the 35 legacy vote markers were backfilled, so counts and Top Voted already read the new paths. Cloud Storage for Firebase isn't enabled and the project has no bucket (`aura-1b494.firebasestorage.app` doesn't exist), so community uploads need that too.
  - Needs: Firebase Auth (item above) and the Blaze plan on `aura-1b494`. The project is on Spark, and the account the Firebase CLI is signed in to has no Cloud billing account, so the functions dry run stops at enabling Artifact Registry. At current usage Blaze stays inside its no-cost quotas, but it needs a card and has no hard cap, so set a budget alert.
  - Steps: `npx firebase deploy --only functions:community --project aura-1b494` (it also creates the Scheduler jobs for `pruneExpiredSharedCollections` and `seedLegacyVoteCounts`); create the default Storage bucket and deploy `storage.rules`; check the seeding job's "Seeded legacy vote counts" log line. Once most installs run 6.46.1 or later, export the database, run `python tools/community_vote_privacy_backfill.py --database-export <export.json> --output <update.json> --drop-legacy`, apply it with `firebase database:update / <update.json> --project aura-1b494`, then delete the `seedLegacyVoteCounts` export from `functions/src/index.ts`.
  - Acceptance: a vote from a phone raises its `/vote_counts` row; a real community sound upload finalizes; a collection link made on one phone imports on the other; the prune job shows a successful run in the Functions log.
  - Moved from ROADMAP.md 2026-10-13: needs Blaze billing with a card on the owner's account.
  - After the bucket exists: list its objects and run `tools/community_storage_orphan_report.py` against a fresh export. Until then there's nothing to report.
  - Note 2026-12-31: before uploads go live, move the `full` flavor to Firebase BoM 35.3.0 or later. The pin is at `app/build.gradle.kts:419` (34.17.0), not in the version catalog, and the resolved Storage should read 23.0.1 with the `foss` graphs still free of Firebase. Its Storage 23.0.1 fixes "truncated uploads that were reported as successful", and Aura uploads with `putFile` and `putBytes` (`data/repository/UploadRepository.kt:150`, `data/repository/WallpaperUploadRepository.kt:147`). BoM 35.0.0 raised minSdk to 24, under Aura's 26 (https://firebase.google.com/support/release-notes/android).

- **NX-7 — Favorites sync via Firestore + Google sign-in**
  - Waits on Firebase Authentication (first item) with the Google provider turned on. The toolchain upgrade it also waited on has landed.

- **P0 — Register App Check and turn on enforcement** (Cycles 1 and 9)
  - Shipped: debug and release providers, quota policies, callable handlers, Android clients, emulator tests.
  - Remaining: App Check registration and debug-token registration in the Firebase console, a metrics burn-in, then direct-rule tightening and RTDB/Storage enforcement.
  - Blocker: the console sign-in, and enforcement on callables needs the functions deployed.

- **P0 — Prove the report, moderation and takedown callables live** (Cycles 1, 9 and 13)
  - Shipped: report dialogs and intake, the admin queue and its actions, the block system, callable handlers, Android clients.
  - Remaining: full callable protocol coverage against the deployed functions, live invocation and deploy evidence through `tools/community_callable_rollout_receipt.py`, then direct-rule tightening.
  - Blocker: nothing is deployed until the Blaze item above.

- **P2 — Prune provider catalogs when a source deletes or revokes an item** (Cycles 3 and 13)
  - Shipped: Room metadata, UI badges, the unavailable-source state and the remote-gone classifier.
  - Remaining: provider catalog reload pruning and the community moderation hookup. Both call the functions above.

- **P0 — Publish the deletion request page and run the first real deletion** (Cycles 4 and 12)
  - Shipped: owner indexes, delete methods, Storage rules, tombstones, the deletion planner, lookup, review, simulator, executor, receipts, the web intake checks and local cleanup. The planner ran clean against the 2026-11-30 export.
  - Remaining: a hosted HTTPS intake page with its public request copy (`docs/support/community-account-deletion-web-url.json` is still `pendingOwnerUrl`), then one owner-run Auth and upload deletion with its receipt.
  - Blocker: the owner picks where the page is hosted and which inbox takes the requests, and there is no account to delete until Authentication is on.

- **P2 — Community data receipt/export surface** (Cycle 12)
  - Identity panel, deletion code, toolchain shipped.
  - Remaining: owned upload IDs, follow/vote counts, export output, live hosted URL. Needs the callables and the hosted page above.

- **P2 — Community backend operations runbook** (Cycle 9)
  - Manifest, gate and runbook shipped.
  - Remaining: a takedown SLA, which is the owner's call on the response time to commit to, and owner/admin deletion verification once Authentication is on.

- **P1 — Verify and rotate repository-exposed provider credentials**
  - Category: security
  - Where: current `app/google-services.json:18`; historical commits
    `2f2b53a4`, `b275e969`, `d96439fd`, `b17eb50f`,
    `ed077643`, `de3fb151`, `e958e75b`, and `2c616f12` for
    Pexels/Pixabay defaults.
  - Problem: provider keys remain recoverable from public history, and the
    current Firebase client key is necessarily shipped but its API/package/SHA
    restrictions cannot be verified from the repository.
  - Evidence: current-run redacted gitleaks history scan covered 1,105 commits
    and reported 12 hits: two Firebase client-config revisions plus ten
    Pexels/Pixabay default-key revisions. No secret value was recorded in this
    roadmap.
  - Fix: In the provider consoles, revoke/rotate every historical Pexels/Pixabay
    key and verify no usage continues. In Google Cloud/Firebase, restrict the
    Android client key to the package/signing certificate and only required
    APIs. Add redacted restriction/rotation evidence and a reviewed gitleaks
    allowlist only for the expected Firebase client config.
  - Acceptance: Old provider keys receive unauthorized responses; new keys are
    absent from Git/history and supplied only through the existing local or
    owner-controlled path; Firebase rejects another package/signing identity;
    a redacted current/history scan has no unreviewed finding.
  - Confidence: Needs-repro
  - Effort: S
  - Blocker: requires Pexels, Pixabay, Google Cloud, and Firebase owner access.
  - Checked 2026-11-30: still needs the Pexels, Pixabay and Google Cloud dashboards. None of them has a route that works without the owner's sign-in.
  - Note 2026-12-31: Aura no longer sends a Pexels or Pixabay key, so revoking the old ones only stops copies that v6.47.0 and older still use.

---

## Blocker: Content Curation / Human Judgment

- **N-5 (remaining)** — Aura Originals bundled CC0 sound pack
  - Infrastructure + manifest schema shipped. Remaining: moderator review pass to curate 200-500 CC0 sound entries into `assets/aura_originals_manifest.json`.
  - Checked 2026-11-30: the manifest is still empty. Which sounds ship in the app is the owner's pick.

- **P3 — Microsoft Spotlight daily-image source**
  - Blocker: Microsoft documents Spotlight content endpoints as Windows product endpoints, not
    as a supported public image API with redistribution and attribution terms. Community clients
    reverse-engineer the endpoint, but that is not enough to pass Aura's provider policy gate.
  - Resume when Microsoft publishes a stable third-party endpoint and terms that permit the
    requested opt-in wallpaper use, or when the release owner records an explicit legal decision
    accepting the current terms and endpoint risk.
  - Checked 2026-11-30: no owner decision is recorded, and the endpoint is still a Windows product endpoint with no third-party terms.

- **P2 — Warn before a contact ringtone write that a SIM copy, a second account or a shared number will keep it from ringing**
  - Current state: after writing, Aura reads the contact back through the picker's URI grant and reports a ringtone the contact didn't keep, with the likely causes and fixes. The warning before the write isn't built.
  - Blocker: telling a SIM copy, a second account or another contact with the same number apart takes `RawContacts`, `Phone` and `PhoneLookup` queries, and every one of them needs `READ_CONTACTS`. Aura asks only for `WRITE_CONTACTS` on purpose, and `ContactPermissionContractTest` asserts `READ_CONTACTS` stays out of the manifest.
  - Resume when the owner decides whether a runtime `READ_CONTACTS` request, asked only on the contact screen, is worth it. If yes: treat a `sim` segment in the account type as SIM (`vnd.sec.contact.sim`, `com.android.contacts.sim`, MIUI's misspelled `com.anddroid.contacts.sim`), leave messaging overlay accounts (WhatsApp, Signal, Telegram) out of the account count or nearly every contact gets flagged, flag a number whose `PhoneLookup` resolves to a different contact, and update the privacy docs and the contract test in the same change.
  - Checked 2026-11-30: `ContactPermissionContractTest` still holds `READ_CONTACTS` out of the manifest, and no decision is recorded.

---

## Blocker: Waiting on an Upstream Release

- **P3 — Define a plugin source ABI that Muzei sources can use (NX-5)**
  - Why: carried over from the Next tier. The 2026-12-22 note scoped it to reading other apps' Muzei sources, with "Publish the current wallpaper to Muzei" (ROADMAP P2, #54) covering the other direction.
  - Blocker: a Muzei source plugin can't be read by any app but Muzei, because `MuzeiArtProvider` is guarded by a signature permission. Muzei's current artwork is readable while Muzei is the active wallpaper, but that's one picture, not its sources (https://github.com/muzei/muzei/blob/main/muzei-api/src/main/java/com/google/android/apps/muzei/api/provider/MuzeiArtProvider.kt). Muzei #900 (2026-12-29) asks for Muzei to serve images to other live wallpapers (https://github.com/muzei/muzei/issues/900).
  - Resume when: Muzei ships a way for other apps to read its sources, or the owner decides Aura should define its own plugin format instead.
  - Complexity: L. Moved from ROADMAP.md 2026-12-31.

- **P3 — Move to Media3 1.12 once it's stable**
  - Why: the Videos tab opens the next clip early with Media3's preload manager now, and 1.12 fixes a leak in it. It also cuts sample buffer memory by about 6 percent on 4 KiB page phones and about 20 percent on 16 KiB page phones (https://github.com/androidx/media/releases/tag/1.12.0-beta01).
  - Blocker: Google Maven has 1.12.0-rc02 (2026-12-21) as the newest build and no stable 1.12.0 yet (https://github.com/androidx/media/releases/tag/1.12.0-rc02).
  - Touches: `gradle/libs.versions.toml`, `gradle/verification-metadata.xml`, `docs/legal/dependency-notices.lock.json`, `VideoPreviewPlayers.kt`.
  - Acceptance: the stable 1.12 is in, the video preview tests pass, and ten minutes of scrolling the Videos tab on a phone shows no memory growth.
  - Complexity: S. Moved from ROADMAP.md 2026-12-31; it goes back when 1.12.0 is published.

## Roadmap file hygiene

`ROADMAP.md` is actionable only. Blocked work stays in this file, and duplicate
blocked-roadmap variants are normalized to this exact filename:
`Roadmap_Blocked.md`.

---

## How to unblock

| Blocker | Action needed |
|---------|--------------|
| Authorization and legal | Owner supplies the Reddit client ID, the YouTube authorization record and the GPL decision |
| Native Chinese reader | A native speaker reviews the Chinese screens |
| Firebase Console | Owner signs in to the Firebase console, turns on Authentication, moves the project to Blaze, registers App Check, grants Custom Claims |
| Human judgment | Owner picks the CC0 sounds and decides on Spotlight and `READ_CONTACTS` |
| Upstream release | Muzei opens its sources to other apps; Media3 publishes 1.12.0 |
