# Saved originals and optimized copies

Aura keeps source quality separate from device playback needs. Saving a wallpaper or sound publishes the received bytes to MediaStore without re-encoding them. Video wallpaper imports and feed downloads use a named file in Aura's private original-media directory. Each history row records the source page, a SHA-256 digest, media type, dimensions, codec, duration, size, and HDR state when Android can identify it.

Applying compatible media reads the saved original directly. Aura creates an optimized copy only when a crop or visual treatment changes pixels, an image is too large for the target display, or a motion format needs a safer H.264 MP4. Sound edits and unsupported audio containers use a separate M4A or selected editor output. The copy name is derived from the original digest and apply settings, so repeating the same action reuses the valid file.

Video feed reapply verifies the saved original before any network request. A previously saved Reddit or YouTube video can therefore be reapplied offline. If its size or digest no longer matches, Aura fetches a fresh source instead of trusting the damaged file.

The Downloads screen labels both files. Deleting an optimized copy clears only that working file. The saved original and its provenance remain available, and Aura recreates the copy on the next apply if it is still needed. Deleting the complete download retains both parts during the existing Undo window.

## Failure and storage behavior

Optimized output is written to a pending file, checked for size and media metadata, then moved into place. Aura keeps at least 16 MiB free beyond the expected output. A storage error, interrupted encoder, invalid output, or database failure removes the pending work and leaves the original byte-identical. If a replacement or deletion cannot be recorded, Aura also retains the earlier working copy.

Original motion files and optimized copies are device-local media. Android cloud backup and device transfer exclude their directories, just as portable library export excludes device-specific file paths. User-visible MediaStore originals remain under Android's normal media ownership rules.

If a saved file moves or its permission is lost, Aura keeps the library row and
offers Relink. Wallpaper and sound replacements keep a persisted Android
document grant. Relinked videos are copied byte-for-byte into
`files/media_originals/` and verified again before the new locator is committed.
An incompatible or likely different file changes nothing until the user accepts
the warning. See [`docs/local-media-relink.md`](local-media-relink.md).

## Downloads that stop partway

A download that stops keeps the bytes it already has in `cache/downloads/`, next to a small record of where they came from. That happens when the connection drops, when it's cancelled, and when Android closes the app. Unfinished downloads come back under Active in Downloads the next time Aura starts, each with a Retry. Aura keeps the six most recent for three days, and Clear cache removes them.

Retry asks the server for the missing bytes only. It can do that when the server gave the file a strong `ETag`, or gave it no `ETag` at all and a `Last-Modified` time at least a second older than the response. Everything else downloads from the start:

- A weak `ETag` (`W/"..."`) promises a file that looks the same, not the same bytes. HTTP doesn't allow a range request to rest on one, or on the `Last-Modified` time sent beside it.
- A signed link carries a new signature every time it's made. Aura carries on when only the part after the `?` changed and the `ETag` is strong and still matches. A signed link with just a date, or one that moved to another host or path, starts over.
- A server that never says how long the file is, or that ignores range requests, always sends the whole file.

A file that arrived in full but couldn't be saved, for example because storage was full, is saved on Retry without contacting the server. If the picture was replaced online in between, you get the one that was downloaded.

## HDR behavior

An unchanged Ultra HDR wallpaper is streamed from its encoded original, which avoids flattening its gainmap. Android 14 and newer are probed for a gainmap when metadata is recorded. The HDR original is never overwritten.

A transform draws onto a new bitmap, and drawing copies only the SDR half of the picture, so each one gives the result its gainmap back (`WallpaperGainmap.kt`):

| Transform | What happens to the gainmap |
| --- | --- |
| Night variant, darken, editor filters, resizing | Kept as it is, or resized along with the picture |
| Crop, split crop | Cropped with the picture |
| Fit canvas | Placed with the picture, with no extra brightness on the canvas around it |
| Clock overlay, editor text and stickers | Kept, except under the lettering, which would otherwise be lit up by the sky behind it |
| Depth portrait | Lost. The editor says the wallpaper will be applied in SDR as soon as the portrait is composed |

The result goes to Android as a JPEG, because `WallpaperManager.setBitmap` saves a PNG and a PNG has no gainmap. A reusable copy that still has its gainmap is an HDR copy. One that lost it is labeled `SDR working copy`.
