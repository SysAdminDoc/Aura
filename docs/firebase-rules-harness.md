# Firebase Rules Harness

Aura now tracks Firebase deploy/test configuration for community backend rules:

- `database.rules.json` for Realtime Database.
- `storage.rules` for Cloud Storage upload blobs.
- `firebase.json` for emulator/deploy rule file mapping.
- `docs/community-backend-manifest.json` for deploy-target, CLI, script, and
  backend file hash evidence.
- `tools/community_backend_manifest.py` for deterministic manifest write/check
  mode.
- `test/firebase/database.rules.test.mjs` for Realtime Database emulator rules
  coverage.
- `test/firebase/storage.rules.test.mjs` for Storage emulator rules coverage.

## Local Verification

Install the pinned local tooling once:

```powershell
npm install
```

Run the Realtime Database rules suite:

```powershell
npm run test:database-rules
```

Run the Storage rules suite:

```powershell
npm run test:storage-rules
```

Run both suites together:

```powershell
npm run test:firebase-rules
```

Verify the deployable backend manifest:

```powershell
py -3 tools\community_backend_manifest.py --mode check
```

These commands start local Firebase emulators through the project-local
`firebase-tools` dependency and run Node's built-in test runner. A Firebase
login is not required for local emulator execution; the CLI may still print an
unauthenticated warning.

## Local verification

Aura does not use remote build workflows. After changes to Firebase rules,
emulator config, npm lockfiles, rules tests, this runbook, or the admin-claims
runbook, install the pinned npm dependencies with `npm ci` and run:

```bash
python3 tools/community_backend_manifest.py --mode check
python3 -m unittest discover -s test/tools -p '*_test.py'
npm run test:firebase-rules
```

Run the same commands before committing or deploying rules.

## Current Realtime Database Policy

Tracked `database.rules.json` now loads in the Realtime Database emulator and
covers:

- public reads for `community_sounds` and `community_wallpapers`;
- authenticated owner creates for new community upload metadata;
- owner or custom-claim admin deletes for upload metadata;
- private `/owner_uploads/{uid}` indexes readable and writable only by the owner
  or admins;
- authenticated report creation with reporter UID validation;
- admin-only report reads, report resolutions, takedown receipts, quota
  ledgers, and dedupe ledgers;
- takedown receipt validation that requires the current community upload
  metadata row to contain the same `storagePath` and uploader UID recorded in
  the receipt;
- delete receipt state transitions for `STARTED`, `SUCCEEDED`, and `FAILED`
  retry evidence after the initial handle-matched receipt is created;
- private `/community_upload_deletions/{publicId}` tombstones that allow an
  owner `OWNER_DELETE` row only in the same write that removes that owner's
  live upload metadata with the same `storagePath`, plus admin-created takedown
  rows, admin-only reads, owner-prefix Storage path validation, and admin-only
  updates. A tombstone with no upload behind it is refused;
- private `community_user_blocks` rows readable by the blocker/admins plus
  admin-only `community_blocked_by` reverse indexes;
- `shared_collections/{token}` rows written only by the `publishSharedCollection`
  callable (or an admin), public reads until `expiresAt` (or 30 days after
  `createdAt` for older rows without it), owner/admin removal, a fixed field
  set, and bounded payloads; and
- denial for the old unused `collection_shares` path.

The emulator pass also keeps the rules file deploy-compatible: no top-level or
inline pseudo-comment properties, and prefix checks use Realtime Database string
methods such as `beginsWith()`.

## Current Storage Policy

Tracked `storage.rules` allow:

- public reads for committed community upload blobs under `sounds/{uid}/...` and
  `wallpapers/{uid}/...`;
- owner-only sound creates under `sounds/{uid}/...`;
- owner-only wallpaper creates under `wallpapers/{uid}/...`;
- owner or custom-claim admin deletes;
- no updates/overwrites after create; and
- no access to unmanaged paths.

The rules enforce app-matched ceilings:

- sounds: supported audio MIME type and `20 MB` maximum;
- wallpapers: `image/jpeg` and `4 MB` maximum.

## Audit Note

`npm audit --audit-level=moderate` currently reports a moderate transitive
`uuid` advisory through `firebase-tools` -> `gaxios`. npm only offers a forced
downgrade to `firebase-tools@13.13.3`. Aura keeps the current `firebase-tools`
pin for emulator compatibility and treats this as a dev-test-tool dependency
risk until the upstream CLI dependency graph publishes a non-downgrade fix.

## Remaining Work

- The Cloud Storage lifecycle and orphan cleanup policy for abandoned upload
  objects lives in `docs/community-storage-lifecycle-policy.md`. On 2026-11-30
  the project had no Storage bucket and the database held no upload rows, so the
  orphan report against that day's export came back empty. Run it again once the
  bucket exists and holds objects.
- `firebase deploy --only database --dry-run` passed against the production
  project on 2026-11-30. Repeat it before each rules deploy.
