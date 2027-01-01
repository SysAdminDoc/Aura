# Changelog

All notable changes to Aura will be documented in this file.

## Unreleased

- **Pexels and Pixabay are retired as sources**: Pexels doesn't allow wallpaper apps, even with your own key, and Pixabay's October terms don't allow handing out its pictures as wallpapers. So Aura doesn't ask either one for anything new. Their tabs, Settings rows and key fields are gone, and a key you saved for them is deleted the first time the update starts. Wallpapers and videos you saved from them still open, apply, edit and share with their credit. A rotation set to Pixabay or Pexels moves to Popular, and the widget's Pixabay button shuffles Popular now.
- **Popular runs on Wikimedia Commons now**: a fresh install opens on Commons' featured pictures, which need no key and no sign-in. Each one keeps its author, source page and license, and tapping the license opens its text. One switch in Settings covers Commons and Wikimedia's Picture of the Day. If no source answers, Popular says why instead of showing nothing. Refs #52.
- **Reddit is retired as a source**: Reddit stopped answering apps that don't sign in, so its feeds came back empty and a fresh install opened on an error. Aura doesn't ask Reddit for anything new anymore. Wallpapers and videos you saved from it still open, apply, share and export with their credit. If your tab or rotation was set to Reddit, it moves to Popular, and a backup from an older version restores everything except its Reddit feeds. Refs #52.
- **Search, Categories and Collections work on a fresh install**: Wallhaven is on by default now (it needs no key), and Commons answers the subjects it has categories for. A search asks every source you have on at the same time, so one that fails doesn't hide what the others found. An error only shows when all of them failed, and it names them. If nothing you have on can search, the screen says so and offers to turn on Wallhaven. Searches like "dark amoled black" find pictures now too. Refs #52.
- **Newest is sorted by date**: it used to mix Wallhaven's uploads with Pixabay's popular list and then sort by quality, so the same pictures sat at the top for days. It now merges Commons' quality pictures and Wallhaven's uploads by the date each one was added. Refs #53.
- **Cards stay where they are**: loading more pages, or favoriting, applying or skipping a wallpaper, used to reshuffle the whole grid. New pages go under the cards you've already seen, and undoing a skip puts the card back in its old spot. Refs #53.
- **The daily wallpaper comes from sources that are on**: the notification only knew Bing and Wallhaven, which were both off by default, so nothing ever showed up. It picks from Wikimedia, Commons, NASA, Bing and Wallhaven now, skips the ones you've switched off, and won't repeat yesterday's picture. The notification also shows who made it and follows your language.
- **NASA's picture of the day is back**: NASA's old address stopped answering, so Aura reads the new one, without a key. Days with a video are skipped, the photographer's credit is kept, and NASA has its own switch in Settings. WallYou's developers found the new address first, so thanks to them.
- **Lemmy reads communities that still post**: the one community Aura followed hasn't had a new post since April. It now reads wallpapers@lemmy.ca and photography@lemmy.world, and drops a community that goes quiet for 60 days. Pictures from Lemmy and Bing that didn't fit on a page of Popular used to be skipped for good, and they show up now.
- **YouTube sounds and videos play to the end**: YouTube was cutting streams off partway, so previews stopped and downloads failed with "HTTP 403". Aura ships yt-dlp 2026.12.12 now (thanks to the yt-dlp project) and swaps out an older copy the first time it starts. If YouTube still refuses a link, Aura asks for another one, and a sound preview carries on from where it stopped.
- **Your own server as a wallpaper source**: Settings > Advanced external services > Your own sources takes any https address that answers with a picture, a list of pictures or a web server's folder page, with an optional user name and password. The pictures get their own tab under Wallpapers and can be a rotation source. It's off until you add an address, each address shows how many pictures it has or what went wrong, and your login is only ever sent to that server. On Android 17, Aura asks before it reaches a server on your home network.
- **Wallpapers made on your phone**: Wallpapers > menu > Make a pattern draws a wallpaper at your screen's exact size, with no internet connection. Pick from six patterns and seven sets of colors, including your phone's own Material You colors, then apply, favorite or download it like any other wallpaper.
- **Rotation that works anywhere**: "Patterns made on this phone" is a new rotation source. It draws a new wallpaper each time and never needs a connection.
- **Favorites and collections rotate offline**: with no connection, or on mobile data with Wi-Fi only on, rotation now picks from the favorites or collection pictures that are already on your phone. It only waits for a connection when none of them are.
- **A row for rotations that are waiting**: Settings > Diagnostics > Background work now shows the rotation that's waiting for a connection on its own line, so its result no longer replaces the regular schedule's.
- **Undo and Next on wallpaper changes**: after rotation changes your wallpaper, a silent notification offers Undo, which puts the last wallpaper back, and Next, which moves on to another one. Both work when Aura isn't open. To turn it off without stopping rotation, use Settings > Wallpapers > Undo and Next in a notification.
- **Run now and the tile work on Android 8 to 11**: a rotation you asked for yourself failed before it started on those versions, and so did the Aura Originals download.
- **Wi-Fi only covers the widget too**: applying a saved wallpaper on mobile data still downloaded its thumbnail for the widget. It waits for Wi-Fi now.
- **More for Tasker and MacroDroid**: with External automation on, an automation can now pick a wallpaper from one of your collections, choose the home screen, lock screen or both, and pause or resume rotation. Settings > Diagnostics > External automation lists the IDs to use and the last 20 calls. ROTATE_NOW and SHUFFLE_NOW work as before.
- **Lock wallpaper position**: a new switch in Settings > Wallpapers cuts each wallpaper you set to your exact screen size, so it doesn't slide when you swipe between home screens. Some launchers still zoom or shift a wallpaper themselves.
- **Ultra HDR wallpapers stay Ultra HDR**: on Android 14 and newer, a wallpaper with HDR highlights keeps them through the night variant, darkening, cropping, Fit canvas, the clock overlay, and the editor's filters, text and stickers. Before, any of those turned it into a standard picture. A depth portrait still can't keep them, and the editor says so as soon as you compose one.
- **Dim behind icons works on video wallpapers**: an MP4 live wallpaper now darkens like a GIF does, and a double tap shows it at full brightness for 3 seconds. Dimming a video uses a little more battery. With dimming off, nothing about video playback changes.
- **Dim behind icons reaches GIF and parallax wallpapers**: the switch only ever worked on the weather wallpaper. The setting now lists every wallpaper it affects.
- **A broken clip doesn't freeze a video playlist**: one clip that couldn't play could stop a short playlist for good. Aura leaves it out after two tries and the rest keep playing.
- **Videos that don't say how long they are**: Aura now measures these clips before setting one as a live wallpaper. If it can't tell the length it says so, where it used to set the clip without checking.
- **The next video is opened early**: while one video preview plays, Aura already loads the start of the next, in the Videos tab and in the full-screen preview. Previews also stop while Aura is in the background and carry on when you come back.
- **Pause a full-screen video preview**: there's a pause button in the top corner.
- **Credit stays with a picture**: a wallpaper opened from history, the offline cache or a collection had lost its author, source page and license, and so did one you applied from Preview. They all keep them now. A picture whose license rules out changes can't be opened in the editor, even when the license is also non-commercial.
- **Sharing leaves your private pictures out**: a shared collection carried the address of every picture in it, including ones that only exist on your phone. Aura leaves those out and tells you how many. Shared collections and library backups also carry each picture's author, source page and license.
- **Likes and reports skip private pictures**: a picture from your phone, a pattern or one from your own server has no Like or Report button anymore, and nothing about it reaches the community service.
- **Downloads keep going when you leave the screen**: a wallpaper or sound download started from its detail screen now finishes after you go back.
- **Unfinished downloads show up right away**: a download that Android cut off is back under Active with a Retry as soon as Aura starts. Retry can also carry on when a signed link has been renewed, and stopping a download closes its connection at once.
- **A new favorite's offline copy is safe at startup**: a picture you saved right as Aura was starting could lose its offline copy to the startup cleanup.
- **Skip silence at the start of a sound**: the sound editor can start your export at the first thing you can hear, and the waveform shows where that is before you save.
- **Even out loudness**: the sound editor can bring a quiet sound up, or a loud one down, to the same level as the rest. It stops before the sound would distort.
- **A waveform that matches the sound**: MP3, AAC and OGG files used to get a waveform that had little to do with what you heard. It now comes from the sound itself.
- **Undo in the sound editor keeps your changes in the export**: undoing back to a fade or a speed change could leave Lossless cut on, and the saved sound came out without them.
- **Vibration patterns for your sounds**: pick one of four patterns in the sound editor and it plays along whenever you preview that sound, there or in Sounds on this phone. It's saved with the sound, stays with it when you give it to a contact, and goes along in theme packs. Android doesn't let apps choose how your phone vibrates for calls and alarms, so the editor links to the sound settings for that.
- **Preview start and stop are read out in more places**: with TalkBack on, Device sounds and the sound editor now say which sound is playing and when it stops, the way the Sounds feed does. "Loaded" and "Preview stopped" also go away after a few seconds, so they aren't one more thing to swipe past.
- **Sound actions fit at the largest text size**: on a narrow phone with text at 200 percent, Contact was cut off under a sound. Trim, Contact, Save and Share each get their own row there.
- **Contact ringtones are in the scheduled backup**: the automatic backup used to save only your favorites. It now also remembers which contact got which ringtone from Aura, and importing that file from Favorites puts them back. If two contacts share a name, Aura leaves both alone and tells you.
- **Use default sticks after moving to a new phone**: a contact ringtone brought over from an old phone came back with the next backup even after you put that contact on the default ringtone. It now stays gone.
- **Use default shows when a backup still has the ringtone**: if you changed a contact's ringtone back in your Contacts app, Aura kept the old one in its backups with no way to take it out. Pick the contact in Aura and Use default is there now.
- **Clearer wording about contacts in backups**: Settings said contact data never leaves your phone. Aura doesn't upload it, but backup files name the contacts you gave a ringtone, and a folder that syncs to the cloud takes them along. The Contacts permission row and the backup folder row both say so now.
- **Moving to a new phone brings over less clutter**: Android's own backup copied the old phone's lock screen clock and video wallpaper settings, which then disagreed with what Settings showed, and it could switch External automation back on. Those stay behind now.
- **Changes to the 24H pack and sound profiles show right away**: if you swapped a picture or a sound while Aura was busy switching to the old one, the old one stayed until the next time of day. The change now shows at once. Closing Settings right after picking a picture doesn't lose the pick any more either.
- **Old 24H pack pictures are let go**: restoring a backup or importing a theme pack kept Aura's access to every picture the old pack used. Aura now gives up access to the ones nothing uses.
- **Restored sound profiles ask when a sound is missing**: a profile brought back on another phone could play a completely different sound. Aura now looks for the same sound by name. If it isn't on this phone, the profile leaves that sound alone, and Edit sound profiles shows which one to pick again.
- **Theme packs bring their profile sounds along**: a sound profile in an imported theme pack switched on at its hours but changed nothing. Its sounds are now added to your phone's ringtones, notifications and alarms, so they play. Importing the same pack twice doesn't add them twice.
- **A theme pack's ringtone, notification sound and alarm come along**: Aura remembered them as files your phone couldn't play, so they were gone after a restart. They're now found by name on your phone or added to its sounds, and each keeps its vibration pattern.
- **A failed crop leaves your video wallpaper alone**: cropping a video threw away your last cropped video before the new crop was ready, even when it was the wallpaper you were using. If the crop then failed, the wallpaper was left pointing at a file that was gone. The old file now stays until the new one is finished.

## v6.47.0 (2026-12-06)

- **Popular isn't empty when Reddit turns Aura away**: Reddit shut down the RSS feeds Aura used for Reddit wallpapers, videos and search, so the feed came back empty or showed a raw error. Aura reads Reddit's JSON listings now, and posts Reddit marks 18+ stay out unless you allow adult content. Reddit has also started refusing apps that read it without signing in, and since a fresh install has nothing else turned on, Popular sat blank. Now when Reddit says no, Popular shows wallpapers from Lemmy's wallpaper community and the NASA and Wikipedia pictures of the day, which are all on from the start. The same goes for a Retry right after a failed load, when Aura has to wait a minute before it can ask Reddit again. If nothing at all comes back, Popular and search say Reddit refused (or that you're offline) instead of showing an empty screen. Refs #52.
- **Wallpapers land the way Preview showed them**: Aura let your phone pick the crop, and many phones show the left edge of a wide picture, zoomed in for parallax. That left a desktop wallpaper looking like a small slice of itself. Aura now hands over the same centered crop Preview's Fill shows, measured against the whole screen. Fit Canvas also measures the whole screen now, navigation bar included. Refs #51.
- **Hide works with community features off**: a wallpaper's Hide button only showed up with community features on, and they're off by default. Hiding from the feed looked like it worked, but the wallpaper came back on the next load. A hide only ever stays on your phone, so it's always there now and it sticks. Undo still brings it back, and Hidden items in Library lists it. Refs #50.
- **Fewer phone photos in the Reddit feed**: wallpaper subreddits are full of people posting a photo of a phone and asking where its wallpaper came from. Posts flaired Request or Help, and titles like "what wallpaper is this" or "looking for this", are left out of Reddit wallpapers, videos and search now. Refs #50.
- **Favorites work from their offline copy**: a favorite with a saved copy failed with "Something went wrong" when you downloaded it, alone or through Download all wallpapers. Edit, Crop, the split crop and parallax couldn't open it either. They all read the copy on your phone now, and go back to the web once the copy is gone.
- **A favorite keeps its web address**: opening a favorite, removing the heart and adding it back stored the path of the copy on your phone instead of the picture's address, so it stopped working once that copy was cleaned up. Collections, history, Share and Report had the same mix-up. They all keep the real address now. A favorite that already lost its address has nothing left to recover it from, so it needs saving again from its source.
- **Removing an AI favorite removes its file**: the generated picture used to stay behind on your phone after you took the heart off.
- **Aura remembers what you had open**: if Android closed Aura in the background, the wallpaper or sound you were looking at was gone when you came back. Saving that selection had never worked. It's restored now, along with the list you opened it from.
- **Trim works on Aura Originals**: Trim on a bundled sound stopped with an error about a URL scheme and left you on an empty editor. It opens the sound now.
- **Videos waits for Reddit instead of giving up**: Reddit takes about one anonymous request a minute, shared by every feed in the app. Opening Videos right after Wallpapers used to say the sources didn't respond. Other sources show straight away now, a line tells you Reddit's on its way, and the feed fills in by itself. An older saved page is used when there is one.
- **Search opens with the cursor in the field**: the search icon on Wallpapers, Videos and Sounds opened the field but left the keyboard closed, so you had to tap a second time.
- **Wallpaper search finds wallpapers on a fresh install**: search only asked Wallhaven, Pexels and Pixabay, and a fresh install has just Reddit on, so every search, tag and Library Search hand-off ended on "No results". Library Search also called wallpaper providers disabled. Search asks Reddit now too, and when Reddit's one-a-minute budget is spent it says so and fills in by itself. This does mean the words you type go to Reddit when its source is on, and the privacy policy says so. Video search still filters on your phone. Categories and Collections show up on a fresh install as well, since they run on search, and the thin categories now search one plain word (Technology used to find nothing on Reddit, Flowers just four posts).
- **Video quick searches show results**: Newest and the Quick searches list ended on "No matches" on a fresh install, because the default Portrait filter threw out every wide clip they found. A search now keeps what it found when none of it fits, and those cards carry the usual crop badge. Browsing with no search stays strict. A typed search also matches Reddit titles by each word instead of the whole phrase, and with All selected the empty message doesn't tell you to switch the All filter.
- **Record ringtone shows that it's recording**: the mic started right after you allowed it, with nothing on screen to say so. The only way to stop was a menu row. Recording now opens the same timer window as community uploads, with Stop and Discard, and the sound arrives in the editor named for when you recorded it instead of `community_1793535545870`.
- **Contacts can go back to the default ringtone**: Assign to Contact could set a sound but offered no way back, and after a set its card still read as if nothing had happened. Once a contact has its own ringtone the card says so and offers Use default ringtone, and a later backup restore won't bring the old sound back.
- **The YouTube sound tab opens with sounds in it**: its default search was the one word "Ringtones", which mostly finds long compilations, so the 45 second limit left nothing and the tab said "No YouTube sounds found". It now moves on to a search that does find something, and the field shows which one that was. A search you type yourself is left as you wrote it.
- **Color tone only shows when it can work**: the swatches search through Wallhaven, so with that source off a tap closed the sheet and changed nothing. They're hidden until Wallhaven is on, and a color that's already set can still be cleared.
- **Related looks mean something**: a Reddit wallpaper offered chips for `reddit` and its subreddit, which only found posts mentioning those words. Those are gone, along with labels like `bing` and `daily` on other sources.
- **The 4K+ filter is called High res**: it has always kept QHD wallpapers too, while the 4K+ label on a card means real 4K, so the chip now says what it does.
- **Similar stops leading nowhere**: the button searches through Wallhaven, which a fresh install has off, so tapping it dropped you back on the feed with a banner about retrying that never would. A second tap did nothing at all. Similar and the palette's color chips now show up only when they can return something, and tapping the same tag, color or Similar again after you've moved on runs it again.
- **Cropping a Reddit video works**: Reddit clips arrive as a playlist of segments, and crop saved the playlist's text and tried to cut that, so all you got was a "crop failed" message. It fetches the segments first now. The Smart button had the same trouble on those clips and did nothing at all. It works there too, and it tells you if it can't read a frame.
- **Rotation health stops calling good rotations failures**: every wallpaper change in a release build was written down as a failure with a scrambled name, so the screen said the last rotation failed and Last change stayed on Never. Background receipts for the Aura Originals download had the same fault.
- **Run now does what it says**: with rotation off it reported a queued rotation and then changed nothing. It runs now, and when the schedule has gone missing it builds it back, as the screen always promised.
- **Rotation health reads the real schedule**: the interval showed hours as minutes, so 12 hours read as 12 minutes. The screen also ignored the scheduler, so it said rotation was off while the scheduler was running it.
- **Favorites go by their title**: a saved Reddit or Bing wallpaper has no name of its own, so TalkBack read an internal code like `rd_1xkfzq7` and the undo message said "Removed rd_1xkfzq7". They use the post's title now.
- **Cleaner separators in the app's text**: status lines, like the one that says Off when no external triggers were recorded, used a spaced hyphen as a dash. They use a middle dot or plain punctuation now, in English and Chinese.
- **The privacy policy mentions ML Kit's logs**: the full build's smart crop and parallax use Google's ML Kit, which sends its own diagnostic logs while the picture stays on your phone. The policy, the README and the store notes now say so.
- **Firebase tooling patched**: the Cloud Functions packages are down to no known vulnerabilities (there were five, one of them critical). The development tools went from 37 advisories to 20, none critical, and what's left sits inside Firebase's own dependency tree.
- **Settings shows a yt-dlp check when it happens**: after an update, the extractor row kept saying it was waiting to be checked even once a search had already checked it, until you restarted the app. A check or a rollback from any screen now reaches the row straight away.
- **Rotation sources read by their real names**: Settings and Rotation health showed Discover, My Favorites and Bing Daily in English whatever your language, and Rotation health showed the raw word `reddit` on older installs. They use the same translated names as the source picker now, and an old Reddit setting reads as Discover, which is what's been rotating all along. Refs #47.
- **FOSS builds don't offer collection links**: Show QR code, the link field and the QR image button could only ever fail there, since a FOSS build has no backend to hold a shared link. The menu now says Share file, and Import opens a shared JSON file.
- **Play a list of videos as your live wallpaper**: Settings has a Video playlist now. Add up to 12 clips (1 GB in all), keep them in order or shuffle them, and let each one play to its end or move on after 30 seconds, 1 minute or 5 minutes. Each clip keeps its own fit or fill, and the frame rate cap, the low battery cap and the pause while the wallpaper's hidden cover the whole list. The timer only counts time on screen. Picking a single video switches the list off without losing it. Playlists take videos, not GIFs.
- **A trim holds exactly the stretch you picked**: cutting a compressed file could come out longer than you asked, with silence at the front or a fade that ended early, and some music exports failed their length check because of it. MP3, M4A, OGG, Opus, WAV and FLAC trims now come out frame exact and start on the frame you picked. WebM stores its times to the millisecond, so a cut from the middle of one can start 1 ms early. Exporting AAC to M4A without fades now re-encodes at the bitrate you chose instead of copying packets, since that's what makes it exact.
- **A file's tags can't stop an export anymore**: a title or artist tag on the source could end an export with a muxer error. Those tags aren't carried into the export, and OGG ringtones keep their loop tag. A lossless OGG cut now holds exactly the source's packets, and a lossless FLAC cut is checked against the source audio frame by frame.
- **Video wallpapers play through Media3**: the wallpaper was the last video path on MediaPlayer. It catches a hung decoder now, even one that hangs before the first frame, and rebuilds itself from where it was. A clip's sound track is never opened, and reading a clip's size no longer happens on the main thread.
- **Battery and background work advice follows your language**: the video battery summary, the advice in Background tasks and Rotation health, the per-phone battery steps and the names of the scheduled jobs all read from translated strings now. The support bundle stays in English so whoever answers it can read it, and a worker's own log line stays as written, apart from the two waits you can act on (Wi-Fi only and offline).
- **Aura no longer ships FFmpeg**: cropping a video, Fit Canvas, the compatibility copy and Reddit's HLS downloads run on Android's own media stack through Media3 now, which uses the phone's hardware encoder and copies HLS tracks without re-encoding them. YouTube video downloads pick one file instead of merging two. MP3 exports are encoded in the app by a small Java library, FLAC by Aura's own encoder, and lossless cuts of both copy whole frames. An OGG export holds Opus on phones with no Vorbis encoder, and Android 8 and 9, which have neither, don't offer the OGG and OPUS chips anymore. A video in a codec your phone can't decode, like AV1 on an older phone, no longer gets a compatibility copy, and an M4A holding something other than AAC can't be cut losslessly.
- **The rest of Aura's messages follow your language**: error and status messages that the code put together itself, like a failed download, a blocked creator or a source that's turned off, always came out in English. They're in the string tables now, and a test reads them back in Chinese. Refs #47.
- **Clearer Chinese for the clock overlay**: the subtitle now says the overlay applies to wallpapers you set from here on, which is what the English says too. Refs #47.
- **A new video search gets a clean slate**: a clip whose stream failed once stayed marked unavailable through later searches, even when it came back in the results. Searching now forgets those failures, the way changing the orientation already did.
- **Android 8 and 9 no longer crash checking for AV1**: looking for a hardware AV1 decoder called a method those versions don't have, which took down the video download path. Tests run the check on both sides of Android 10 now.
- **The Battery Saver listener stays private on older Android**: the live wallpaper's listener was only marked private to Aura from Android 13 on. It's private on every version now.
- **Aura targets Android 17**: it now builds with Android 17's SDK on AGP 9.5, Gradle 9.8.2 and Kotlin 2.4.21, with Room, Hilt, Coil, OkHttp, Compose and the other libraries moved to current versions. The Photo Picker and the eye dropper call Android's own APIs directly instead of looking them up at run time.
- **A clean checkout builds**: the dependency hash list was missing entries that only a populated Gradle cache could hide, so a fresh clone failed before compiling. It's complete again.
- **Release builds refuse LeakCanary**: a new check scans the finished APK and fails the build if a debug tool slipped in.
- **The support bundle counts requests by purpose**: for each source it now shows how many requests were for browsing, images, downloads, applying and so on, which makes a rate limit a lot easier to explain.
- **An upgrade path from the very first database is tested**: a new device test walks a version 1 database through every migration to today's schema.
- **Theme packs follow the same address rules as a restore**: a theme pack file could point its pictures and sounds at any web address. Importing one now keeps only what's on your phone or on one of Aura's wallpaper and sound sources. The 24H pack also waits for Wi-Fi when you've asked for Wi-Fi only, and it won't follow a redirect away from those sources.
- **A saved-ahead picture goes when its source does**: switch a provider off and the next picture rotation had already saved from it is dropped. Favorites and collections keep working as before.
- **Turning one rotation off leaves the other running**: auto wallpaper and the scheduler share one background job, so turning either off used to stop both.
- **Stopping a rotation stops its download**: it used to keep going for up to 64 MB after you'd turned rotation off. It stops right away now and removes the partial file.
- **A damaged saved-ahead list can't kill a download**: if that list wouldn't read, the download in progress was thrown away with it. The download finishes now and the list starts over.
- **Motion wallpapers can be favorites**: you can now favorite a motion wallpaper from its card menu or from the full-screen preview. Saved videos show up under Favorites > Videos, where you can apply, crop or download them, and they travel with your favorites and library backups. Rotation and Download all still use pictures only, so a saved video never ends up as a still wallpaper.
- **Helper text shows in full at large text sizes**: with your text size above the default, summaries in Settings and Library used to end in an ellipsis or break in the middle of a word. They wrap in full now. Cards that don't fit side by side stack instead, and recent searches sit below the search field rather than over it.
- **The Battery Saver setting no longer shows "15%%"**: the summary under Settings > Video wallpapers printed two percent signs, in English and in Chinese. It shows one now.
- **Sound profiles hand your sounds back**: a profile set for part of the day used to leave its sounds in place after its hours ended, so a quiet night ringtone stayed all day. Aura now remembers what was set before and puts it back when the hours end. The same happens when you switch profiles off or delete the last one, and a sound you've changed yourself since the profile set it is left alone.
- **The profile and 24H pack editors survive a screen rotation**: both editors used to close when the screen rotated or when you came back from the file picker, and the pick was lost. They stay open now.
- **Restoring contact ringtones is lighter on data**: a restore used to download every sound in the backup before checking the contact was on the phone. It checks first now and honors Wi-Fi only. One import downloads at most 25 sounds (128 MB), lists anything still waiting, and importing again picks up the rest.
- **A restore only keeps addresses it should**: a backup file can no longer point a 24H pack or a sound profile at any web address it likes. Pack pictures have to be on your phone or come from one of Aura's wallpaper sources, and profile sounds have to be on your phone.
- **Saving a pack or profile can't lose its schedule**: if a background run was finishing at the moment you saved, it could cancel the schedule you'd just created. Both workers now look again before stopping, and the 24H pack repairs its schedule when Aura starts.
- **The 24H pack lets go of pictures it stopped using**: replacing or removing a pack picture now gives its file access back to Android, so heavy re-picking can't push out access Aura still needs.
- **Changing your wallpaper by hand no longer triggers a rotation right after**: with "restart the timer when I change it" on, picking a wallpaper yourself restarted the countdown and then rotated straight away, so your pick was replaced within seconds. A tile or widget tap could rotate twice for the same reason. The countdown now waits one full interval.
- **A saved-ahead wallpaper is dropped when it no longer belongs**: rotation saves the next picture ahead of time, and that picture used to survive a switch to a different collection, or being removed from favorites. Aura now checks the picture still belongs before applying it, and clears the saved one when you change the source or turn rotation off.
- **Rotation cleans up after an interrupted save**: a rotation that was cancelled or cut off while saving its next picture could leave the half-finished file behind in the cache, up to 64 MB each time. Those files are now removed.
- **The update notice only opens Aura's own release page**: the link from the update check was matched by its beginning, which a crafted address could get past. It's now read as a full address and has to point at a release in Aura's repository.
- **Downloads pick up where they stopped**: a wallpaper or sound download that drops partway now keeps what it already has. Tap Retry and Aura asks for just the missing part, after checking the file hasn't changed since. If it has changed, or the server can't send part of a file, the download starts over on its own. A download that was cut off when the app closed comes back in Downloads as interrupted, with Retry ready. Unfinished downloads are kept for up to 3 days (6 at most), and dismissing one deletes its saved part.
- **TalkBack hears what's happening**: feeds now tell you when they're loading and when results arrive, and an empty or failed search is read out too. A finished or failed download is announced, and so is a sound preview starting and stopping. The three feeds also read in a set order now, from the header down through any notices to the list.
- **Wallpaper rotation works offline**: Aura already saves your next wallpaper ahead of time, and now it can use it with no connection at all, so rotation keeps going in airplane mode. If nothing is saved yet, the change waits and happens once you're back online. Wi-Fi only now covers every kind of rotation, including the ones you start from the tile or that fire on unlock, and tapping to rotate while offline tells you why nothing changed.
- **The home screen widget runs on the finished Glance 1.2 release**: the widget was built on a release candidate of Android's widget library. It now uses the final 1.2.0, with every new file checked against the hashes Google publishes. Nothing looks different. Coil and OkHttp waited for a newer build toolchain and moved later, with the Android 17 update.
- **The bottom bar and side rail hold up at very large text**: at 200 percent text the five tabs cut their names short ("Wallpa", "Settin"), and in landscape the side rail pushed Settings off the screen. Aura now measures whether the names fit. When they don't, the tabs show icons only, all five stay on screen, and a screen reader still says each tab's full name and which one is selected. The side rail also scrolls if a window is ever too short for it. The Library count badge now grows away from its icon at large text, where it used to cover it.
- **Contact ringtones are now part of your library backup**: when Aura sets a ringtone for a contact, it remembers the contact's name and the sound, and the backup file carries that list. Restoring after a reset or on a new phone puts each ringtone back on the matching contact. Anything it couldn't put back is listed by name with the reason (the contact is gone, two contacts share the name, the sound is no longer available, or Aura isn't allowed to update contacts), and the rest of the restore carries on. Ringtones you set outside Aura aren't included, and Aura still never reads your contact list. A restored 24H wallpaper pack or set of sound profiles also starts running again right away when its switch is on, and pack pictures this phone can't open any more are listed so you can pick them again.
- **Simplified Chinese stays complete from here on**: Chinese already covered every screen, but nothing kept it that way, and nobody had a guide for adding another language. A new check now holds every translation in step with English, down to the placeholders and escaped quotes, and CONTRIBUTING.md explains how to add a language and test it. Two Chinese lines that lost their quotation marks on screen have them back. (#47)
- **The 24H wallpaper pack has an editor**: the 24H wallpaper pack switch has been in Settings for a while with nothing behind it. Settings > Wallpapers now has Edit 24H pack, where you pick a picture for morning, day, evening and night, and choose whether each one goes on the home screen, the lock screen or both. You can name the pack, pause it and delete it. There's one pack for now. The switch tells you to add a wallpaper first when the pack is empty, and Aura no longer wakes up every 15 minutes with nothing to apply.
- **You can now create sound profiles**: Time-of-day sound profiles has had a switch for a while and no way to make a profile. Settings > Sounds now has Edit sound profiles. Give a profile a name, pick the hours it covers (overnight works), and choose a ringtone, a notification sound or an alarm from your phone's own sound picker. Profiles can be switched off one at a time, reordered and deleted. When two cover the same hour the higher one wins, and the editor tells you when that's happening. Saving a profile applies it right away. Aura also stops waking up every 15 minutes when there's no profile to apply.
- **The next rotation wallpaper is saved ahead of time**: after each automatic change from an online source, Aura now downloads the wallpaper it'll show next and keeps it on the phone. The next change uses that copy, so it's instant and it still goes through when the source is slow or down at that moment. Nothing is saved ahead on mobile data or with Data Saver on, and Aura keeps four pictures at most (96 MB). Settings > Diagnostics has a new Saved ahead count that shows how many changes used a saved wallpaper and how many had to fetch. A saved wallpaper you've since excluded, or one that's already been shown, is thrown away. Rotation from folders on your phone works as before, and the Daily Wallpaper doesn't use this yet.
- **Retired sound sources are gone from the app**: the Freesound, Audius, ccMixter, SoundCloud and Openverse code hadn't done anything for a while, so it's been removed and the app is a little smaller for it. Sounds you saved from them still show their creator, license and source link. Aura's list of the services it connects to no longer names any of them.
- **Live wallpapers are now tested on two screens at once**: a phone with a monitor plugged in runs two copies of the same live wallpaper, one per screen. A new test puts two engines of each kind (video, weather and parallax) on screens of different size and sharpness and checks that each one sizes its picture for the screen it's actually on.
- **Aura checks that your phone can show live wallpapers before doing the work**: some phones ship without live wallpaper support. On those, Aura used to download the video or build the parallax photo and then send you to a Settings screen that isn't there. Now it checks first and tells you why, whether that's a phone with no live wallpaper support or one that won't let Aura open its picker. For a picture, the notice has a Set as still wallpaper button, so you can still use it as an ordinary wallpaper. A video can only ever be a live wallpaper, and Aura now says that plainly.
- **You decide whether changing the wallpaper yourself restarts the timer**: setting a wallpaper by hand has restarted the wait for the next automatic change since 6.46. Settings > Wallpapers now has a switch for it, "Restart the timer when I change it", on by default. Turn it off and automatic changes keep their own schedule no matter what you set in between.
- **Aura can tell you when a new version is out**: Settings > About has a Check for updates switch, and it's off until you turn it on. When it's on, Aura asks GitHub once a day whether a newer release exists, skips that on mobile data or with Data Saver on, and shows a notice with the release notes and a link to the release page. Check now works on any connection. Aura never downloads or installs anything by itself, the request carries nothing that identifies you, and Play builds don't have the switch at all.
- **Sounds on this phone, and a way back to your old ringtone**: the Sounds tab's menu has a new screen that lists the ringtones, notification sounds and alarms already on your phone. You can play each one and set a different one, and the one that's set right now is marked. Aura also remembers what each sound was before it first changed it, and never writes over that memory, so Restore original puts it back. If that sound has since been deleted, Aura says so and changes nothing. If Aura had already replaced a sound before this update, it can't know what came first and tells you that instead of guessing. After a restore Aura stops putting its own sound back at the next reboot, and it warns you when a sound pool or a time-of-day profile is still on and would change it again.
- **Corners and badge colors follow one set of rules**: every rounded corner in the app now comes from one small set of shapes, 12 dp at most, so the few buttons that still drew as pills or circles, and the round color swatches, now have soft rectangular corners like everything else. The home-screen widget's corners shrank to match. Provider names on the wallpaper detail card used to be drawn in their raw brand color, and some of them (NASA blue on the dark theme, Pixabay green on the light one) were hard to read. They're now adjusted until they read at 4.5:1 over any wallpaper, in both themes. The YouTube search icon on the Sounds tab uses the same tones as the YouTube badge, so it shows up on the light theme too. A new release check fails if a literal corner shape, a pill, an unregistered color or a low-contrast badge comes back.
- **The 16 KB page check now knows what FFmpeg actually loads**: it reads which libraries each bundled native file links, and every 4 KB-aligned file it lets through has to say whether FFmpeg loads it on every run. That showed one of its notes was wrong. Three of the five libwebp files in the FFmpeg bundle get loaded every time FFmpeg starts, even when no WebP file comes along, so on a phone with 16 KB memory pages FFmpeg probably can't start at all. Aura has since dropped FFmpeg altogether, which settles it.
- **Named Reddit feeds**: the single subreddit list for wallpapers and the one for videos are now sets of named feeds you can create, rename, duplicate, reorder and delete in Settings. Each feed has its own subreddits, sort order (with a time window for Top), minimum size or clip length, and its own adult-content switch, which only lets posts through while Show NSFW is on too. A minimum clip length checks the videos Reddit hosts itself, while GIFs don't say how long they are and still show. Aura comes with a few editable feeds to start from, such as AMOLED wallpapers or Cinemagraphs for videos, and none of them lets adult posts in. A chip on the Reddit tab and the video feed names the feed you're looking at and switches to another. Wallpaper auto-change can follow a feed of its own instead of whatever the Reddit tab shows. If you'd changed the old subreddit list, it becomes your first feed and stays in use. Feeds travel in library backups, crash reports count them without naming them, and a subreddit that's gone drops out of a feed without taking the rest with it.
- **The localization check reads more of the code**: besides Compose text it now catches TalkBack labels, icon descriptions, exception messages, state messages under any name, custom accessibility actions, text built inline with `buildString`, and prose or single words built in label or summary helpers. Each string it still allows has a written reason, and refreshing the list can only shrink it.
- **More of Aura reads in Chinese**: TalkBack descriptions for Downloads, Favorites and wallpaper cards now come from translated strings, as do the Sounds tabs and filters, video filters and empty states, wallpaper history, AI styles, the preview's sample app names and the wallpaper detail subtitle. Vote counts on wallpaper cards use proper plural forms.
- **Download motion wallpapers without applying them**: a video's menu and its full-screen preview now have Download next to Apply. It saves the same copy Apply uses, so the video shows up in Downloads once and applying it later works offline. Share source sends the page the video came from along with who made it, and stays off where the provider doesn't allow it, like YouTube. Report video goes to the same moderation queue as wallpaper reports, so it only shows while the community source is on. Tapping Download while Apply is already saving that video tells you it'll land in Downloads. Provider terms come up before a download the same way they do before Apply, and the full-screen preview now names the creator.
- **Wallpaper detail downloads each image once**: swiping through wallpapers used to start extra full-size downloads of the pages around you on top of the ones on screen, and the theme colors fetched the same image a second time. Now each wallpaper is fetched once at screen size, the colors come from that copy, and they follow you as you swipe instead of staying on the first wallpaper you opened.
- **The built-in photo picker fits short screens**: it used to be a fixed size that could push its button off a small phone, a landscape screen or a split-screen window, especially with large text. It now shrinks to the space it has, the button always stays on screen, and when there's no room at all the sheet offers the full picker instead. It also opens all the way instead of stopping halfway up a tall phone.
- **Hidden things can come back**: a new Hidden items page in Library lists the videos, wallpapers and sounds you've hidden, with a name and thumbnail for anything hidden from now on, and restores one or all of them (with Undo). When every video in the feed is hidden, the empty state says why, restores that batch in one tap, and links to the list. Hides still last through a refresh or a restart.
- **Video crop says when a video is loading or won't play**: the crop screen shows progress until the first frame instead of a black box, and a video your phone can't decode, or one that stops loading, gets a plain explanation with a way to pick another (and Retry when it's a connection problem). Cropping waits until there's a frame to crop.
- **Sound rotation now uses named pools**: a pool mixes downloaded sounds, local files and Aura Originals, then changes the ringtone, the notification sound, the alarm, or any mix of them on its own schedule. It won't pick the same sound twice in a row when it has another choice, and a clip that's too long or too short for a target is skipped for that target only. Schedules come back after a reboot. Missing files can be relinked from the pool, and the activity list (now in your language) lets you undo a change as long as nothing else has changed that sound since. A sound that keeps getting skipped shows up once in the activity list instead of crowding out the changes you can undo. Your old ringtone and alarm shuffle settings turn into a pool called "My downloads" after the update. Library backups (format 4) carry pool names, targets and schedules, but never audio, file paths or history.
- **Fewer quiet failures**: when Android restarts the unlock and screen-off wallpaper triggers after killing Aura, they read their settings off the main thread, and their notification no longer crashes when the launcher entry can't be found. The sound editor tells you when it can't read a file's waveform instead of drawing a made-up one, and its cached clips land in one atomic move, so a half-written copy is never reused. A local file over the editor's size limit now says it's too large. The video feed cache drops its oldest pages once it grows past a set size and does its parsing and writing off the main thread. A community vote count that couldn't be loaded no longer shows up as 0.
- **Taps that can't open something now say so**: the home screen widget shows a short line when it can't open Aura, and it clears on the next open that works. Do Not Disturb, contact, app settings, write settings and share buttons show a message when no app can handle them instead of doing nothing. The video wallpaper falls back to the surface size when it can't read the screen size, rather than reusing an old one. If the community hide list stops syncing, the items it already hid stay hidden, and sync starts again the next time Aura opens or community features are switched back on. Playback, palette, sign-in, YouTube, download notification, parallax and offline-favorite failures now leave a log line in release builds too.
- **Two settings you couldn't change now can be**: wallpaper auto-change has a Rotate on choice (home screen, lock screen, or both), and the video wallpaper has a playback speed setting from 0.5× to 2×. The video preview screen that nothing opened is gone, along with two leftover ringtone shuffle settings from before sound pools.
- **Contact ringtones are checked after they're set**: Android can accept a contact ringtone and still ring the default, most often for SIM contacts or contacts with a copy in another account. Aura now reads the contact back after setting it and tells you when the change didn't stick, with what to try.
- **Following lists everyone you follow**: a creator who hasn't uploaded lately no longer drops off your Following list, so you can still unfollow them, and New from follows only shows their uploads. If Aura can't load who you follow, it says so instead of showing an empty list.
- **Shared uploads are checked against the stored file**: before a community sound or wallpaper goes public, the server now confirms the stored file's type and size match what the app sent, and it publishes a link it builds itself instead of the one the app passed along. A wallpaper's width and height are read from the image file itself, and a wallpaper the app had to shrink to fit under 4 MB now reports its shrunk size.
- **Editor layers work with TalkBack**: each text or sticker layer on the preview now says what it is, whether it's selected, and where it sits. It also offers Move, Make bigger, Make smaller and Delete as actions, so nothing needs a precise drag. The color swatches and the scale and rotation sliders have spoken names, and new Bigger and Smaller buttons sit next to the move arrows.
- **The accessibility release gate can't be waived around anymore**: it used to pass with every primary flow waived and only secondary screens checked. Now onboarding, each feed, wallpaper detail, Downloads, Library and Settings each need checked evidence at 200 percent text in both dark and light themes before a release, with no waiver for those. The one 200 percent baseline on file clips its Settings text, so the gate stays red until that's fixed and the rest are checked on a phone.
- **Collection QR codes open without a stall**: the QR dialog shows a spinner while the code is drawn in the background, where it used to freeze for a moment, and it says so when a link can't be turned into a code. Reading a QR from a large photo now shrinks the photo first, so a 12 MP picture no longer needs close to 100 MB of memory.
- **Search and source menus match your setup**: Universal Search now names the providers each search will use, says when one needs an API key, and still searches Aura Originals while you're offline. Wallpaper search includes Pexels once it's on and has a key. In the wallpaper source menu, Reddit disappears when you turn it off, and Pexels or Pixabay without a key shows as unavailable with the reason. The video feed tells you when no source can load instead of staying empty. The auto-wallpaper and scheduler source pickers in Settings only offer Pixabay once it has a key, and Browse categories works whenever a wallpaper search has somewhere to go, so a keyed Pexels on its own now counts. The Newest tab only shows when Wallhaven or a keyed Pixabay can fill it.
- **Duplicate wallpapers show once**: when two posts share the same image under different links, the feed now shows it once, and that holds on later pages too. Bing's daily images no longer collapse into a single card, and wallpapers whose links differ only by upper and lower case stay separate.
- **Search opens the download you tapped**: tapping a video, a download or a local file in search now opens Downloads scrolled to that item and outlines it, instead of the top of the list. If it was deleted after you searched, Aura says so.
- **Batch downloads keep going in the background**: Download all and Download on selected favorites now run as background work, so leaving the app or Android closing it no longer stops a long batch halfway. When Aura comes back, the Library banner shows how far the batch got, and anything it hadn't reached yet still downloads. The batch also shows up in Settings > Diagnostics. A batch waiting for a connection can be cancelled from the banner, and one that can't start says so instead of closing the app.
- **Shorter README**: it now covers installing, checking and building Aura and leaves the architecture tour to ARCHITECTURE.md.
- **Espresso 3.7 for the UI tests**: Compose's test rule pulled in Espresso 3.5, which looks up an input method Android 17 removed, so every Compose UI test failed on Android 17 before drawing a screen. The tests pin Espresso 3.7 now.

## v6.46.1 (2026-09-30)

- **Vote counts and Top Voted keep working before the server update**: they
  read the existing tallies whenever the new public counts don't have a row
  yet, so they no longer show zero. When the server function that makes
  collection links is missing, the app tries writing the link directly, the
  way older versions did.

- **Community database locked down**: Aura's community database now only
  answers the reads the app needs, like vote counts, Top Voted and global
  hides, and refuses everything else. Who voted for what stays private.
  Collection links, voting, reports, follows and uploads come back with the
  community server update. Sharing a collection still sends the collection
  file.

## v6.46.0 (2026-09-30)

- **targetSdk 36**: meets Play and Accrescent requirements. All Android 16
  behavior changes (predictive back, edge-to-edge, orientation freedom) were
  already in place.

- **Build hardening**: JDK 21 preflight rejects unsupported runtimes with an
  actionable message; dependency-info blob stripped from release artifacts for
  IzzyOnDroid compatibility and reproducibility.

- **Editor back guards**: toolbar back arrows in wallpaper, sound, and video crop
  editors now go through the same unsaved-changes dialog as system back. Video
  crop gained dirty-state tracking for pan, zoom, and trim.

- **Upload and dialog fixes**: community upload dialogs use typed flags instead
  of localized string comparisons for dismissal; profile edit dialog stays open
  during saves; WebM audio accepted in community sound uploads; downloaded tones
  populate MediaStore TITLE for system picker display.

- **Feed reliability**: stale-content warnings clear after a successful refresh;
  YouTube empty state shows a terminal message instead of perpetual "Loading";
  download progress emissions coalesced to 250ms intervals.

- **Theme-pack ZIP guard**: directory and unrecognized entry bodies now pass
  through byte and compression-ratio accounting, closing an unbounded
  decompression path.

- **Collection rename**: the existing DAO rename function is now reachable from
  the overflow menu.

- **Ringtone restoration verification**: post-boot restoration now reads back
  each URI after setting it and reports whether the restore succeeded, the
  source was missing, or the write was refused. Individual failures return
  retry instead of false success.

- **AV1 codec gate**: YouTube video wallpaper downloads now check hardware AV1
  decode capability. Devices without AV1 hardware get AVC-only format selection,
  and a post-download codec check rejects AV1 before the system picker.

- **Dependency-notice tools**: all three notice tools and the documented Gradle
  task now target the correct fullRelease variant instead of a nonexistent bare
  "release".

- **Accessibility semantics**: preview mode chips, onboarding style cards, and
  sound tab bars now expose `selected` state to screen readers.

- **Publication gate enhanced**: release checker now validates that all expected
  APKs and SHA256SUMS.txt are present as GitHub release assets. A --strict flag
  rejects unknown remote state.

- **FFmpeg input bounded**: every FFmpeg invocation is preceded by a container
  sniff that rejects AVI, MKV, MOV, and other formats outside the allowlist,
  mitigating CVE-2026-8461. A policy JSON records the bundled version and its
  known advisories.

- **Crash report template**: collects app version, Android version, device model,
  install channel, repro steps, and restart behavior. Diagnostics bundle is no
  longer required for no-launch crashes; an adb logcat fallback is documented.

- **Debug tooling**: debug builds now install StrictMode (disk/network on main
  thread) and LeakCanary (leaked closables, activity leaks), both logging only.
  Release builds contain neither.

- **Rotation countdown restart**: picking a wallpaper yourself now starts the
  rotation interval over, so the next automatic change is a full interval away.
  That covers applies from the app, widget shuffles, the Quick Settings tile,
  automation broadcasts and Diagnostics' Run now. Unlock and screen-off
  rotations leave the timer alone. The restart uses the scheduler's minute
  interval when the scheduler is on. It's governed by a preference that's on
  by default. A tile or automation request that lands while an unlock rotation
  is still waiting now replaces it instead of being dropped, and a request that
  changes nothing (the chosen source is switched off, say) leaves the timer
  alone.

- **Sound previews resolve on demand**: YouTube sound tabs and search used to
  extract streams for every result (up to 30) before you tapped anything. Now
  only the rows on screen plus one ahead get resolved, each once per feed.
  Switching tab or query cancels the old feed's work, prebuffers included, and
  resolving and prebuffering share three slots.

- **TikTok ringtones lead the Ringtones tab**: the latest clips from the
  @ringtonesforiphone TikTok creator now sit at the top of Ringtones, most
  played first, in GitHub and Obtainium builds. Aura keeps only the sound.
  Previews play with the video track switched off, and applying or downloading
  copies the clip's AAC track into an .m4a without re-encoding, then deletes
  the video. Every clip keeps the creator's name and a link to the original
  video. Stored links expire after a couple of days, so an older favorite
  fetches a fresh one on its own. Loading the list costs one embed page every
  30 minutes plus a 1 KB read per clip for its length. With Auto preview on,
  the first few clips are partly buffered, the same as other sources. Play
  builds never contact TikTok. A clip that fails to download shows an error
  instead of crashing, half-written files are swept on the next try, and a
  cached list drops clips whose links have expired.

- **Community sound uploads finish again**: the upload service compared the
  stored file against a size that sound uploads never send, so any upload whose
  storage entry reported a size was turned away. It now checks that the file
  exists and sits between 1 byte and 20 MB, the same limit the storage rules
  use. Wallpaper uploads still have to match their declared size and type.

- **Votes and follows stay private, and Top Voted works again**: vote counts
  now live apart from the record of who voted. Anyone can read a count, but
  only your own account can read which items you voted for, and only you can
  read who you follow. Before this, voter IDs sat in publicly readable nodes,
  while the Top Voted list and creator vote totals asked for a whole-tree read
  the database refused, so they came back empty or zero. Top Voted now uses a
  sorted, capped query and creator totals read one count per upload. Community
  uploads also keep their own vote field in step, so feeds sorted by votes
  order correctly. A one-time backfill tool copies existing counts and voter
  records into the new layout.

- **A failed community action no longer uses up your allowance**: votes,
  follows, blocks, profile edits, reports and uploads used to count against the
  daily limit and start the cooldown before anything was saved. If the save then
  failed, the attempt still counted, so a sound upload that hit a storage hiccup
  cost one of three daily uploads and locked you out for 15 minutes. Each
  attempt now holds its slot until the save finishes and hands it back, cooldown
  included, when nothing was stored. If the server stops partway through, the
  attempt still counts, because its save may have gone through.

- **Collection links expire, and deletion records need a real deletion**: the
  app used to write shared collection links straight into the database, with
  no cap on how many and no expiry. Links now go through the server, which
  checks the collection, counts its wallpapers and picks the link token itself.
  You can make 10 links a day, 30 seconds apart, and each one opens for 30 days
  before a daily job clears it out. Opening an expired link says it has
  expired. When a link can't be made (the daily cap, more than 250 wallpapers,
  or no server), the share sheet still sends the collection file. Deleting your
  own upload now has to remove the upload in the same step that records the
  deletion, so nobody can file deletion records for uploads that never existed.

- **Theme pack import is all or nothing**: importing used to write each part
  of a pack as it went, so a broken piece near the end left you with half a
  theme, and a bad 24H or sound profile recipe could be saved as is. The whole
  pack is now checked first: every recipe has to parse, each daypart can only
  appear once, every file the pack points to has to be in the archive, and
  every location has to be something Aura can open, AI wallpapers it generated
  included. If anything fails, nothing
  changes and the unpacked files are removed. The settings it does change are
  saved together.

- **Votes can't get lost part way**: the server recorded that you voted and
  then added your vote to the count in a second step. If it stopped between
  the two, your vote never counted and you couldn't vote again. Both now land
  together, and a vote that was cut off can be cast again a few minutes later.
  Creator pages kept showing 0 votes when a count couldn't be loaded. They now
  keep the count they already had. Vote totals from before the private vote
  change move across on the server, so a vote cast during the move isn't
  overwritten. The move runs in batches and picks up where the last run
  stopped, so a large backlog finishes instead of starting over each day.
  Deletion request lookups also find the short-lived lock a cut-off vote
  leaves behind.

- **Tile, unlock and automation rotations start again**: every one of these
  asked WorkManager for urgent work with a battery condition attached, and
  WorkManager refuses to build that, so the rotation never got queued. Taps
  and automation actions still run right away. Unlock and screen-off
  rotations now run as ordinary work and still wait while the battery is
  low. A tap that lands while a rotation is being applied starts a fresh one
  right after it. The rotation already under way still sets both screens and
  restarts the countdown before it stops, so home and lock never end up out
  of step, and only one rotation applies at a time. A rotation that
  changed the home screen but found every lock screen item excluded now
  restarts the countdown like any other change.

- **Finished downloads leave Active, and failed ones can be retried**: a
  finished download used to sit under Active until you dismissed it, so it
  showed up twice next to your history. It now clears itself a few seconds
  after it lands in history. A failed download says why in plain words (no
  connection, a slow or unhappy server, a file too big or not media, or no
  room to save it) without echoing the link, both on its card and in the
  message a wallpaper or sound page shows. The card has a Retry button that
  runs the same download again. A retry that succeeds
  saves one copy, never a second one next to a half-written file.

- **Crop ratios work, and the crop you see is the crop you get**: tapping
  9:16, 16:9 or 1:1 now draws that frame on the picture, dims everything
  outside it, zooms in only as far as the frame needs and keeps the part of
  the picture you were looking at. The chosen ratio is highlighted, read out
  by TalkBack, and kept through a rotation or when Android closes and
  reopens the app. The saved wallpaper is the framed area, within a pixel of
  the ratio. Before this, the export used a different zoom from the screen,
  so a pan or pinch moved the saved crop by a different amount than the
  preview, and the picture shown whole at the start was saved as a tighter
  center crop.

- **Older uploads can be deleted again**: uploads made before the private
  upload list existed couldn't be deleted by their owner, because the delete
  also clears that list entry and the database refused to clear one that
  wasn't there.

- **Firebase CLI upgraded to 15.31.0**: root audit findings reduced from 15 to
  10 (non-breaking fixes applied). Functions audit is now zero. The remaining
  root findings are transitive deployment-tool dependencies.

- **Pager perf**: wallpaper detail pager reads `currentPageOffsetFraction` inside
  the `graphicsLayer` block instead of composition, eliminating per-drag-frame
  recomposition of page content.

- **Live wallpaper dimming**: the dim overlay and double-tap reveal now work on
  the parallax engine and on animated GIFs in the video engine, not only on the
  weather engine. MP4 video wallpapers aren't dimmed yet.

- **Sound detail action layout**: the action row breakpoint now derives from the
  actual container width via `BoxWithConstraints` instead of the device screen
  width. Split-screen, navigation rail, and foldable pane widths are reflected.

- **Community Reports states**: the report queue shows a loading indicator while
  it waits and an error with Retry when the query fails, instead of looking like
  an empty queue. Being offline and lacking admin access now read differently.
  A failed refresh keeps the reports you were looking at and says when they
  were last updated. Any other failure shows the translated message first, with
  the reason under it.

- **Lint fix**: wallpaper Hide snackbar now resolves strings via `stringResource`
  in composition scope instead of `context.getString()` from a coroutine,
  fixing two `LocalContextGetResourceValueCall` lint errors.

- **Unit test compilation restored**: fixed VideoWallpapersViewModelTest to supply
  the AV1CodecSupport dependency, unblocking both Full and FOSS unit test suites.

- **Fragmented MP4 support**: video wallpaper probe now distinguishes unknown
  duration from known zero. When MediaMetadataRetriever reports zero (common
  with Reddit CMAF fragments), MediaExtractor is tried as a fallback. Valid
  multi-second fragmented MP4s are no longer rejected as "too short".

- **Display context for live wallpapers**: all three engines (video, weather,
  parallax) now use `getDisplayContext()` on API 29+ for density, fallback
  dimensions, and clock overlays, so secondary-display rendering scales
  correctly. API 26-28 falls back to the service context.

- **Silent failure surfacing**: Firebase vote errors, share intent failures, and
  video wallpaper display-metrics/retriever exceptions now log or show user
  feedback instead of being swallowed silently.

- **OEM ringtone handling**: Samsung and other OEM `IllegalArgumentException`
  on ringtone writes is caught with device-specific guidance pointing to the
  system sound picker.

- **Wallpaper long-press fixed**: long-pressing a wallpaper card now toggles the
  favorite instead of destructively hiding it. Hide has an immediate Undo
  snackbar that reverses both the style-learning signal and the hidden ID.

- **Semantic dedupe replaced**: follow, block, and profile Cloud Functions now
  deduplicate by client operation ID instead of desired state. A follow, unfollow,
  re-follow sequence completes correctly instead of treating the re-follow as a
  duplicate.

- **Upload verification**: wallpaper and sound upload finalizers read the actual
  Storage object metadata before publishing. Missing objects, size mismatches,
  and content-type mismatches are rejected with actionable error codes.

- **Benchmark harness fixed**: taps Library instead of stale Favorites, fails
  immediately when a bottom nav destination is missing, and waits for the
  shell to appear before measuring.

- **Missing local media can be repaired**: downloads, favorites, and local
  wallpaper catalog entries now stay visible when a file moves, disappears,
  becomes unreadable, or loses Android permission. Relink checks the selected
  media type and compares its digest, size, dimensions, and duration before it
  changes anything. A warned replacement requires an explicit Use anyway
  action. Successful repair keeps tags, collections, wallpaper history,
  rotation exclusions, theme slots, and home or lock targets. Folder repair
  matches up to 500 wallpapers by exact SHA-256 without taking over an existing
  catalog identity. Portable library format 3 and favorites format 2 now carry
  locator-free local metadata so restored items can be repaired on a new
  device.

- **Saved media keeps its source quality**: wallpaper and sound downloads now
  verify that MediaStore received the exact source bytes, while video wallpaper
  feeds and local imports retain named originals with provenance. Apply creates
  a separate copy only for transforms, oversized media, or incompatible video
  and sound formats. Valid copies are reused. The Downloads screen now includes
  videos and shows original and optimized metadata, with a control that removes
  only the optimized file. Pending writes roll back on storage or encoder
  failure, and Ultra HDR transforms are identified as SDR working copies while
  the gainmap-bearing original remains intact. Saved video feed items reapply
  without another network fetch after their size and digest are verified.

- **Rotation can skip a bad item without deleting it**: wallpapers and videos
  now have a persistent Exclude from rotation action with immediate Undo.
  Downloads, local media, and history expose the same control. A manager in
  Settings restores one item or all of them. Scheduled rotation, one-shot
  triggers, widgets, theme switching, night variants, and wallpaper packs all
  honor the choice, while browsing and manual apply remain available. Local
  content hashes preserve exclusions after a path relink, and portable library
  backup restores the records without copying raw device paths. Full-file
  streaming hashes cover large SAF images, while excluded theme and night
  choices leave a persistent recovery hint in background diagnostics.

- **Fit can now look intentional instead of leaving unexplained bars**: static
  wallpapers, videos, and GIFs can use AMOLED black, a chosen color, a Palette
  color, or a blurred edge behind the complete frame. Preview and apply share
  the same saved choice. Video builds one canvas from a bounded representative
  frame and reuses it instead of blurring during playback. HDR and missing-frame
  fallbacks are deterministic, all generated media stays inside existing memory
  and file limits, and portable library backups retain the non-secret defaults.

- **Restored provider keys now fail safely and visibly**: Aura keeps user-entered
  provider keys in its Android Keystore-backed AES-GCM store and excludes both
  current and legacy credential files from cloud backup and device transfer. If
  ciphertext arrives without its device-bound key, Aura removes the unreadable
  copy and keeps a Settings notice visible until each affected key is handled.
  Temporary Keystore failures retain encrypted values and now have a tap-to-retry
  action. Library exports and diagnostics carry status only, never credential
  names or values. The privacy and Data safety checks now parse both Android
  backup formats and reject any mismatch between cloud and device-transfer rules.

- **Provider availability now has one checked public contract**: all 22 source
  records now declare media types, lifecycle, default order, credential needs,
  build and release-channel availability, and allowed actions. Reddit stays
  first for wallpapers and video wherever it ships, while YouTube stays first
  for sounds in GitHub and Obtainium builds and is absent from Play copy. The
  README, in-app legal catalog, diagnostics, store listing, and distribution
  packets now agree. Legacy sources retain attribution for old items without
  presenting dead feeds or credential prompts.
  The contract now controls the installed artifact too. Play bundles compile
  with YouTube disabled, live sound and video ranking follows manifest priority,
  and legacy items cannot apply, download, edit, share, or enter Aura Originals.
  Upgraded installs delete retired Freesound credentials on startup. Network
  requests also stop at a final artifact-availability gate. Saved wallpaper
  previews, restored video-feed caches, Media3 preview traffic, and NewPipe's
  direct transport now enforce the same rule. The drift check covers 25 runtime
  and release surfaces, including feed ranking, Settings, action policy,
  diagnostics, and the separate Play build command.

- **Backups no longer report success after dropping library items**: favorites,
  collections, collection membership, and search history now share one checked
  transfer contract. Oversized exports stop before the destination is opened,
  completed payloads are staged before publication, and failed copies clean up
  partial files. Imports distinguish duplicates from invalid rows, and the app
  reports exact imported, skipped, and failed counts.

- **Release checks now prove the committed tree**: one command archives the
  selected Git commit and runs every tracked-input release, documentation, and
  legal gate inside it. Ignored maintainer files can no longer make the release
  packet pass. Missing tracked evidence and references to deleted workflow files
  fail clearly, while signing, generated artifacts, console access, publication,
  and device checks report an explicit owner-only status.

## v6.45.3 (2026-09-13)

- **Dated research stays historically accurate**: the manifest gate no longer
  forces a research snapshot's assessed app version to change with every
  release. It still checks dependency and platform claims in the same sections.

- **Wallpaper scrolling uses less memory**: Coil's foreground bitmap cache is
  capped at 12.5 percent of the app memory budget instead of 25 percent. The
  existing 256 MB disk cache still avoids repeat downloads, while Compose and
  image decoders get more headroom on long feed sessions.

- **Reddit remains the lead media source by design**: the provider registry now
  matches the working Reddit wallpaper and video feeds instead of describing
  them as discontinued. Fresh installs keep Reddit on and the optional wallpaper
  catalogs off. Users can enable Wallhaven or Bing, and can add their own Pexels
  and Pixabay keys without weakening Reddit-first ranking.

- **Sounds now have a working offline catalog**: the 25 dead Freesound preview
  links have been replaced by original CC0 Ogg tones packaged with Aura. Ten
  ringtones, ten notification sounds, and five alarms appear immediately beside
  network results. The same local resource path now supports preview, download,
  search, and system-sound application with size and media-type validation.
  Subsecond notifications now show `<1s` instead of looking like zero-length
  files.

- **The screenshot release gate works again**: pseudolocale cases no longer
  overwrite ordinary English images, both editor locale baselines now exist,
  and the wallpaper fixture leaves room for its grid. Twelve reviewed phone,
  large-font, RTL, and tablet images now pass in both app flavors.

- **Development API keys cannot leak into release builds**: release variants now
  replace every shipped optional provider credential with a blank value even
  when the developer's ignored `local.properties` contains test keys. Stability
  is blank in the full release and remains absent from FOSS. The release guard
  verifies that split, and packaged APK scanning remains the final check before
  publication.

- **The accessibility check now accounts for every screen, not six of them**: it
  described itself as the accessibility release gate while only ever exercising
  six surfaces, so the other twenty screens were not just unchecked, they were
  invisible. Each of the app's 25 destinations now either runs in the automated
  check or carries a written reason it cannot, and adding a new screen without
  either fails the build. The manual TalkBack scenarios are stamped with the
  version they were run or waived for, and those stamps expire at the next
  release so nobody inherits someone else's sign-off.

- **You can now check that an Aura APK is really Aura's**: the signing
  certificate fingerprint was only ever written into release notes, so there was
  no reliable place to look it up and nothing stopping it going stale. It is now
  in the README next to the install instructions, in the store description, and
  in a machine-readable file, with a check that fails the build if any of those
  loses it or if it stops matching the actual release key. Verify a download with
  `apksigner verify --print-certs` or AppVerifier before installing a build from
  anywhere but Aura's own releases page.

- **The contributor docs now match the build, and a check keeps them there**:
  `ARCHITECTURE.md` described a "Favorites" bottom tab and Room database v14
  against a shipped "Library" tab and v17, and `CONTRIBUTING.md` asked for
  "JDK 17+ and Android SDK 35" when the build compiles against SDK 36 and Gradle
  refuses any JDK newer than 21. Neither file was covered by any check. Both are
  corrected, both are now read by the release gate, and it understands the boxed
  diagram format `ARCHITECTURE.md` uses so a stale tab name there fails the build
  rather than sitting unnoticed.

- **The distribution runbook stopped contradicting its own tooling**: it told the
  reader that F-Droid mainline was blocked and that the preflight command would
  report `blocked`, when that command had been reporting `ready-for-review` ever
  since the FOSS flavor isolated Firebase and Play Services. Nothing was checking
  the document, so it drifted twice unnoticed. It now records what each
  distribution channel actually means for the verification decision, including
  Accrescent, and a new check fails the build if the document disagrees with the
  preflight command again or if its review date passes.

- **The 16 KB page-size check now reads inside the packed native payloads**: FFmpeg
  and Python ship as archives renamed to `.so`, and the release gate had been
  recording each one as "skipped". That left roughly 250 native libraries per
  architecture completely unmeasured. The gate now opens them, and on 64-bit builds
  it went from checking a handful of segments to checking over 900. It found five
  WebP libraries inside the FFmpeg payload that are built for 4 KB pages rather than
  16 KB. They come prebuilt from an upstream project, so they are recorded with the
  reason and the upstream report rather than quietly ignored, and the check fails if
  a sixth appears or if one of the five is silently dropped.

- **Store release notes for 6.45.1 and 6.45.2 are complete again**: both Fastlane
  changelogs were written without the "Recent highlights" opening the release gate
  requires, so neither would have passed a publish check. Both now carry it.

- **The release metadata policy tracks the build again**: it had been left at
  6.45.0 / versionCode 146 across two version bumps. That single stale pair was
  failing nine of the repository's release gates, which masked anything else they
  would have caught. The version drift check now names the file to edit and both
  values instead of only reporting a mismatch, and the bump checklist in
  `CONTRIBUTING.md` lists every file a version change has to touch.

## v6.45.2

- **App bundle builds work again**: `bundleFullRelease` had failed with a
  resource duplication error ever since the AGP 8.9 upgrade, because that plugin
  line no longer supports per-ABI APK splits while a bundle task runs. Splits now
  turn themselves off for bundle builds and stay on for APK builds. The AAB still
  carries all four ABIs, so nothing changes for users. One build note: run
  assemble and bundle tasks as separate Gradle invocations from now on, since a
  combined one would produce a universal-only APK set.

## v6.45.1

- **Simplified Chinese**: Aura now speaks Chinese. The full interface translation
  was written and reviewed by native speaker Chloemlla (#48). The app follows the
  system language, and Android 13 and newer list Aura in per-app language
  settings. Wallpaper generator strings ship only in the Full flavor, so FOSS
  builds carry no orphaned translations.

## v6.45.0

- **YouTube sound search now works across Android 8.0 and newer**: Aura builds
  NewPipe's search URL with the encoder overload available since API 1, avoiding
  the API 33-only overload that crashed older devices. Release-minified Full and
  FOSS tests now launch Sounds and exercise offline search on API 26, 27, and 29.

- **Sound Editor transforms now use Android's media stack**: Media3 owns clipping,
  fades, pitch-preserving speed from 0.5x to 2x, M4A, WAV, and available OGG or
  Opus exports. FFmpeg is limited to final MP3, FLAC, unavailable OGG or Opus
  encoding, unsupported lossless cuts, video crop, and the yt-dlp runtime. M4A is
  now the default export format, and fixture tests compare the platform WAV path
  byte for byte. An API 35 device corpus also verifies exact PCM fades,
  pitch-preserving 2x speed, and AAC output. The native payload remains, so legacy
  JNI packaging still cannot be disabled. Signed split APKs grew by about 0.15 MB.

- **FOSS builds now omit the external wallpaper generator**: Stability network
  code, encrypted credential binding, generator screens, settings controls,
  provider copy, BuildConfig key, and baseline-profile entries stay out of the
  FOSS source set. The F-Droid preflight locks that boundary and confirms that
  the FOSS route is a no-op.

- **Runtime yt-dlp updates now require explicit consent**: the update manager
  accepts only a typed confirmation from the Settings warning. Its copy explains
  that a replacement binary bypasses F-Droid or other repository review checks.

- **Screenshot and accessibility gates now exercise production route renderers**: the old
  debug-only route drawings have been removed. Wallpaper, sound, settings, video, and
  editor states now run through the same composables used by the app, with localized
  pseudo-locale, RTL, theme, compact, expanded, and large-font coverage.

- **Settings state and side effects now live in feature delegates**: the ViewModel remains
  the existing screen facade, while rotation, media providers, community identity, and
  diagnostics each own their flows and jobs under the ViewModel lifecycle.

- **Settings search now finds controls, not only sections**: localized row titles and
  descriptions are indexed alongside intentional aliases such as OLED, Wi-Fi, backup,
  App Check, YouTube, and battery saver. Selecting a result scrolls to and highlights the
  exact setting, with production tests covering the supported routes and no-result state.

- **Runtime feedback now follows the localization path**: editor presets and filters,
  editor processing messages, Favorites actions, Settings feedback, and storage sizes use
  resources. The hardcoded-string gate now checks these ViewModel states and editor controls,
  while its baseline keeps unrelated legacy findings visible for later extraction.

- **Shared image and audio entry now opens the existing editors**: granted user-owned
  `ACTION_SEND` and `ACTION_EDIT` files are copied to the bounded app outbox, sniffed, and
  routed to wallpaper crop or Sound Editor. Remote links, multi-file shares, revoked grants,
  malformed payloads, and oversized inputs get a visible recovery message.

- **Local wallpaper rotation now has an indexed catalog**: users can add several SAF folders,
  rescan them incrementally, search and tag indexed images, see duplicate content, repair
  revoked grants, and assign each folder to home, lock screen, or both. Rotation keeps the
  old single-folder preference working while using the catalog without broad storage access.

- **Clock and date overlays are now optional**: new static applications and the weather,
  parallax, and GIF live-wallpaper paths can show localized time, date, or both in one of four
  corner positions. The device's time format and time zone are used, and disabling the setting
  adds no overlay work to the existing live render loops.

- **The Glance widget pin is now documented**: Aura stays on Glance 1.2.0-rc01 because the
  widget's generated-preview API arrived in the 1.2 line, while stable remains 1.1.1 and the
  1.2.0 stable release has not shipped. The catalog records the upgrade trigger and prerelease
  risk next to the pin.

- **Android 16 platform APIs now have guarded integrations**: live wallpaper services publish
  per-instance descriptions and restore their selected media or weather settings, downloads
  use the Android 16 progress-centric notification with a compatibility fallback, and the
  AGSL bitmap pipeline uses RuntimeColorFilter and RuntimeXfermode when they are available.

- **Video wallpaper feed loading is now serialized**: warm-cache results stay visible while the
  network refresh finishes, an immediate pagination request is ignored instead of duplicating
  provider calls, and the next accepted page appends without dropping cached items.

- **Sound Editor exports now support gapless ringtone loops**: OGG output writes Android's
  `ANDROID_LOOP=true` marker, the trim preview wraps from the selected end back to its start,
  and supported unprocessed source files can use a stream-copy cut whose packet bytes are
  checked before export completes.

- **Per-contact ringtones now understand Do Not Disturb**: assignment explains missing
  notification-policy access, blocked calls, disabled priority calls, and unstarred
  contacts. The contact flow opens Android's priority-caller or contact editor screens,
  keeps an explicit assign-anyway path, and adds a VIP-only preset that silences the
  default ringtone after assigning the selected contact tone.

- **New Rotation health screen, in Settings under Diagnostics**: when automatic
  wallpaper change quietly stops, there was nothing to look at. The five reasons it can
  stop all look the same from the home screen: rotation is off, it's waiting for its
  turn, Android is holding it back to save battery, the schedule got dropped after a
  restart, or the last run failed. Each needs a different response. The screen names
  which one it is, shows when rotation last ran and when it is next due, whether Android
  is restricting Aura's background use, and whether a restart was ever seen. There's a
  Run now button, so you can watch a rotation happen instead of guessing. When the device
  refuses to answer something, it says so rather than showing a plausible-looking value.

- **Media playback, image loading, and networking libraries all moved up**: Media3,
  Coil, OkHttp, Navigation, Paging, DataStore, Compose, and the YouTube extractor had all
  been stuck behind one toolchain blocker. Compiling against Android 16's SDK cleared it.
  Nothing changes on screen; this is the groundwork the video playlist and gapless seam
  work needs.

- **Fixed a crash on Android 8.0 when a live wallpaper published its colours**: the call
  that tells the system a wallpaper's colours changed only exists from Android 8.1, and
  Aura made it on all seven of its publish paths. On Android 8.0 that is an immediate
  crash of the wallpaper service. Every engine now goes through one guarded helper, so
  adding a publish point cannot bring the crash back, and a release gate fails the build
  if one calls the platform directly again.

- **Android Lint runs again, and now has nothing muted**: it had been unable to complete
  a single run: three Compose detectors threw against the old build plugin's lint API and
  took the whole analysis down with them, so none of the other checks reported either.
  It had been broken long enough that a detector was switched off to work around it. The
  build plugin is now on a version whose lint matches, the run completes, the workaround
  is gone, and the thirteen real errors hiding behind the failure are fixed.

- **The app compiles against Android 16's SDK while still targeting Android 15**:
  compiling against a newer platform only widens what Aura can call behind version
  checks. None of Android 16's behaviour changes apply, because those follow the target,
  which has not moved. This is what let the media, image-loading, and networking
  libraries move off a blocker they had been stuck behind.

## v6.44.0

- **Aura notices when its live wallpaper is no longer the one running**: a wallpaper
  service dropped after a reboot, replaced by another app, or killed by an OEM battery
  manager looked exactly like a working one: the phone showed a stock wallpaper while
  Aura's settings still read "on". Aura now asks the system which live wallpaper is
  actually running, after a reboot or app update and whenever you open Diagnostics, and
  offers to set yours back in one tap. It stays quiet unless it is certain: if the device
  will not answer, or you never applied an Aura live wallpaper in the first place, nothing
  is shown.

- **Installing an older Aura no longer crashes it on every launch, and no longer wipes
  your library in silence**: Room refuses to open a database written by a newer build,
  and nothing caught that, so an ordinary rollback left the app dead on startup with no
  way out but clearing app data. Aura now recognises the situation before it opens the
  database, copies the existing library aside, and tells you what happened with a pointer
  to backup and restore. If you reinstall the newer version, the copy is picked up again
  and nothing is lost. Where the copy could not be written, usually for lack of space, it
  says that instead of implying your data is still there.

## v6.43.0

- **Grid cells stop redrawing when nothing about them changed**: the models behind the
  wallpaper, video, download, history, and collection lists are now all declared immutable
  to the Compose compiler, so a cell can skip recomposition when its contents have not
  moved. Several of them were not, which meant every cell redrew whenever anything above
  it did. The compiler also emits stability reports again, and a check fails the build if
  a list model quietly loses its annotation, so this cannot drift back. The first report
  reads eleven stable classes and none unstable.

- **A download that is a third the size, because it carries code for your phone only**:
  The single universal APK was 199 MB, and roughly three quarters of that was native
  code for architectures your device will never run. Releases now ship one APK per
  architecture alongside the universal one. On `arm64-v8a`, which is nearly every phone
  made since 2017, that is 60 MB. Obtainium picks the right one automatically; if you
  install by hand and are not sure, the universal APK still works everywhere. Nobody
  loses support: 32-bit `armeabi-v7a` is still built, because Android 8 and 9 devices
  that need it are still in the supported range.

  This does not reach the 30 MB per-APK limit IzzyOnDroid sets, and splitting was never
  going to. What is left is the FFmpeg and Python payload the sound editor depends on,
  and that is tracked separately.

- **Release gates check what is published, not just what is on disk**: a document can
  satisfy every content check while returning 404 to users, which is how the in-app
  privacy policy button opened a dead link for months with every gate reporting ok. The
  gates can now ask whether a link actually resolves and whether a policy that claims
  something enforces it names a mechanism that exists. Both answers are three-valued: an
  unreachable host is "not checked", never "broken", so an offline build is never failed
  over someone else's outage. The native-alignment policy claimed enforcement by a
  release workflow that was deleted a year ago; it now names the local gates that really
  do enforce it, and deleting one of them fails the build.

- **The wallpaper editor stops throwing away full-size bitmaps, and stops losing your
  depth portrait without a word**: every filter render allocated a new bitmap and
  dropped the one it replaced, so dragging a slider handed the collector up to 64 MiB
  per frame. Displaced bitmaps are now freed a generation later, which is late enough
  that nothing can still be painting them and early enough that the editor never holds
  more than one. Composing a depth portrait and then touching any filter used to discard
  the composition in silence; the editor now says so. Apply, export, and parallax also
  read the editor's current state instead of a snapshot taken before their work started,
  so they no longer write out the previous frame.

- **Name the Android 17 memory-limiter shutdown instead of letting it look like nothing**:
  Android 17 caps how much memory any app may hold, whatever SDK it targets, and when
  it kills a process there is no exception and no stack trace. The diagnostics bundle
  reported such a death as an ordinary exit and the crash log stayed empty, so the one
  failure mode Aura is most exposed to was the one users could not report. Recent exits
  are now labelled when Android attributed them to the limiter, the count appears in
  Settings beside the crash-log state, and the bundle records the wallpaper editor's
  worst-case peak allocation against the ceiling it is held to. Raising the editor's
  size cap past that ceiling now fails a test.

- **Live wallpapers now theme the rest of your phone**: none of the three wallpaper
  engines answered the system's request for wallpaper colors, so while an Aura live
  wallpaper was on screen the launcher, quick settings, and every app that follows
  Material You themed from nothing. All three now publish a palette: the weather and
  parallax engines derive it from the image they decoded, the video engine from one
  representative frame, and a shader preset publishes the palette it was authored with.
  Colors are recomputed only when the wallpaper source actually changes, never per
  frame, and the quantizing happens on the decode thread rather than the render path.
  A new Settings toggle turns publication off for anyone who does not want their
  launcher recolored.

- **Security: bound yt-dlp downloads before any bytes are written**: the video-wallpaper
  import passed no size cap, and the 256 MB ceiling was only checked once the file had
  already been written in full, so a long video wrote gigabytes to the device and was then
  rejected. Both download branches now pass `--max-filesize` and `--no-playlist` up front.
  The Reddit HLS path also moves its finished file into place instead of copying it, so a
  download no longer needs twice the video's size on disk at once. A gate counts yt-dlp
  executions against bounded downloads, so a new branch that forgets the cap fails the
  build rather than shipping, a forbidden-option scan cannot see an option nobody passed.

## v6.42.0

- **Release: publish the versions that were finished but never shipped**: v6.39.0,
  v6.40.0, and v6.41.0 were tagged and left unreleased, so the download page still served
  v6.38.1 and Obtainium silently held everyone there. A gate now fails when the declared
  `versionName` has no matching git tag *and* no published GitHub Release, closing the half
  that a tag-only check missed. The release check is skipped rather than guessed at when
  GitHub cannot be reached, so an offline checkout still builds.

- **Build: enable the Gradle build cache, parallel execution, and the configuration
  cache**: a clean `:app:testFullDebugUnitTest` drops from 7m08s to 5m35s, and 28s when
  the caches are warm. No task reported a configuration-cache problem. The heap moved to
  3072m because parallel workers need more headroom than a serial build, with metaspace
  capped so a runaway processor fails instead of taking the machine down. Isolated
  Projects stays off while it is incubating.
- **Reliability: keep SharedPreferences out of the UI layer, and let the gate find its own
  scope**: onboarding state, the Pixabay video feed cache, and the video-wallpaper
  selection now persist through the data and service layers instead of composables reaching
  for `getSharedPreferences`. The write-order gate discovers preference bridges by reading
  `PreferencesManager` rather than consulting a hand-written list, so a newly added bridge
  is policed the moment it is written, and it now rejects direct preference access anywhere
  under `ui/`. A known set of bridges is still required to keep bridging, which discovery
  alone cannot detect.
- **Docs: check stated version facts against the build**: README and the working notes
  are now compared with `app/build.gradle.kts`, the exported Room schema, and the real
  bottom-navigation destinations, so a stale Room version, version badge, versionCode, or
  tab list fails the release-metadata gate instead of shipping. The first run caught a tab
  list naming a "Favorites" tab the app has not built since it became Library, and the
  release dry-run walkthrough was still worked through v6.34.6.
- **Docs: publish the contributor guides that returned 404**: `CONTRIBUTING.md` and
  `ARCHITECTURE.md` were caught by the blanket `*.md` ignore rule, so GitHub showed no
  contributing guidelines and the architecture overview was unreachable. Both are tracked
  now, and the link gate walks every tracked root-level markdown file and resolves every
  relative target instead of only `docs/`-prefixed ones.
- **Docs: correct the contributing guide**: it described a roadmap with item IDs, an
  Appendix, and Now/Next/Later tiers that no longer exist, told contributors to run
  ambiguous unqualified Gradle tasks, said screenshot tests were still queued when
  Roborazzi has been running for months, and linked a `docs/plugins/` directory that was
  never created.
- **Build: restore dependency verification on a cold cache**: four Maven metadata
  artifacts had no recorded checksum, so `checkFullDebugAarMetadata` failed before
  compiling anything on a fresh clone. Each added digest was verified against the
  checksum published by repo1.maven.org rather than trusted from the local cache.
- **Reliability: route weather-wallpaper settings through the data layer**: daily wallpaper,
  VFX, and touch-effect writes now go through `PreferencesManager`; the preference gate scans
  every settings source file for direct runtime `SharedPreferences` writes.
- **Reliability: stream ordinary wallpaper applies**: URL, file, and content sources now go
  through `WallpaperManager.setStream` with the existing 64 MiB cap; bitmap decoding remains
  for edited and pixel-transformed output, and oversized chunked responses fail visibly.
- **UX: shuffle no longer immediately repeats**: rotation excludes a recent history window
  scaled to the fetched candidate pool, while one-item sources still make progress and
  sequential rotation remains unchanged.
- **Security: make inbound wallpaper and cleartext policy explicit**: the network security
  config now denies cleartext in a declared base policy, and `ACTION_ATTACH_DATA` accepts only
  provider-backed image URIs carrying an explicit read grant.

## v6.41.0 (2026-08-10)

- **Fix: the JVM unit test suite could not compile**: `groupingBy` emits an anonymous
  `Grouping` class carrying no Kotlin metadata, and Kotlin 2.1.0's incremental compiler asserts
  when it reads that class back (`Couldn't load KotlinClass`). In `app/src/test` this was fatal:
  `compileFullDebugUnitTestKotlin` aborted, so no unit test in the project could run. The two
  uses in `BackgroundWorkDiagnosticsReader` were survivable but silently forced a full
  non-incremental recompile on every build while still reporting `BUILD SUCCESSFUL`. All three
  now use `groupBy`, and `tools/kotlin_toolchain_hazard_check.py` fails the build if the
  construct returns.
- **Fix: source files no longer carry bytes that hide them from tooling**: a raw NUL byte in
  `AuraOriginalsDownloader.kt` made ripgrep report `binary file matches` and refuse to display
  the file; the line it concealed was the path-traversal guard. Repaired that byte, three U+FFFD
  replacement characters in `VoteRepository.kt`, and the line endings of 54 files. A new
  `.gitattributes` pins tracked text to LF, 14 files had mixed endings, including two that
  release gates hash, and `tools/source_byte_hygiene_check.py` now rejects NUL bytes, U+FFFD,
  invalid UTF-8, and stray carriage returns across all 784 tracked text files.
- **Security: patched two live advisories in the community backend**: `functions` resolved
  `protobufjs` 7.6.4 (GHSA-j3f2-48v5-ccww, denial of service via infinite loop in `.proto` option
  parsing) and `body-parser` 1.20.5 (GHSA-v422-hmwv-36x6, request size enforcement silently
  disabled by an invalid `limit`). `protobufjs` was held at the vulnerable version by an override
  originally added *as* a security pin.
- **Fix: every documentation link in README and the app now resolves**: `.gitignore` excluded
  all markdown except README, so none of `docs/` was ever published. All 11 documentation links
  in README returned 404, as did the privacy policy that Settings > About opens. The 50
  documents README, the app, and the release gates reference are now tracked; the 162-file
  factory-loop research archive stays local, and agent working notes remain untracked.
- **New gate: links are checked against what is published, not what is on disk**:
  `tools/published_state.py` adds tracked-in-git and tag-exists predicates, and
  `tools/docs_link_check.py` walks every `docs/*.md` link in README and app source and fails
  when one would 404. The privacy policy gate now uses the same predicate, so it can no longer
  report `ok` for a document nobody can open.
- **Fix: live-wallpaper settings no longer strand on the old value**: five Settings toggles
  (reduce animations, adaptive tint, tint intensity, live-wallpaper dimming, shader preset)
  wrote DataStore before the SharedPreferences bridge the wallpaper engines actually read.
  Backing out of Settings cancelled the coroutine between the two writes, leaving the live
  wallpaper on the old value permanently while the toggle read as changed. All five bridges
  moved into `PreferencesManager`, which already codified the correct order for the video
  settings, and `tools/preference_write_order_check.py` now holds all nine bridges to it.
- **Privacy: community voting no longer touches the network before you opt in**:
  `VoteRepository` attached a Firebase Realtime Database moderation listener from its `init`
  block with no consent check, while every other entry point in the class gates on
  `isCommunityAccessEnabled()`. Both consent preferences default to off and the class is a
  singleton constructed as soon as the Videos or Settings tab opens, so a user who never
  enabled community features still opened an RTDB socket for the lifetime of the process, and
  the listener was never removed. The listener now follows the consent preferences: it attaches
  only once community features and the guidelines are both accepted, detaches when either is
  withdrawn, and clears cached moderation hides with the socket.
- **New gate: npm overrides cannot silently rot**: `tools/npm_override_policy_check.py` and
  `docs/security/npm-override-policy.json` record the advisory floor behind every pin and fail
  when the manifest or the resolved lockfile drops below it, when a shipped override is not
  policed, when a pin uses a range operator instead of an exact version, or when an entry cites
  no advisory.

## v6.40.0 (2026-07-29)

- **Fix: live wallpapers no longer pile up decode threads**: the weather and parallax engines both
  start a wallpaper decode from `onSurfaceCreated` *and* `onSurfaceChanged`, each on a bare thread
  with no coordination, so every surface churn (rotation, unlock, launcher restart, preview
  teardown) started another full-screen decode alongside the ones still running, inside a process
  that is never restarted. Decodes are now serialized per engine with at most one waiting behind
  the one running, since a third request would only produce the state the waiting one is about to.

- **Fix: parallax frees its layers when the surface goes away**: the engine held up to four
  full-screen bitmaps and a native ML Kit segmentation client until the engine itself was
  destroyed, even though a destroyed surface cannot draw any of it. They are now released with the
  surface and rebuilt on the next one, and the accelerometer listener is registered and released
  exactly once instead of relying on repeated unregister calls.

- **New: cross-engine live-wallpaper lifecycle soak harness**: video, GIF, weather, and parallax
  are driven through repeated surface create/change/destroy, visibility, battery-saver,
  unlock, and file-replacement cycles, and each engine now reports what it holds (players, posted
  callbacks, sensor listeners, receivers, decoded bitmaps, segmenters, decode threads) straight
  from its own state. The soak asserts nothing survives `onDestroy` and that peak usage stays
  within what one engine can hold at once, so anything accumulating per cycle fails. The same
  scenario script runs on the JVM and, for real decoders and real sensors, on an emulator.

## v6.39.0 (2026-07-29)

- **Fix: offline favorites render offline**: wallpaper favorites are cached to a managed local
  file when saved, but the grid still requested the remote thumbnail, so airplane mode or a cold
  image cache showed broken cards over bytes already on disk. The grid now prefers the existing
  local file (no second copy), falling back to the remote URL when it has been evicted; sound
  favorites are unaffected.

- **Fix: every wallpaper apply commits through one coordinator**: browsing recorded history,
  undo, style learning, the night-variant locator, and feedback, while the editor, crop, and AI
  screens called `WallpaperApplier` directly and skipped all of it, so a wallpaper applied from
  the editor never appeared in history and could not be undone. Each surface now declares a
  persistence policy (browse / derived output / background) and commits through
  `WallpaperApplyCoordinator`: nothing is written unless the system call succeeded, each effect
  happens exactly once, and cancellation or failure leaves no history row, no stale locator, and
  no false success.

- **Deleting downloads and collections is now undoable**: a downloaded file was destroyed the
  moment you tapped delete, and a whole collection vanished outright, even though removing a
  single item from a collection already offered Undo. Deleting a download now moves its file
  into a bounded staging area (100 entries, 24-hour retention) and keeps its row, so Undo
  restores both; a `content://` MediaStore entry is only released at purge time. Deleting a
  collection returns a snapshot that restores the collection and every membership row.

- **Release truth comes from one manifest**: versionName, versionCode, and the Room schema
  version are read from `app/build.gradle.kts` and `Database.kt`, and the README badge, the
  release-metadata policy JSON, and the Fastlane changelog are generated from them by
  `tools/release_manifest.py`. The two release gates that had the version hardcoded now derive
  it, so a bump can no longer leave four artifacts stale; the YouTube store-risk check is
  mandatory and fails closed if the capability registry ever puts YouTube on the Play channel
  without recorded owner-approved evidence.

- **Fix: video wallpapers recover from silent decoder death**: the engine had no error
  listener, no progress watchdog, and no rebuild budget, so a decoder that died across an OEM
  sleep/wake cycle left a frozen wallpaper until the video was re-picked. Prepare errors,
  runtime errors, and a player that reports "playing" while its position stays frozen now all
  route through a bounded recovery policy: rebuilds back off exponentially (1s to 30s), resume
  at the position where playback stopped rather than restarting, stop after four attempts, and
  on exhaustion hold the last rendered frame instead of entering a restart loop. Every
  transition is recorded as a diagnostic receipt, and a long healthy run restores the budget.

- **Fix: wallpaper editor source-loading races**: Apply stayed enabled while the image was
  still downloading, filter sliders moved before the decode finished were recorded but never
  rendered, and an older URL's decoded bitmap could land on top of a newer source because loads
  had no ownership. Loads now cancel and carry an ownership token, so a stale success is dropped
  and its bitmap recycled and a stale failure cannot raise an error for a source the user has
  replaced; Apply, export, and parallax wait for a decoded source; and pending filter parameters
  replay as soon as the source lands.

- **Fix: Sound detail readability at default font scale**: on a 411x891 phone the four
  secondary actions shared one row and ellipsized "Contact", while the source-policy and
  permission explanations were capped at two lines and cut mid-sentence. The action row now
  reflows to a 2x2 grid from the real available width (not just font scale), and the policy and
  permission copy wrap in full. Source badge colors gained per-theme tones so every provider,
  YouTube red was ~4.0:1 on white, now meets the WCAG 2.2 4.5:1 normal-text target on both the
  light and AMOLED surfaces, verified by a contrast test over every `ContentSource`.

- **Fix: a transient 403 no longer permanently disables a saved item**: any failure mentioning
  403 was treated as proof the source was gone, so a refused or throttled request stuck a
  permanent "unavailable" badge on a wallpaper or sound that was fine. Failures are now
  classified: only an explicit removal or a 404/410 is permanent; 401/403/408/429/5xx, timeouts,
  and transport errors are transient and persist nothing. A later successful apply or download
  clears any previously recorded unavailable state.
- **Provider capability registry**: lifecycle, build flavor, distribution channel,
  configuration, permission, health, attribution, default state, kill switch, and network
  endpoints now live once per content source in `ProviderCapability`. A contract gate fails the
  build when the disclosure list, runtime-control list, or endpoint manifest disagrees with it,
  or when an impossible combination appears (a legacy source that can still fetch, an active
  networked source with no declared endpoint, a credential- or permission-gated source shipped
  enabled). The gate immediately caught Wikimedia Commons being documented as a dormant legacy
  source while `WallpaperRepository` fetched its Picture of the Day on every Discover refresh;
  its disclosure, runtime control, and network policy now say so. Diagnostics and the licenses
  screen render the registry rather than a second hand-maintained description.

- **Fix: whole-library restore is versioned, atomic, and honest about what it dropped**:
  import previously ignored the payload version, wrote favourites, collections, search history,
  and preference blobs one after another, and silently discarded every `file://`/`content://`
  locator, so one failure could leave a half-merged library and a device transfer could quietly
  lose AI-generated and local items. Restore now parses, version-checks, migrates, and validates
  the whole payload into a plan *before* the first write; v1 payloads are migrated explicitly
  (their `downloads` section is reported, not dropped); payloads with a missing, corrupt, or
  future version are refused outright; all database writes run in one Room transaction with the
  two preference blobs rolled back on failure, so an error leaves the pre-import state intact;
  and the result now reports every skipped row grouped by reason, invalid, non-portable,
  duplicate, over-limit, dropped-by-migration, instead of a bare count.

- **Fix: generated wallpapers are deleted only after the last reference goes**: pruning past
  the 50-file cap, and unfavouriting, deleted the PNG outright, so a generated wallpaper that
  was still in a collection, in history, pinned to a day/night slot, or used by a 24H wallpaper
  pack turned into a broken card or a rotation that silently stopped working. A new
  `GeneratedAssetReferenceIndex` checks favourites, collections, history, the wallpaper cache,
  downloads, day/night slots, the last night-variant locator, and wallpaper-pack slots (across
  all three legal locator spellings) before anything is deleted; referenced files no longer
  count against the cap, orphan cleanup can only ever touch Aura's own managed directory, and
  Settings › Storage now reports in-use, reclaimable, and stale-reference counts.

- **Security: one automation gate for every exported entry point**: `MainActivity` is exported
  and accepted the `ROTATE_NOW` / `SHUFFLE_NOW` actions directly, enqueueing rotation work
  without the opt-in consent and 30-second throttle that `TaskerActionReceiver` applies. Both
  surfaces now route through a shared `ExternalAutomationDispatcher`, so a disabled, malformed,
  or rate-limited request enqueues nothing from either path, an accepted one enqueues exactly
  once, ordinary launcher shortcuts are untouched, and diagnostics record which entry point the
  request arrived on.
- **Security: bounded archive extraction**: theme-pack import now runs through a shared
  `ArchiveExtractionGuard` that rejects path traversal, absolute/UNC/drive-letter names, control
  characters, link entries, entry floods (512 max), oversize entries, oversize archives, and
  entries expanding past a 200:1 compression ratio, deleting the staging directory on any
  failure.
- **Security: commons-compress 1.28.0**: `youtubedl-android` 0.18.1 resolved commons-compress
  1.12, which carries published archive-expansion DoS advisories. A dependency constraint now
  pins the reviewed 1.28.0 release (binary-compatible with the `ZipFile` /
  `ZipArchiveInputStream` API `youtubedl-common`'s `ZipUtils` binds to) across full and FOSS
  builds, and the dependency notice lock was regenerated from the real `fullRelease` graph
  (303 dependency records / 309 notice sections; it had drifted against a pre-flavor `release`
  variant).

## v6.38.1 (2026-07-29)

- **Fix: YouTube ringtones failed with "not audio" (#44)**: YouTube frequently serves audio as
  Opus in a WebM container, whose EBML signature the media sniffer did not recognize, so valid
  downloads were rejected before they could be applied. WebM is now sniffed as a container and
  resolved to `audio/webm` in audio flows.
- **Build: release lint**: disabled the `NullSafeMutableLiveData` lint check, whose detector
  crashes under the pinned AGP 8.7.3 / Kotlin 2.1.0 toolchain and blocked release builds; the
  app uses StateFlow, so the check had nothing to inspect.

## v6.38.0 (2026-07-23)

- **Settings search**: a search field at the top of Settings filters the section list by title
  and description, so scroll-buried areas (Backup, Diagnostics, external services/API keys) are
  reachable by keyword instead of scrolling.

## v6.37.0 (2026-07-23)

- **Undo when removing from a collection**: long-press removal now offers an Undo action that
  re-adds the wallpaper, matching the favorite-removal pattern.
- **Rotation reliability coverage**: added a WorkManager-integration test harness
  (`AutoWallpaperWorkerSchedulingTest`, via `androidx.work:work-testing`) that verifies the
  auto-wallpaper periodic work re-arms idempotently and that the Wi-Fi-only preference produces
  an UNMETERED constraint, guarding the changer-stall/metered-fetch failure class.
- **Undo when hiding a sound or video**: hiding a community sound or video now shows a snackbar
  with an Undo action (backed by `VoteRepository.undoDownvote`, mirroring the existing
  favorite-removal pattern), so an accidental Hide is recoverable instead of permanent.
- **Accessible pagination**: the load-more footer on the wallpaper, sound, and video lists now
  shows a "Loading more…" label with a polite live region (shared `LoadMoreIndicator`), so
  TalkBack announces progress and the fetch is distinguishable from a hung list.

- **Coil 3.2.0 → 3.4.0**: upgraded the image pipeline and enabled
  `memoryCacheMaxSizePercentWhileInBackground` (15%) so the bitmap cache shrinks while the app
  is backgrounded, lower off-screen RAM for a wallpaper app. (3.5.0 requires compileSdk 36 →
  blocked on N-1.)
- **Media3 1.8.0 → 1.9.4**: enabled `experimentalSetDynamicSchedulingEnabled(true)` on the
  video-wallpaper ExoPlayer players (feed, immersive, preview, crop) for a more power-efficient
  playback loop. (1.10.1 requires compileSdk 36 → blocked on N-1.)

## v6.36.0 (2026-07-16)

Content-first discovery overhaul with persistent media feeds, swipe-first previews,
and a no-OAuth Reddit RSS pipeline.

- **Documented Aura's local-first model**: the README now states the app's
  account-free core, lack of ads and internal credits, explicit AI labeling and
  filtering, and device-local offline-library behavior in a factual comparison.
- **Clarified Android developer-verification installs**: README install guidance
  now covers checksum verification, signature-safe ADB updates, and Android's
  one-time advanced flow. The distribution runbook records the decision to
  register Aura's existing package and signing certificate while leaving only
  the identity-sensitive Android Developer Console work owner-gated.
- **Bounded persistent sound-feed caching**: the shared sound cache now removes
  expired entries during writes, caps feed/search snapshots with least-recently
  used eviction, refreshes recency on reads, and is injected as the single Hilt
  instance used by Sounds instead of bypassing its singleton lock.
- **Stopped Reddit cooldown retries from repeating every wallpaper provider**:
  deferred RSS pages now retry only Reddit, merge into the current tab/page,
  retain secondary pagination, and abandon stale retries after navigation.
- **Preserved raw Reddit motion cursors in the video cache**: fresh and stale
  cached RSS pages now retain the final Atom entry plus explicit exhaustion
  state, so filtered text/gallery tails no longer make pagination overlap.
- **Avoided ineffective video preview prebuffers**: the preview disk cache now
  accepts only progressive MP4/WebM URLs and skips HLS manifests, GIFs, local
  content, and unknown stream shapes before allocating a cache writer.
- **Made Reddit wallpaper and video communities configurable**: Settings now
  provides validated, keyboard-safe editors for both feeds, with bounded lists,
  duplicate cleanup, optional `r/` prefixes, and automatic safe-default restore.
- **Added automatic dark/OLED wallpaper variants**: an optional setting now
  black-point-darkens manual and automated applies during system dark mode or a
  scheduler night window, then reapplies the exact original source in light mode.
- **Enforced image format policy before local decodes**: apply, rotation, crop,
  and editor paths now verify sniffed image bytes and surface format/Android
  compatibility guidance instead of collapsing unsupported input into decode errors.
- **Localized action-layer feedback**: wallpaper apply/style, community sound,
  personal recording, and generated-wallpaper outcomes now resolve through app
  resources instead of embedding English messages inside ViewModels and delegates.
- **Recovered denied wallpaper-trigger starts**: Android background launches now
  persist unlock/screen-off service requests, alert the user that triggers are
  paused, and automatically re-arm them once Aura is visibly resumed.
- **Added generated widget previews**: Glance 1.2 now publishes a responsive,
  deterministic Aura widget preview to Android 15+ pickers once per app version,
  without loading account, network, or wallpaper-history data.
- **Labeled media browse surfaces for TalkBack**: video browse cards, immersive
  previews, and sound rows now announce the media title together with the action,
  while embedded player internals stay out of the accessibility tree.
- **Added a Next wallpaper Quick Settings tile**: the system tile mirrors Aura's
  automatic-rotation state and queues the same one-shot worker used by trusted
  automation, including when periodic rotation is disabled.
- **Refreshed paging, JSON, and QR dependencies**: Paging 3.3.6, Moshi 1.15.2,
  and ZXing 3.5.4 bring bounded bug fixes without changing Aura's public formats.
- **Migrated the image stack to Coil 3.2 and Compose 1.8**: every image surface,
  singleton cache, OkHttp fetcher, GIF decoder, and widget bitmap conversion now
  uses Coil 3, aligned by the June 2025 Compose BOM.
- **Kept failed community-sound deletions actionable**: the detail screen now waits
  for Firebase deletion to succeed before navigating back, so failures remain visible
  and can be retried in place.
- **Linked Library directly to backup controls**: the Backup & restore row now carries
  a Settings section anchor and scrolls the destination to the backup controls.
- **Made whole-library exports portable by construction**: version 2 backups no longer
  include download rows whose local paths only exist on the exporting device; legacy
  backups remain importable and their non-portable download rows are ignored.
- **Added a video wallpaper motion guard**: the existing automatic battery control
  now holds videos and GIFs on a static frame while Android Battery Saver is active,
  resumes the retained decoder when saver exits, and reports the state in Settings.
- **Made FOSS release builds reproducible**: an unsigned two-root verification lane
  now compares raw and signature-stripped APK digests, serializes release shrinking,
  and stabilizes Jackson's nondeterministic R8 class merge for IzzyOnDroid evidence.
- **Labeled AI-generated community content**: new sound and wallpaper uploads carry
  explicit AI disclosure metadata, generated wallpapers are auto-labeled when shared,
  and both community feeds can hide declared AI content without hiding legacy uploads.
- **Added day/night wallpaper scheduling**: auto-rotation can keep one source,
  switch between independently selected day and night sources at configurable
  clock boundaries, or follow the system light/dark theme. Phase sources and
  hours persist in DataStore, continue through WorkManager after reboot, fall
  back safely to the main source when unset, and update network constraints when
  their mode or source changes.
- **Upgraded the sound editor for precise exports**: trim bounds now accept exact
  milliseconds, the waveform supports anchored pinch zoom and pan, linear/smooth/
  exponential fades run in the same sample-accurate FFmpeg pass, and MP3, OGG,
  Opus, WAV, FLAC, or M4A exports offer compatible bitrate choices before saving
  to Music/Aura.
- **Removed obsolete sound and Reddit JSON plumbing**: the permanently empty
  Top Hits flow no longer threads through sound playback, detail, selection, and
  moderation code, while the retired Retrofit Reddit API, DTO mapper path, Hilt
  provider, and stale baseline-profile symbols are gone.
- **Hardened Android 16 background scheduling**: the checked ledger now covers all
  nine `CoroutineWorker` implementations and all 10 unique work names, rejects
  unaudited direct `JobScheduler` or long-running worker additions, and documents
  the one foreground-service-concurrent rotation path. Settings and copied support
  diagnostics expose WorkManager stop reasons such as quota, timeout, background
  restriction, and constraint stops; the device-evidence packet now includes the
  Android 16 TOP/FGS quota compat-override capture and cleanup procedure.
- **Simplified the visual system across discovery, Settings, and Sounds**:
  larger type, flatter grouped rows, underline-based tabs, compact headers,
  on-demand search, consolidated overflow actions, quieter metadata, and a
  waveform-first sound detail layout move primary controls higher in the
  viewport while removing repeated borders and status pills.
- **Made Videos and Sounds content-first**: removed the Video explainer and
  secondary browse rail, removed the Sounds collection and "Top 5" sections,
  shortened motion previews, and moved secondary actions into compact menus.
  Video providers now request 30 items per page and automatically continue to
  a 24-item initial target; animated progress and skeletons replace ambiguous
  blank waits on both feeds.
- **Warm media relaunches and swipe discovery**: sound feeds and fresh signed
  preview URLs now persist across relaunches; audio prebuffer/playback share one
  disk-cache key; NewPipe resolves preview and download audio before falling
  back to yt-dlp; and playback starts with a 250 ms buffer target. Video feeds
  render cached results before background refresh, video preview bytes use a
  bounded disk cache, and tapping a video opens a full-screen vertical pager
  that resolves the current and next item. Wallpaper pager context now survives
  process death and prefetches adjacent full-resolution images.
- **Restored Reddit without an OAuth client ID**: wallpaper and cinemagraph
  discovery now uses one combined public Atom/RSS request at a time, 100-entry
  pages carried forward with the last raw `t3_...` cursor, cursor-keyed persistent
  page metadata, a rate-limit cooldown that survives relaunches, and stale/offline fallback. Reddit
  is the first ranking tier on both wallpaper home feeds; direct-original mobile
  communities replace landscape-heavy or dormant defaults, while preview-only
  gallery thumbnails are excluded. Native `v.redd.it` posts resolve through the
  bundled Media3 HLS playback module instead of being discarded. Aura
  does not use the unofficial pattern found in several OSS clients that embeds
  Reddit's own Android client ID. Direct GIFs animate in the video feed and
  full-screen pager and can be applied as live wallpapers.
- **Removed the finite wallpaper ceiling**: public Reddit Atom pages now load via
  real `after` cursors, Discover rotates every theme through page one before
  advancing provider pages, ranking no longer deletes the low-scoring tail of
  each batch, and the near-end grid trigger re-arms when inventory grows.
- **Made wallpaper preview image-first**: the vertical swipe pager now keeps only
  Back, position, Set, Favorite, and More over the image. Full metadata and
  secondary actions stay collapsed until the user asks for them, while the pager
  appends newly loaded results without reordering the item currently on screen.
- **Raised the Jackson security floor to 2.18.9**: yt-dlp's legacy transitive
  Jackson 2.11.1 dependency now resolves to the patched 2.18.9 line, with the
  resolved artifacts covered by Gradle SHA-256 dependency verification.
- **Shipped a current yt-dlp payload with guarded updates**: the app-level
  extractor payload is the official 2026.07.04 release, pinned by SHA-256 and
  verified from the packaged resource; stable-channel updates now roll back if
  they fail to reach that security floor.
- **Stabilized video preview surfaces**: feed playback now stops before the
  immersive player opens, and both players crop inside fixed SurfaceView bounds
  instead of resizing decoder output buffers after format discovery.
- **Added an optional YouTube PO-token provider path**: Settings can point yt-dlp
  at a credential-free HTTPS bgutil server. Aura packages the reviewed 1.3.1
  provider plugin, verifies its release hash before activation, and keeps the
  standard extractor path when no provider is configured.
- **Made YouTube extraction failover explicit**: search, preview, and download
  audio now share a cancellation-safe NewPipe-to-yt-dlp policy. Sounds reports
  when the backup extractor is active and shows a specific "YouTube changed
  something" recovery state when neither engine can serve the request.
- **Updated Media3 from 1.5.1 to 1.8.0** across ExoPlayer, HLS, sessions, and
  player UI, retaining Aura's compileSdk 35 floor while taking the newer audio,
  video, scrubbing, and media-session reliability fixes.
- **Bounded Reddit RSS pagination metadata**: page cursors now live in one
  atomically updated 64-entry rolling value instead of permanent per-page DataStore
  keys, and first use removes every legacy `reddit_rss_page_v2_*` key.

## v6.35.1 (2026-07-15)

On-device QA pass on a Galaxy S22 Ultra (Android 16) following the v6.35.0 audit.
Verified live: cold start (245 ms, clean logcat), onboarding, all five tabs,
dark/light themes, sound preview first-play progress, universal search typing and
provider handoff, whole-library export/import round-trip through SAF, wallpaper
apply, and reboots with the weather live wallpaper active. A persistent logcat
crash monitor during the session caught two P1s that only reproduce on-device:
- **Fixed weather wallpaper crash loop on Android 16**: calling
  `setTouchEventsEnabled(true)` from `onSurfaceCreated` recurses on SDK 36,
  the framework re-runs `updateSurface()`, which re-dispatches
  `onSurfaceCreated`, ending in `StackOverflowError` every time the system
  recreates the wallpaper surface (observed as a repeating wallpaper-process
  crash starting minutes after reboot). The call now happens once in
  `Engine.onCreate`, before any surface exists.
- **Fixed BOOT_COMPLETED ANR**: `RingtoneRestorationReceiver` did DataStore and
  ContentResolver reads under the broadcast deadline via `goAsync()`; under
  post-boot CPU pressure the deadline blew and the process ANR'd. The receiver
  now enqueues a WorkManager job (no deadline) and returns immediately.
- **Fixed duplicate apply feedback**: applying a wallpaper showed two stacked
  snackbars (the screen-local "Set as … wallpaper" and the global
  "Applied to …" with Undo). Feedback now goes through the global bus only,
  which survives navigation and carries the Undo action. Same fix on the undo
  path ("Reverted" + "Reverted to previous wallpaper").
- **Fixed "1 items" grammar** in the whole-library export/import feedback:
  proper plurals resources.
- Version-consistency gates synced (fastlane changelogs 134/135, release
  metadata JSON), these had drifted red with the v6.35.0 bump.

## v6.35.0 (2026-07-15)

Deep audit release, ~45 verified fixes across correctness, data safety, UX, i18n, and theming.

### Critical / high
- **Live wallpapers crash-looped on the lock screen after reboot**: the direct-boot
  manifest flag survived a fix that moved all reads back to credential-encrypted
  storage, so FBE devices bound the services before first unlock and every prefs
  read threw. Removed `directBootAware` from all three wallpaper services.
- **Hostile or stale `navigate_to` launch extras could crash the app at startup**:
  the exported launcher activity passed the extra into navigation unvalidated.
  Unknown routes now fall back to the start destination.
- **Discover secondary sources (NASA, Wikipedia, Lemmy, Bing) were silently missing
  most of the time**: the 1.2 s budget discarded completed results on timeout while
  still blocking on the stragglers. Completed sources are now kept and stragglers
  cancelled.

### Correctness & reliability
- Sequential (no-shuffle) wallpaper rotation no longer pins to the first item after
  one full cycle: the no-repeat FIFO now dedupes and resets when exhausted, and
  lock-only rotation applies the deterministic pick instead of a random alternate.
- Day/night rotation schedules now require network if either half of the day needs
  it, instead of baking in the constraint of whichever source matched at
  scheduling time.
- Ringtone/alarm shuffle and time-of-day sound profiles survive reboots and app
  updates: the workers now record what they applied so the boot restoration
  receiver no longer stomps them with a stale manual selection; single profiles
  and partial 24H packs re-apply on their next window instead of running once.
- Disabling ringtone shuffle no longer silently kills alarm shuffle (shared worker
  is cancelled only when both are off).
- 60-second voice recordings are no longer deleted as "too short" when the
  recorder auto-stops at the cap; recording auto-finalizes, and start/stop
  failures surface errors instead of doing nothing.
- Audio previews: the progress bar works on the first play after launch, and
  player errors (expired stream URLs) clear the stuck playing/resolving state.
- Sounds tab: switching to Community mid-load no longer lets the stale load
  overwrite the community feed; exiting search cancels the in-flight search.
- Wallpaper search actions (find similar, random, color) now cancel and replace
  each other and the browse load, no more feed clobbering across tabs.
- Video wallpapers: searching after scrolling no longer 400s Pixabay with a stale
  page number; a cancelled load no longer clears the new load's spinner (showing
  a false "No matches" during search); the applying overlay blocks input and
  concurrent applies are guarded; evicted stream URLs un-mark their items so they
  don't spin forever.
- Rotate-on-unlock/screen-off survives process death: the trigger service re-reads
  its toggles on a sticky restart instead of stopping itself.
- Wallpaper editor: releasing a filter slider at its default no longer lets the
  previous render overwrite the image, Reset clears the processing overlay, and a
  single overlay drag no longer flushes the whole 20-step undo history (gesture
  coalescing, with undo-boundary reset).
- Weather wallpaper: dim reveal re-dims under reduced motion, and the legacy
  coordinate fallback for adaptive tint actually takes effect after upgrade.
- SourceMetrics: a persisted sub-threshold failure streak is cleared on success
  (no more false DEGRADED after restart), and provider timeouts now count as
  failures so degraded-source cooldowns actually engage; NASA/Wikipedia policy
  aliases resolve in diagnostics.
- Lemmy: responses are cached per the declared 15-min TTL, pagination uses the
  pre-filter page size, and Wikipedia POTD uses the UTC date its feed is keyed by.
- Provider credential store: keystore key generation is process-locked (no more
  orphaned ciphertext from concurrent first use), and a transient keystore
  failure no longer flags credential storage broken for the whole session.

### Data safety
- Failed scheduled backups no longer leave empty files that evict good backups
  from retention; theme-pack import failures no longer orphan up to 128 MB of
  extracted assets (import dirs are also pruned when superseded), exports clean
  their temp copies and delete truncated output, and colliding asset names inside
  a pack no longer overwrite each other.
- Whole-library backup (shipped unreachable in v6.34.x) is now wired into
  Settings > Backup with validated, idempotent import (https-only URLs,
  enum-checked sources, name-merged collections).
- Gallery video export no longer leaves an orphaned 0-byte MediaStore row on
  failure (pending-flag flow with cleanup).
- Diagnostics bundles redact live-wallpaper media paths like the crash log.

### UX / accessibility / i18n
- Universal search: fast typing no longer drops keystrokes, rotation keeps the
  query, URL fields no longer match every item (searching "http" returned
  everything), favorites aren't listed twice, favorite-origin local files open
  the item instead of a Downloads dead end, the history dropdown tracks the real
  field height at large font scale, and the offline state shows the disabled
  provider reasons instead of a generic no-results card.
- Preview-screen wallpaper applies report failures via snackbar (previously
  silent); apply/undo feedback strings are localized resources.
- Settings: permission-scope badges no longer break in non-English locales
  (enum-based), the hardcoded green "granted" tint uses a theme token, ~120
  hardcoded English strings across diagnostics/dialogs/subtitles moved to
  resources (with proper plurals, also fixing "90 min → 1 hours"), shader/VFX/
  interval pickers scroll on short screens, theme-pack rows disable while a
  transfer runs, and progress bars use on-scale 4 dp radii.
- Sound detail: a failed similar-sounds load shows an honest error with Retry
  instead of "No close matches".
- Widget: last-shuffle time honors the device 12/24-hour setting.
- Embedded photo picker: reflection failures in the async session callback fall
  back to the standard picker instead of crashing; bottom sheet uses an on-scale
  12 dp radius; OEM battery-guidance deep links now resolve on Android 11+
  (package visibility declarations).

## v6.34.6 (2026-07-01)
- **Unified local Library hub**: added a first-class Library tab that groups
  Favorites, Downloads, Collections, Local imports, Recent activity, and
  backup/restore entry points while preserving existing deep links and
  local-first copy.
- **Functions dependency hardening**: pinned safe transitive versions for
  `form-data`, `protobufjs`, and `uuid` so the community Functions package
  audits cleanly without forcing an incompatible Firebase Admin major upgrade.
- **Provider credential storage**: migrated user-entered provider keys from
  DataStore to Android Keystore-backed AES-GCM storage, with legacy migration,
  backup exclusions, and a Settings warning when Keystore access is unavailable.
- **Source health diagnostics**: expanded Settings diagnostics with per-provider
  last success/failure/disabled timestamps, fallback status, retry guidance, and
  sanitized support-bundle source health rows.
- **Background recovery diagnostics**: added manufacturer-aware OEM battery
  recovery guidance for Data Saver, metered-network waits, missing WorkInfo, and
  long-enqueued WorkManager jobs in Settings and support bundles.
- **Release documentation**: removed workflow-era build/release references from
  active setup docs and clarified the local-only verification and signed
  artifact path.
- **Adaptive large-screen shell**: added width-aware primary navigation that
  keeps bottom navigation on compact screens and switches to a permanent rail on
  expanded screens, with stable expanded Wallpapers/Sounds fixtures.
- **Universal on-device search**: added a Library search entry that returns
  segmented saved/local wallpapers, videos, sounds, collections, downloads,
  favorites, and local files with offline provider handoff states and local
  search history controls.
- **FOSS flavor boundary**: added full/FOSS distribution flavors, isolated
  Firebase, Google Services, Play Services ML Kit, and App Check to the full
  flavor, compiled FOSS against local no-op adapters, and made the F-Droid
  preflight pass for the FOSS variant.
- **Consistent browse rails**: added shared Popular, Newest, Categories, and
  Collections/Local rails across Wallpapers, Video Wallpapers, and Sounds while
  preserving source-specific refine controls and local fallback actions.
- **Depth portrait composer**: added a wallpaper-editor depth panel that
  segments subjects into blurred/tinted/AMOLED portrait backgrounds with frame
  presets, MediaStore export, apply actions, and Aura Parallax handoff.
- **Wallpaper text and sticker layers**: added local text/sticker overlays in
  the wallpaper editor with drag/move, scale, rotate, color, undo, MediaStore
  export, and apply/parallax rendering through the existing wallpaper pipeline.
- **Local theme packs**: added Settings export/import for portable Aura theme
  packs that bundle JSON recipes for wallpapers, video wallpaper, sounds,
  widget tint metadata, and launcher shortcuts with bounded local assets where
  Android grants file access.
- **Play-ready local AAB dry run**: made release artifact validation require
  the signed Play AAB, bundle manifest evidence, bundletool validation, upload
  key fingerprint, checksums, and Play App Signing owner-step receipt alongside
  the GitHub/Obtainium APK.
- **HEIF/AVIF wallpaper ingestion**: added a single image-format policy for
  auto-rotation, local apply, editor, and community upload flows. HEIF is
  accepted on Android 8+, AVIF is accepted where Android 14+ decoding is
  available, and community uploads transcode to fresh JPEG bytes with
  metadata/location stripping before Firebase upload.
- **Wallpaper ViewModel split**: moved browse/loading, shared wallpaper state,
  and identity helpers out of the root Hilt ViewModel, keeping wallpaper
  ViewModel files under the 500-line feature-boundary gate.
- **Sounds ViewModel split**: moved feed loading, YouTube search/import,
  playback/progress, community upload/moderation, and sound selection state into
  feature-owned modules. Sound playback now continues when switching tabs.
- **Embedded Photo Picker imports**: added an API-gated embedded image picker
  for wallpaper uploads and collection QR imports, with portrait-grid
  customization and the existing scoped Photo Picker as fallback.
- **Pseudolocale and RTL gate**: enabled debug pseudolocales and added compact
  English XA plus Arabic XB RTL route fixture coverage before real translation
  packs are introduced.
- **Provider backoff policy**: normalized provider timeout, backoff, cache
  fallback, and disabled-source diagnostics across network sources, with
  coverage for Retry-After, timeout, DNS, and disabled-provider cases.
- **Curated AGSL shader gallery**: added six built-in live-wallpaper shader
  backgrounds, a Settings picker with no user-authored shader input, API 33+
  RuntimeShader rendering, and static Canvas fallback for older Android releases.
- **On-device wallpaper style learning**: Discover ranking now adapts after
  local apply, favorite, and hide signals, stores the learned taste profile only
  in app-private preferences, and exposes a Settings reset action.

## v6.34.5 (2026-07-01)
- **Route-level accessibility release gate**: replaced primitive-only Compose
  accessibility checks with debug route fixtures for Wallpapers, Sounds detail,
  Settings diagnostics, Videos, and Wallpaper Editor states. The JSON policy and
  validator now require every automated fixture to match the executed surfaces.

## v6.34.4 (2026-06-28)
- **Compose localization extraction**: moved the remaining scanned Compose UI
  strings for onboarding, downloads, collections, detail, preview, diagnostics,
  licenses, community, editor, and video wallpaper flows into resources, reduced
  the hardcoded-string baseline to zero entries, and taught the checker to ignore
  preview fixtures and Compose animation tooling labels.
- **Local release policy gates**: converted release validation to the
  local-only distribution model, removed workflow requirements from release
  policy checks, refreshed release dry-run/supply-chain/SBOM metadata, and
  kept signed APK/AAB, checksum, notice, native-compliance, and GitHub Release
  upload evidence documented together.

## v6.34.3 (2026-06-27)
- **Settings decomposition**: split the 2,628-line Settings screen into
  feature-owned Compose section files for wallpaper rotation, scheduler,
  backup, smart/live wallpaper, sounds, video, services/community, storage,
  diagnostics, permissions, and about. Added a package-level state holder and
  focused contracts that keep the root Settings screen below 500 lines.

## v6.34.2 (2026-06-27)
- **Roadmap hygiene**: replaced stale shipped implementation history in
  `ROADMAP.md` with the current actionable backlog, normalized blocked work into
  `Roadmap_Blocked.md`, and removed the duplicate `Roadmap_Blocks.md` variant.

## v6.33.0 (2026-06-19)
- **Android 17 audio hardening compliance**: video wallpaper MediaPlayer now
  sets non-media AudioAttributes and deselects audio tracks after prepare so
  muted video playback does not create an AudioTrack that Android 17's
  background audio enforcement could silently reject.
- **OEM battery optimization guidance**: when any wallpaper rotation trigger
  is active, Settings shows a manufacturer-detected guidance item (Samsung,
  Xiaomi, OnePlus, Huawei, vivo, ASUS) that deep-links to the relevant OEM
  battery settings page. Addresses the #1 reliability complaint across all
  FOSS wallpaper changers.
- **Ringtone shuffle from downloads**: new Settings toggle under Sounds
  periodically sets a random downloaded sound as the system ringtone via
  WorkManager. Configurable interval (hourly to every 3 days), avoids
  repeating the last-applied sound. No new permissions required, uses
  already-downloaded sounds in MediaStore.
- **SoundsViewModel decomposition**: community operations (voting, recording,
  uploading, reporting, blocking, deletion) extracted to focused
  `SoundCommunityActions` class. SoundsViewModel delegates to it via thin
  one-liner methods. Constructor unchanged, all existing tests pass
  without modification.
- **Compose @Preview fixtures**: added preview composables for AuraStateCard
  (empty/error/light variants), SettingsSection (dark/light), SettingsToggle,
  SettingsItem, SettingsMetric, and OEM battery guidance. Previews render in
  Android Studio without Hilt injection for faster UI iteration.
- **AV1 codec support detection**: new `Av1CodecSupport` singleton queries
  `MediaCodecList` for hardware AV1 decode capability at startup. Exposes
  `hasHardwareAv1Decode` and `preferredVideoMimeTypes()` for codec-aware
  video format selection. Risk register updated to reflect current AV1
  install base (Android 13+ mandates hardware decode).
- **NASA APOD wallpaper source**: Astronomy Picture of the Day appears in the
  Discover feed as a daily hero card on page 1 and random historical images on
  subsequent pages. Zero-auth NASA API, image-only filtering, cached per
  session, source badge shows NASA attribution and photographer credit.
- **Test fixture repair**: contract tests updated to follow Settings UI
  primitives (SettingsSection, SettingsToggle, SettingsRadioOptionRow,
  SettingsMetric) to their new home in SettingsComponents.kt after the
  recent extraction refactor.

## v6.32.9 (2026-06-19)
- **Backup reliability hardening**: scheduled favorites backup now clamps
  persisted retention values at runtime before pruning, preventing corrupt
  preferences from crashing cleanup or deleting more backups than intended.
- **Settings recovery polish**: changing local/backup folders releases stale
  SAF grants, and permission recovery dialogs now show calm feedback if Android
  settings cannot be opened on an OEM build.

## v6.32.8 (2026-06-19)
- **Settings automation polish**: surfaced scheduled favorites backup with
  writable-folder validation, interval and retention controls, and clear paused
  states when SAF permission needs repair.
- **Rotation legibility control**: added a Settings dimming slider for
  auto-rotated and trigger-rotated wallpapers so bright images can be made more
  readable behind the clock and status bar.

## v6.32.7 (2026-06-18)
- **Collection import safety**: QR-code collection imports now cap input bytes,
  validate decoded image dimensions before bitmap allocation, and always recycle
  decoded bitmaps after ZXing scans.

## v6.32.6 (2026-06-18)
- **External link safety**: Settings, licenses, video policy links, and
  wallpaper source links now use a shared launcher that rejects local/script
  schemes and shows consistent feedback when Android has no handler.

## v6.32.5 (2026-06-18)
- **yt-dlp rollback hardening**: guarded recursive cleanup to the managed
  yt-dlp runtime directory and made rollback restore failures preserve the
  currently installed runtime instead of risking a half-copied recovery state.

## v6.32.4 (2026-06-18)
- **Community reliability**: bounded Firebase RTDB reads with an 8-second
  timeout across community votes, uploads, creator profiles, moderation reports,
  blocked-user lists, and shared collection imports so flaky networks fail into
  existing error/empty states instead of leaving screens loading indefinitely.
- **Creator dashboard performance**: replaced per-upload vote-count reads with a
  single timed vote-index read, eliminating the cold-load fan-out that could
  trigger dozens of individual Firebase requests.
- **Wallpaper editor trust**: when memory pressure forces an edited preview to
  render below the source resolution, the editor now shows a persistent
  reduced-resolution warning instead of silently applying a lower-detail output.

## v6.32.3 (2026-06-17)
- **Compose screenshot coverage**: added Roborazzi JVM screenshot tests with
  deterministic route-state fixtures for wallpapers, sound detail, settings,
  video wallpapers, and the wallpaper editor. CI now verifies the golden
  captures on every push.

## v6.32.2 (2026-06-17)
- **YouTube video metadata reliability**: video wallpaper search now probes
  yt-dlp stream metadata for dimensions, rotation, duration, MIME type, and
  codec instead of using thumbnail dimensions as orientation data. Unknown
  metadata is labeled as unknown instead of being inferred from thumbnails.

## v6.32.1 (2026-06-17)
- **Reddit provider restored**: `isProviderEnabled()` always returned false
  (pref value read and discarded), Reddit wallpaper feeds were completely dead.
- **Bitmap leak fixes**: QR decode in CollectionExporter now recycles bitmap
  after pixel extraction; applyDarken recycles result on canvas draw failure;
  ParallaxWallpaperService handles Bitmap.copy null on OOM.
- **CancellationException rethrow** in SmartCropDetector, SoundUrlResolver,
  ContactRingtoneService, and AudioTrimmer (trim/normalize/convert).
- **Thread safety**: UploadRepository community uploads uses synchronizedSet
  and AtomicReference for cross-thread snapshot access.
- **Performance**: fetchWallpapersByKeys parallelized with async/awaitAll
  and 8s per-key timeout; recordDisabledProvider no longer fires real API
  requests for disabled providers.
- **Security**: AudioPreviewCache disables cross-protocol redirects
  (HTTPS-to-HTTP downgrade prevention).
- **Reliability**: SoundEditorViewModel onPrepared callback guards against
  released MediaPlayer race with stopPlayback.

## v6.32.0 (2026-06-17)
- **Community Favorites hydration**: Top-voted community wallpapers that exist
  only in Firebase RTDB now resolve in the Community Favorites row instead of
  silently dropping. fetchTopVoted detects cw_ IDs missing from Room cache and
  fetches metadata from /community_wallpapers.
- **Scheduled automatic backup**: New AutoBackupWorker exports favorites to a
  user-chosen SAF folder on a configurable interval (daily/weekly). Old backups
  are pruned to keep the last N copies. Preferences for backup enable, folder
  URI, interval, and keep count.
- **Rotation-time darken effect**: Optional darken (0-100%, off by default)
  applied to auto-rotated and triggered wallpapers via a brightness ColorMatrix
  in WallpaperApplier. Improves status-bar and clock legibility on bright
  rotated wallpapers.

## v6.31.4 (2026-06-16)
- **Settings feedback and picker polish**: Settings now uses Aura's shared
  snackbar feedback instead of raw Android toasts, and repeated radio pickers
  now share one full-row 48dp selectable pattern for clearer touch,
  keyboard, and screen-reader behavior.
- **Favorites recovery empty states**: empty wallpaper and sound favorites now
  expose a direct Import backup action with clearer restore-focused copy,
  reducing first-run and device-migration dead ends.
- **Release-polish guardrails**: expanded contract coverage for Settings
  snackbar feedback, shared picker rows, and Favorites restore actions.

## v6.31.3 (2026-06-16)
- **Premium UX polish pass**: unified browse headers for sounds and video
  wallpapers, added clearer tab/source-specific copy, made bottom navigation
  selection visible beyond color alone, and standardized Aura snackbar feedback
  across detail, editor, collection, generated-wallpaper, sound, and wallpaper
  flows.
- **Accessibility and state feedback**: shared state/status components now mark
  headings and polite live regions so loading, degraded-source, empty, and error
  states read more predictably.

## v6.31.2 (2026-06-15)
- **Community upload deletion request copy**: sound and wallpaper upload
  disclosures now tell users to copy/share the Settings deletion request code
  or use the privacy-policy hosted web request path if Aura is unavailable.
- **Community deletion orchestrator apply gate**: the trusted deletion
  orchestrator can now run an explicit RTDB apply mode with request-code,
  plan-hash, OAuth token, and timeout gates, then emit a redacted completion
  receipt while preserving dry-run as the default.
- **Video wallpaper provenance links**: apply confirmation now shows source,
  license, creator, provider terms, report, and rights/takedown links for
  remote video wallpapers, with policy-backed action gating before apply.
- **Community deletion orchestrator dry-run**: added a trusted operator bundle
  builder that composes request-code lookup, RTDB deletion planning, review,
  local simulation, private executor packaging, REST dry-run receipts, pre-Auth
  upload Storage-handle inventory, retry guidance, and requester-safe receipt
  output without contacting Firebase in dry-run mode.
- **Target-37 toolchain gate**: added a release preflight that keeps the current
  SDK-35 lane green but blocks any partial API 37 compile/target bump unless
  AGP, Gradle, and the installed Android SDK platform/build-tools floor are
  ready for Android 17.
- **Community upload public-data disclosure**: upload dialogs now disclose owner
  deletion and deletion-request paths before publishing, and sound/wallpaper
  upload callables no longer store original local filenames in public catalog
  metadata.
- **Provider-policy reports**: the existing "Provider policy violation" report
  reason is now accepted by the community report Cloud Function and RTDB report
  validation, so wallpaper/sound report dialogs can submit provider-specific
  policy concerns instead of falling back to generic safety or rights reasons.
- **Community write hardening**: community report submission, voting, creator
  follows/profile edits, user blocks, and upload metadata finalization now rely
  on the App Check/Auth-backed Cloud Function callables instead of falling back
  to client-side Realtime Database writes. RTDB rules now keep those mutation
  paths callable/admin-owned while preserving public reads and owner delete
  authority for existing upload records.
- **Deep audit pass**: Fixed callable fallback bypass in both upload repositories
  (sound + wallpaper), if the Cloud Function returned an unexpected status or
  threw a non-`CommunityCallableException` error, the already-uploaded Storage
  file was deleted without falling through to the direct-database metadata write.
  Removed wasted API calls in `AutoWallpaperWorker` when rotation source
  providers are disabled (both scheduler and legacy paths were calling the
  provider's fetch function before returning success). Fixed sound editor fade
  slider range: `coerceAtLeast(100f)` let the slider extend past the clip's
  actual half-duration, mismatching the ViewModel's clamping and causing the
  thumb to jump on release.
- **Compact-screen disclosure and collection polish**: community guidelines and
  generated-wallpaper disclosure dialogs now keep long policy copy scrollable
  with bounded dialog corners. Collection import, QR share, and wallpaper-detail
  collection picker flows now stay scrollable and keyboard-aware on short
  screens. Wallpaper detail horizontal action chips now keep row-level
  accessibility labels even when partially clipped in the scroller.
- **Additional release-readiness polish**: Settings API-key and YouTube query
  dialogs now remain scrollable and keyboard-aware on compact screens, with
  password keyboard hints for provider keys. Wallpaper, video wallpaper, AI
  style, and sound browse/filter controls now use explicit 48dp touch-target
  rows where compact controls previously appeared and align on the app's
  bounded 8dp control shape.
- **Stricter release UI polish**: creator profile editing now stays scrollable
  and keyboard-aware on compact screens, AI wallpaper prompts avoid IME
  overlap, contact assignment keeps the selected-contact flow scrollable, and
  Settings picker rows expose full 48dp radio targets. Preview, feed, detail,
  sound, and video chrome now use bounded corner radii instead of circular
  backdrops for more consistent visual language.
- **Release polish pass**: community report, sound upload, and wallpaper upload
  dialogs now keep form content scrollable and IME-aware on compact screens.
  Sound upload category/license chips wrap instead of overflowing at large text
  sizes, and sound detail bottom spacing now uses navigation-bar insets instead
  of fixed padding.
- **Device-verified wallpaper header polish**: fixed `CompactSearchField`
  vertical expansion on real devices so the wallpaper header keeps a compact
  search row instead of consuming the first viewport before wallpaper cards.
  Settings overview text now renders active personalization as a complete
  sentence instead of a one-phrase fragment. Settings toggles now expose one
  labeled row-level accessibility target instead of a separate unlabeled switch.
- **Planning-doc manifest gate**: expanded `tools/manifest_consistency_check.py`
  beyond ROADMAP/RESEARCH so current-state README sections and local context
  docs are checked against Gradle and Functions manifests. `verify.yml` now
  runs the gate before Gradle work, and new fixture tests reject stale README,
  and community callable runtime claims.
- **Sound detail large-text polish**: the ringtone/notification/alarm and
  secondary sound actions now switch to stacked/wrapped controls at larger font
  scales, use minimum heights instead of fixed heights, and allow two-line
  centered labels so 200% text does not clip the primary apply actions.
- **Provider health persistence and auto-fallback**: `SourceMetrics` now
  persists failure state to SharedPreferences with a 24-hour cooldown so
  degradation survives process death. `isDegraded()` / `degradedSources()`
  expose persistent health. Daily wallpaper worker skips degraded sources
  when alternatives exist (Bing/Wallhaven fallback chain). Wallpapers,
  Sounds, and Video screens show a subtle "Limited source health" banner
  when degraded sources are active. Diagnostics bundle includes degraded
  source list for support triage.
- **Live wallpaper engine recovery receipts**: new `LiveWallpaperReceiptStore`
  tracks surface lifecycle, visibility changes, draw heartbeats, errors,
  and recovery actions for all three live wallpaper engines (video, weather,
  parallax). SharedPreferences-backed with UTC timestamps. Diagnostics
  bundle now includes a "Live wallpaper engine receipts" section surfacing
  stale/frozen engine state, surface recreation counts, last error, and
  last recovery action for support triage. Draw receipts are throttled to
  one write per 30 seconds to avoid I/O pressure.
- **Permission and source transparency panel**: new Settings section
  between Diagnostics and About lists every manifest permission with
  its scope (Local/Remote), data behavior description, and live
  Granted/Not granted status for runtime permissions (notifications,
  location, contacts, microphone). Covers wallpaper, internet,
  notifications, location, contacts, microphone, modify settings, and
  foreground service.
- **Navigation 3 decision**: evaluated Nav 2.9 vs Nav 3 for the N-1
  toolchain pass. Decision: skip Nav 2.9, target Navigation 3 directly.
  Codebase surface: 22 destinations, 51 NavType declarations, 31
  navigate calls. Nav 3 eliminates string-route boilerplate, enables
  true predictive-back via NavDisplay, and avoids a two-step migration.
  N-1 scope, NX-4, NX-13, and all "Navigation 2.9" references updated.
- **Manifest consistency check**: new `tools/manifest_consistency_check.py`
  compares dependency/runtime version claims in ROADMAP.md and RESEARCH.md
  current-state sections against `gradle/libs.versions.toml`,
  `app/build.gradle.kts`, and `functions/package.json`. Reports stale
  claims and duplicate active roadmap titles. Aspirational/target versions
  in upgrade roadmap items are skipped.
- **Compose accessibility semantics pass**: Added missing
  `contentDescription` to interactive icons that lacked TalkBack
  element names: VideoWallpapersScreen hide/preview icon buttons,
  WallpaperDetailScreen palette color search dots, SoundDetailScreen
  favorite toggle icon. Verified existing `stateDescription`,
  `customActions`, `progressBarRangeInfo`, and decorative `null`
  contentDescription patterns are correct across all screens.
- **Reduced motion accessibility**: when the system `ANIMATOR_DURATION_SCALE`
  is 0 or the new manual "Reduce animations" toggle in Settings is enabled,
  all live wallpaper particle effects (weather, VFX, touch ripples) are
  disabled and the 30 FPS draw loop stops (static background only). Compose
  transitions already respect the system animation scale natively.
- **Opus audio output format**: AudioTrimmer now supports Opus codec
  (`libopus` at 48kbps in OGG container) for convert, trim-with-fade, and
  standalone fade operations. Sound editor adds a format picker chip row
  (MP3, OGG, Opus, WAV, FLAC, M4A) between fade controls and apply buttons.
  Converting reloads the waveform and resets trim/fade state for the new file.
- **"Set With..." intent-filter receiver**: other apps (gallery, file managers,
  browsers) can now delegate wallpaper-setting to Aura via `ACTION_ATTACH_DATA`
  with `image/*` MIME type. Aura opens the crop/edit/apply flow with the
  received image. Supports `content://` and `file://` URIs via
  `ContentResolver.openInputStream()`, in addition to existing HTTP(S) loading.
  Back navigation returns to the calling app.
- **Wallpaper action capabilities**: added `WallpaperLicensePolicy.kt` with
  per-wallpaper action-capability gates (APPLY/DOWNLOAD/SHARE/EDIT) mirroring
  the existing sound license system. Source-specific rules for Bing (download/
  edit confirmation, share disabled), Reddit (edit disabled), Community
  (confirmation for user-upload license), AI-generated (share confirmation),
  and Creative Commons license gates (NC confirmation, ND edit disabled).
  Unavailable-source wallpapers disable all actions.
- **Video wallpaper provenance and license policy**: `VideoWallpaperItem`
  gains `contentSource`, `license`, and `sourcePageUrl` fields. New
  `VideoWallpaperLicensePolicy.kt` gates APPLY/DOWNLOAD/SHARE per
  provider: YouTube disables share and requires apply/download
  confirmation, Reddit requires apply/download confirmation, Pexels and
  Pixabay require download confirmation. Missing source link or uploader
  disables share for remote sources. 10 focused tests.
- **Foreground-service declaration packet**: checked JSON manifest
  documents both foreground services (AudioPlaybackService/mediaPlayback,
  RotationTriggerService/specialUse), all three notification channels,
  Play declaration justifications, and demo-video steps. CI-gated.
- **Managed storage ledger**: checked JSON ledger documents all 13
  storage locations (cacheDir, filesDir, databases, DataStore,
  MediaStore) with path, budget, retention, backup exclusion status,
  user cleanup action, and uninstall behavior. CI-gated.
- **Export format golden fixtures**: seven compatibility tests cover v1
  favorites export schema forward/backward compatibility, including
  future-version unknown-field resilience and legacy v0 plain-list
  format parsing.
- **Aura Originals upstream attribution**: manifest schema gains
  `creator`, `curationDate`, and `reviewResult` fields for upstream
  Freesound attribution. CI provenance gate validates CC0 license,
  HTTPS URLs, creator attribution, and review status on all entries.
- **Baseline profile generated**: 34,521 profiled methods covering
  Wallpapers, Videos, Sounds, Favorites, and Wallpaper Detail critical
  journeys. Generated on Samsung S22 Ultra (SM-S908U1, Android 16, API
  36). Startup profile included. Compiled into release APKs to
  pre-optimize hot methods via ART for faster cold start and reduced
  first-scroll jank.
- **Test suite restored**: fixed 11 pre-existing test compilation and
  runtime failures from the recent audit pass (SourceMetrics context,
  reduceAnimations pref, external automation title, applicationContext
  mock). 554/554 tests green.
- **yt-dlp CVE batch remediation**: expanded `ytdlp-cve-policy.json` from
  schema v1 (CVE-2026-26331 only) to v2 tracking all 5 yt-dlp CVEs
  (CVE-2026-26331, CVE-2026-50019, CVE-2026-50023, CVE-2026-50574,
  CVE-2025-54072). Forbidden options list now covers `--netrc-cmd`,
  `--cookies`, `aria2c`, `--downloader`, and `--exec`. Policy checker
  validates all 6 forbidden options; 9 unit tests cover v1 compat and v2
  rejection of each CVE-related flag. Risk Register consolidated to one row.
- **contentDescription audit (false positive)**: audited all 106
  `contentDescription = null` instances across 21 Compose UI files. Every
  instance is correctly null: icons inside labeled Buttons (text provides the
  label), icons inside IconButtons with `.semantics { onClick(label = ...) }`
  blocks, decorative status icons adjacent to text, thumbnail images, or
  leading/trailing chip/menu icons. No changes needed, the codebase already
  follows proper Compose accessibility patterns via semantics blocks.
- **Centralized notification channels**: extracted all notification channel
  definitions into `NotificationChannels.kt` singleton. `FreeVibeApp.onCreate()`
  creates all three channels (media_playback, daily_wallpaper,
  aura_rotation_triggers) at startup. Removed duplicate channel creation from
  `DailyWallpaperWorker` and `RotationTriggerService`; both now reference the
  centralized channel ID constants.
- **Provider policy report reason**: added `PROVIDER_POLICY` to
  `CommunityReportReason` for reporting community uploads that violate
  third-party provider terms (e.g., re-uploaded Pexels/Pixabay content).
- **Locale.ROOT sweep**: fixed 7 remaining machine-use case transformations
  across AI prompt normalization, wallpaper feed term matching, content source
  label formatting, rate-limit host matching, file extension checks, and daily
  notification source names. Prevents Turkish-locale garbling.
- **Localization extraction (editors + screens)**: moved all hardcoded strings
  from AiWallpaperScreen, WallpaperEditorScreen, WallpaperCropScreen,
  SoundEditorScreen, CollectionsScreen, CommunityReportsScreen,
  WallpaperDetailScreen, WallpapersScreen, VideoWallpapersScreen,
  CategoriesScreen, CreatorProfileScreen, LicensesScreen,
  WallpaperPreviewScreen, and VideoWallpaperPreviewScreen into strings.xml.
  Adds ~130 new string resources with shared common strings for repeated
  labels (Cancel, Back, Home, Lock, Both, Done, Save, Discard, etc.).
- **Premium UI feedback polish**: added a shared inline status banner for
  recoverable provider failures, surfaced last-good-result recovery on
  wallpapers/sounds/video, and tightened Settings/Favorites spacing, state
  labels, borders, and progress feedback.
- **Native compliance drift gate**: native/copyleft inventory checks now derive
  youtubedl-android and NewPipe coordinates from Gradle so dependency bumps
  cannot leave the reviewed payload lock checking stale versions.
- **YouTube extractor self-update**: added a manual Settings action for stable
  yt-dlp runtime updates, rollback until the next successful extraction, and
  diagnostics coverage for active extractor version/status.
- **Localization extraction batch**: moved navigation titles, community
  guidelines/report dialogs, and recent-search actions into Android string
  resources, then refreshed the hardcoded-string baseline.
- **Backup/restore path reconciliation**: startup now clears stale local paths
  for restored favorites/download history when app-private files or MediaStore
  rows are missing, while keeping remote item provenance visible.
- **Unified import validation**: favorites and collection imports now share
  HTTPS URL caps, text caps, source enum checks, duplicate identity handling,
  and oversized collection-token rejection.
- **Transactional collection import**: collection JSON imports now create the
  collection and all normalized items inside one Room transaction, with
  duplicate source-scoped wallpapers collapsed before insert.
- **Custom accessibility semantics**: added source-backed coverage for reusable
  Compose components, Settings rows/toggles, media cards, badges, waveform
  controls, and action labels.
- **External automation hardening**: gated Tasker/MacroDroid rotation broadcasts
  behind an explicit Settings opt-in, added a 30-second burst limit, surfaced
  last-trigger diagnostics, and documented the public intent contract.
- **Localization debt gate**: added a Compose hardcoded-string scanner, JSON
  baseline, migration plan, CI check, and focused tool tests so new
  user-visible Kotlin string literals cannot land unnoticed.
- **Community upload disclosure**: clarified that public community uploads store
  the listing category, public download URL, and sanitized file name alongside
  license, source, uploader, and tags.
- **Cloud Functions runtime migration**: moved the community Functions package,
  lockfile, and Firebase CI lane from Node 20 to Node 22, refreshed the backend
  manifest, and added a high/critical production audit gate for Functions
  dependencies.
- **Supply-chain CVE hardening**: constrained youtubedl-android's vulnerable
  `jackson-databind` and `commons-io` transitives to reviewed patched
  versions, then bumped the Gradle wrapper to 8.12.1 with the reviewed
  distribution checksum and policy-test coverage.
- **Background work device evidence gate (Cycle 160)**: added a checked
  device/emulator capture packet for WorkManager baseline, metered/Data Saver,
  low battery, Doze/App Standby, and rotation-trigger coalescing evidence,
  including adb commands, artifact paths, workflow wiring, and tests.
- **Background work action hints (Cycle 159)**: added Settings and support
  bundle action hints for Data Saver restrictions, metered waits, source
  failures, network/provider errors, Aura Originals validation retries,
  permission cues, apply failures, and WorkManager retry/failure states.
- **Background work support bundle live receipts (Cycle 158)**: merged live
  WorkManager, Data Saver, and persisted worker receipt details into the copied
  crash/support diagnostics bundle.
- **Background work persisted receipts (Cycle 157)**: added local worker
  last-run receipt storage for background work success, retry, failure, error
  class, and deferral reason, then surfaced those receipts in Settings
  diagnostics.
- **Background work Settings diagnostics (Cycle 156)**: added a local
  `Settings` > `Diagnostics` > `Background work` dialog backed by WorkManager
  unique-work `WorkInfo` state counts and `ConnectivityManager` metered/Data
  Saver receipts.
- **Background work diagnostics bundle section (Cycle 155)**: added a local
  crash/support bundle background-work section covering current unique work
  names, inferred enabled state, network posture, constraints, and explicit
  pending markers for live WorkInfo and Data Saver receipts.
- **Background work network posture gate (Cycle 154)**: added a checked worker network posture packet for connected versus unmetered WorkManager constraints, Data Saver diagnostic gaps, metered-network behavior, privacy surfaces, release risk, workflow wiring, and source-backed tests.
- **Background work scheduling ledger (Cycle 153)**: added a checked WorkManager scheduling packet for periodic auto wallpaper, daily wallpaper, weather refresh, Aura Originals download, and rotation trigger one-shots, including unique work names, enqueue policies, constraints, deferral reasons, workflow wiring, and source-backed tests.
- **Rotation trigger foreground-service policy gate (Cycle 152)**: added a checked `specialUse` foreground-service policy packet for `RotationTriggerService`, Play Console declaration text, owner demo-video evidence, workflow wiring, and source safeguards.
- **Rotation trigger boot permission gate (Cycle 151)**: removed the unused `RECEIVE_BOOT_COMPLETED` permission, documented that rotation triggers resume after opening Aura, and added a verify/release gate that blocks boot permission or boot receiver drift without updated release disclosures.
- **Store asset pipeline gate (Cycle 150)**: added a checked screenshot and feature-graphic capture plan covering Fastlane image paths, four planned phone screenshots, alt text, Play/F-Droid source rules, future asset-mode enforcement, and verify/release workflow wiring.
- **SBOM readiness gate (Cycle 149)**: added a checked SBOM readiness packet that keeps generation deferred until the N-1 toolchain upgrade while enforcing the current release evidence floor, future CycloneDX/SPDX artifact names, scope, sources, and workflow wiring.
- **Release metadata consistency gate (Cycle 148)**: added a checked release metadata packet that reconciles app package/version values, Fastlane text, README links, privacy URLs, Play/alternative-store packets, release preflight commands, and expected GitHub release artifacts.
- **Alternative-store disclosure gate (Cycle 147)**: added a checked GitHub/Obtainium/Izzy/F-Droid disclosure packet covering channel status, anti-feature notes, manifest permissions, reviewed network services, proprietary dependency markers, and Izzy submission notes.
- **Community Guidelines consent gate (Cycle 146)**: added versioned community guidelines acceptance before community feeds, uploads, votes, reports, blocks, follows, profiles, and startup identity warm-up, then wired a checked consent policy gate into verify and release.
- **Play App content packet gate (Cycle 145)**: added a checked owner-ready Play App content declaration packet covering ads, app access, target audience, content rating notes, Data safety, UGC, generated content, sensitive permissions, evidence paths, and owner actions.
- **SDK Data safety surface gate (Cycle 144)**: extended the Data safety matrix check with Gradle-marker-backed SDK rows for Firebase Auth, RTDB, Storage, Functions, App Check, and Play services ML Kit/module install surfaces.
- **Local storage Data safety gate (Cycle 143)**: extended the Data safety matrix check with source-backed local storage rows for DataStore, Room, SharedPreferences, diagnostics logs, app-private media, and cache surfaces, including backup/transfer posture.
- **Network Data safety surface gate (Cycle 142)**: extended the Data safety matrix check to reconcile every reviewed network endpoint with privacy rows for data types, sharing, retention, deletion, and user controls.
- **Privacy Data safety matrix (Cycle 141)**: added a manifest-permission privacy ledger and verify/release gate that blocks permission drift without reviewed data type, purpose, retention, deletion, denial, and Play declaration rows.
- **Privacy policy link gate (Cycle 140)**: added an in-app Settings privacy-policy link plus verify/release checks that keep the public policy URL aligned across Settings, README, Fastlane metadata, and release docs.
- **On-device wallpaper decision gate (Cycle 139)**: added an evidence packet and verify-time guard that keeps local wallpaper generation on hold until device, delivery, battery/thermal, license, moderation, fallback, and FOSS-channel criteria are met.
- **Store metadata preflight (Cycle 138)**: added a checked Fastlane text/version/privacy preflight, wired it into verify and release, shortened the Play short description, and added the public privacy-policy URL to full description metadata.
- **Prompt metadata retention cleanup (Cycle 137)**: stopped saving generated wallpaper prompt text in favorite names/tags and added generated PNG cleanup after generated favorite removal.
- **Generated request cost guardrails (Cycle 136)**: added generated wallpaper session request counting, in-flight request rejection, duplicate prompt/style confirmation, and Stability account/cooldown error copy.
- **Stability key policy sentinel (Cycle 135)**: tightened the provider credential storage guard so the Stability key must remain a DataStore-backed paid-sensitive secret with blank release defaults, explicit Clear control, and `stability.ai.key` redaction coverage.
- **Generated content reporting (Cycle 134)**: added generated wallpaper report actions, generated-content reason categories, backend reason allowlist support, and privacy/reporting runbook updates.
- **Generated wallpaper disclosure (Cycle 133)**: added a persisted prompt/privacy disclosure gate before Stability requests plus a Settings review/reset path and privacy runbook.
- **Provider key clear UX (Cycle 132)**: consolidated provider API-key dialogs around explicit Save, Clear, and Cancel actions, and extended the storage policy guard to fail if the Clear path disappears.
- **Provider credential APK scan (Cycle 131)**: added a release-stage APK scanner for nonblank provider credential values and wired it after signed APK packaging before release uploads.
- **Provider credential storage policy (Cycle 130)**: classified provider credentials, documented the app-private DataStore/no-Keystore decision, added a checked storage policy gate, and surfaced Freesound key clearing in Settings.
- **Cleartext release gate (Cycle 129)**: removed the ccMixter HTTP fallback and cleartext network-security exception, added a release cleartext guard with focused tests, and wired it into verify and release preflight before signed APK builds.
- **Network endpoint inventory (Cycle 128)**: added a reviewed endpoint manifest/runbook plus a verify-time scanner and live tool tests so new hard-coded app network hosts require auth/cache/fallback review.
- **Request redaction contract (Cycle 127)**: added a shared request redactor for provider query/header/local-property credentials, reused it in crash diagnostics, and redacted source-metrics failure details before Settings displays them.
- **Diagnostics redaction fixtures (Cycle 126)**: added provider-specific crash diagnostics fixtures for Wallhaven, Pixabay, Freesound, SoundCloud, Pexels, Settings, `local.properties`, file URIs, and app-private paths, and tightened assignment redaction for dotted provider properties.
- **Provider credential release guard (Cycle 125)**: added a release preflight that verifies Gradle provider-key defaults are blank, release CI writes blank optional provider keys before signed builds, and nonblank local provider keys fail unless explicitly allowed for an internal-build review.
- **Always-on backend tool tests (Cycle 124)**: wired the lightweight `test/tools` Python suite into the always-on verify job before Android setup, so policy and support-tool drift tests run on every push, pull request, and manual verify run.
- **GitHub workflow secret guard (Cycle 123)**: added a workflow secret-reference policy and verify-time scanner, limiting workflow secret use to the reviewed release signing secrets and blocking unreviewed secret refs, unreviewed env aliases, forbidden token shortcuts, and unexpected workflow files.
- **GitHub workflow permissions guard (Cycle 122)**: added a workflow event/job-permission policy and verify-time scanner for all workflows, blocking unreviewed triggers, permission drift, unexpected jobs, unexpected workflow files, and scalar `write-all` style permission declarations.
- **GitHub Actions allowlist guard (Cycle 121)**: added a workflow action allowlist and verify-time scanner for all workflow `uses:` references, blocking unexpected workflows, unreviewed actions, local actions, unpinned refs, and forbidden floating refs.
- **Gradle wrapper checksum guard (Cycle 120)**: pinned the Gradle 8.12 wrapper ZIP SHA-256 and added a verify-time wrapper policy check for distribution URL, checksum, URL validation, storage roots, and timeout drift.
- **GitHub security settings receipt (Cycle 119)**: added a private-evidence validator and redacted receipt generator for future owner/admin GitHub branch-protection, Dependabot, code-scanning, secret-scanning, and release-attestation settings proof.
- **Dependabot update policy guard (Cycle 118)**: added weekly Dependabot version-update coverage for GitHub Actions, Gradle, root npm, and Functions npm, plus a verify-time policy check for cadence, target branch, PR limits, labels, and commit prefix.
- **GitHub security workflow policy guard (Cycle 117)**: added a checked workflow policy for Dependency Review, OpenSSF Scorecard, and Release so verify fails when security triggers, permissions, attestation, SARIF upload, release bundle, or unsafe escape-hatch expectations drift.
- **Callable rollout evidence receipt (Cycle 116)**: added a private-evidence validator and redacted receipt generator for future live community callable rollout proof across all seven contracted callable surfaces.
- **Callable wire-protocol guard (Cycle 115)**: added a checked Android callable wire-protocol manifest and validator that keep all seven community callable client methods, payload schemas, Android input types, operation prefixes, App Check token choices, response IDs, and focused tests aligned with the backend callable contract.
- **Android profile edit callable migration (Cycle 114)**: added Android creator profile payload normalization, extended the shared callable client for `updateCreatorProfile`, routed creator profile saves through the callable when Firebase Auth is available, and added an edit action to the creator profile screen.
- **Android wallpaper upload finalizer callable migration (Cycle 113)**: added Android wallpaper upload metadata payload normalization, extended the shared callable client for `finalizeCommunityWallpaperUpload`, and routed post-Storage wallpaper upload metadata finalization through the callable when Firebase Auth is available.
- **Android sound upload finalizer callable migration (Cycle 112)**: added Android sound upload metadata payload normalization, extended the shared callable client for `finalizeCommunitySoundUpload`, and routed post-Storage sound upload metadata finalization through the callable when Firebase Auth is available.
- **Android user-block callable migration (Cycle 111)**: added Android block/unblock payload normalization, extended the shared callable client for `setCommunityUserBlock`, routed user block state changes through the callable when Firebase Auth is available, and preserved direct RTDB fallback only for compatibility cases.
- **Android follow callable migration (Cycle 110)**: added Android follow/unfollow payload normalization, extended the shared callable client for `setCreatorFollow`, routed creator follow state changes through the callable when Firebase Auth is available, and preserved direct RTDB fallback only for compatibility cases.
- **Android vote callable migration (Cycle 109)**: added Android vote payload normalization, extended the shared callable client for `recordCommunityVote`, routed vote submissions through the callable when Firebase Auth is available, and preserved direct RTDB fallback only for compatibility cases.
- **Android report callable migration (Cycle 108)**: added the Android Cloud Functions client dependency, a shared callable request/response adapter, limited-use App Check token selection for report submissions, callable report payload tests, and callable-first report submission with a compatibility fallback while deploy evidence is pending.
- **Wallpaper upload callable emulator coverage (Cycle 107)**: added RTDB-emulator-backed `finalizeCommunityWallpaperUpload` handler coverage for public metadata, owner index, quota, storage-path dedupe, and duplicate upload idempotency through the real Admin SDK backend.
- **Sound upload callable emulator coverage (Cycle 106)**: added RTDB-emulator-backed `finalizeCommunitySoundUpload` handler coverage for public metadata, owner index, quota, storage-path dedupe, and duplicate upload idempotency through the real Admin SDK backend.
- **User block callable emulator coverage (Cycle 105)**: added RTDB-emulator-backed `setCommunityUserBlock` handler coverage for private block rows, reverse-index rows, unblock removals, quota, dedupe, and no-op idempotency through the real Admin SDK backend.
- **Follow callable emulator coverage (Cycle 104)**: added RTDB-emulator-backed `setCreatorFollow` handler coverage for follow writes, unfollow removals, quota, dedupe, and no-op idempotency through the real Admin SDK backend.
- **Vote callable emulator coverage (Cycle 103)**: added RTDB-emulator-backed `recordCommunityVote` handler coverage for vote tally, nested and legacy voter markers, quota, dedupe, and repeat-vote idempotency through the real Admin SDK backend.
- **Report callable emulator coverage (Cycle 102)**: added RTDB-emulator-backed `submitCommunityReport` handler coverage for report, quota, dedupe, and duplicate report writes through the real Admin SDK backend.
- **Profile callable emulator coverage (Cycle 101)**: added `npm run test:functions-emulator` and an RTDB-emulator-backed profile handler test that verifies profile, quota, dedupe, and unchanged-profile idempotency writes through the real Admin SDK backend, then wired the script into the Firebase backend CI lane.
- **Creator profile callable handler (Cycle 100)**: implemented the `updateCreatorProfile` Functions handler with Auth/App Check enforcement, server-derived profile UID and timestamps, display-copy normalization, normalized-profile dedupe, quota checks, and focused unit coverage.
- **Community wallpaper upload callable handler (Cycle 99)**: implemented the `finalizeCommunityWallpaperUpload` Functions handler with Auth/App Check enforcement, server-allocated upload IDs, wallpaper metadata normalization, Storage path ownership checks, storage-path dedupe, public metadata and owner-index writes, and focused unit coverage.
- **Community sound upload callable handler (Cycle 98)**: implemented the `finalizeCommunitySoundUpload` Functions handler with Auth/App Check enforcement, server-allocated upload IDs, sound metadata normalization, Storage path ownership checks, storage-path dedupe, public metadata and owner-index writes, and focused unit coverage.
- **Community block callable handler (Cycle 97)**: implemented the `setCommunityUserBlock` Functions handler with Auth/App Check enforcement, block/unblock payload normalization, state-aware dedupe keys, private and reverse-index writes, and focused unit coverage.
- **Creator follow callable handler (Cycle 96)**: implemented the `setCreatorFollow` Functions handler with Auth/App Check enforcement, follow/unfollow payload normalization, state-aware dedupe keys, no-op idempotency, UTC quota reservation, and focused unit coverage.
- **Community vote callable handler (Cycle 95)**: implemented the `recordCommunityVote` Functions handler with Auth/App Check enforcement, vote-key normalization, existing-voter idempotency, UTC quota reservation, dedupe handling, and focused unit coverage.
- **Community report callable handler (Cycle 94)**: implemented the `submitCommunityReport` Functions handler core with Auth/App Check identity enforcement, server-derived reporter UID, HTTPS/source validation, UTC quota reservation, dedupe handling, and focused unit coverage.
- **Cloud Functions scaffold (Cycle 93)**: added a Node 20 TypeScript `functions/` project with App Check/Auth fail-closed callable exports, a manifest-synced callable contract mirror, a UTC quota decision engine, backend manifest coverage, and CI tests.
- **Hosted deletion page template gate (Cycle 92)**: added checked publishable copy and a validator for the hosted account deletion request page before the owner assigns a live HTTPS URL.
- **Callable contract manifest gate (Cycle 91)**: added a backend JSON manifest and validator for the community callable quota contract, including UTC quota-day boundary, App Check/Auth requirements, final write paths, and CI coverage.
- **Upload deletion execution receipt (Cycle 90)**: added a redacted receipt builder for owner/admin public-upload deletion evidence after clean account-deletion upload plans, covering Storage, metadata, owner-index, and tombstone completion.
- **Auth deletion execution receipt (Cycle 89)**: added a redacted receipt builder for owner-approved Firebase Auth deletion evidence, including UID/support validation, post-delete not-found verification, and private evidence hashing.
- **Account deletion web URL gate (Cycle 88)**: added a privacy-policy-backed hosted deletion URL manifest and validator that keeps the web request route in an explicit pending owner-publication state until a live HTTPS URL is linked from policy and support docs.
- **Account deletion upload handoff (Cycle 87)**: added a private upload deletion planner that consumes the Auth package, enumerates owned public sound/wallpaper uploads with valid Storage handles, and blocks rows needing backfill or manual review before owner/admin deletion workflow execution.
- **Account deletion Auth package (Cycle 86)**: added a private Firebase Auth deletion package builder that requires matching request-code lookup and backend completion evidence before exposing the full UID to owner-approved Auth deletion.
- **In-app local community cleanup (Cycle 85)**: Settings > Community identity now offers `Clear local` for the current device fallback identity, refreshes the redacted summary after clearing, and keeps backend/Auth/upload deletion in the support chain.
- **Account deletion cleanup sequence (Cycle 84)**: added a post-completion sequencing tool that requires a completed backend receipt before ordering requester local cleanup, operator Firebase Auth deletion, and public upload deletion handoff.
- **Account deletion web intake (Cycle 83)**: added a private hosted-form contract and validator that hashes requester contact/statement fields, requires deletion/retention/public-upload attestations, and emits a redacted intake receipt before operator lookup.
- **Account deletion completion receipt (Cycle 82)**: added a redacted receipt builder that validates applied REST receipts against private executor packages, rejects dry-run receipts, and keeps full UIDs, RTDB paths, database hosts, update payloads, and access tokens out of requester-facing artifacts.
- **Account deletion REST executor (Cycle 81)**: added a guarded RTDB REST executor with dry-run default, explicit request-code and plan-hash confirmations for apply mode, and unit coverage for PATCH and bearer-token handling.
- **Account deletion executor package (Cycle 80)**: added a private package builder that validates account deletion plan, review, and simulation receipts before emitting the RTDB null-update payload for a future trusted executor.
- **Account deletion apply simulator (Cycle 79)**: added an offline backend simulator that verifies reviewed deletion plans, applies null updates to an RTDB export copy, and emits hashed receipts without contacting Firebase.
- **Account deletion review gate (Cycle 78)**: added a backend review tool that cross-checks deletion request-code lookup output against dry-run RTDB null-update plans and emits redacted receipts before any future trusted apply step.
- **Deletion request code lookup (Cycle 77)**: added a backend lookup tool that maps shared `AURA-` deletion request codes to candidate UID evidence in RTDB exports, with unit coverage and backend CI change detection.
- **Community deletion request routing (Cycle 76)**: the Community identity dialog can now share a redacted deletion request draft, and support docs describe the private request/operator handling flow without exposing full Firebase UIDs.
- **Community identity request surface (Cycle 75)**: Settings now exposes the current community auth label, redacted identity suffix, and a deletion request code when a Firebase identity exists without creating a new identity just by opening the panel.
- **Account deletion dry-run planner (Cycle 74)**: added a backend tool and policy doc that plan RTDB marker deletion for vote markers, follows, creator profiles, block indexes, and community shares while retaining aggregate counts and moderation audit records.
- **Report/profile block actions (Cycle 73)**: community reports now carry optional uploader UID metadata, admin report cards can block reported community uploaders, and creator profile rows expose confirmed block actions that immediately remove matching creator rows.
- **Blocked creators review (Cycle 72)**: Settings now shows blocked community creators with reason/timestamp metadata and per-row unblock actions backed by `CommunityBlockRepository`.
- **Visible block creator actions (Cycle 71)**: community sound and wallpaper detail surfaces now expose confirmed block actions when uploader identity is available, write through `CommunityBlockRepository`, and remove matching uploader rows from the current UI state.
- **Community block-user filtering (Cycle 70)**: added Android block-list repository reads/writes, kept public browsing from creating an identity solely for filtering, and filtered community sound feeds, wallpaper feeds, and creator profile lists by private block state.
- **Public takedown copy (Cycle 69)**: community upload dialogs now disclose public listing behavior and rights-takedown outcomes, report dialogs explain the private rights-takedown route, and owner-delete confirmations describe public metadata/index removal plus private moderation record retention.
- **Community block-user policy (Cycle 68)**: reserved private user block lists and admin reverse indexes in RTDB rules, added emulator coverage, and extended the callable quota contract with `setCommunityUserBlock`.
- **Community deletion tombstones (Cycle 67)**: owner and admin upload deletes now write private deletion tombstones with owner-scoped Storage handles, RTDB rules coverage, and a retention policy for deleted upload evidence.
- **Legacy upload backfill planning (Cycle 66)**: added a dry-run RTDB backfill planner for legacy community uploads missing `storagePath` and owner indexes, with tests for URL parsing, update generation, and unsafe-row blocking.
- **Community Storage lifecycle policy (Cycle 65)**: added an offline orphan-report tool and unittest, documented the no-auto-delete policy for committed upload prefixes, and defined the two-report manual cleanup gate.
- **Community backend deploy evidence (Cycle 64)**: added a deterministic Firebase backend manifest, CI manifest check, and deploy/rollback runbook for Realtime Database and Cloud Storage rules changes.
- **Callable quota contract (Cycle 63)**: community quota policies now include callable function names, payload schemas, final write paths, protected ledger coverage, and limited-use App Check token decisions for reports, uploads, votes, follows, and profile edits; added the backend migration runbook.
- **Closed report review filters (Cycle 62)**: the admin community report queue now switches between Open, Hidden, Dismissed, and Restored status filters, including from the empty state, so closed moderation outcomes remain reviewable.
- **Admin upload delete actions (Cycle 61)**: custom-claim admins can delete qualifying rights-reported community uploads from the report queue; the flow records a `DELETE` takedown receipt, hides the content, deletes the Storage object, removes upload metadata/index rows, and marks the receipt succeeded or failed for retry evidence.
- **Rights takedown receipts (Cycle 60)**: hiding a rights report for a community sound or wallpaper now records a private admin takedown receipt with the current upload metadata path, Storage deletion handle, uploader UID, resolver UID, timestamp, and RTDB rules/emulator coverage that reject stale or mismatched handles.
- **Firebase rules CI gate (Cycle 59)**: the main verify workflow now detects Firebase rules/config/test/runbook changes, installs pinned npm tooling, and runs the combined RTDB + Storage emulator suite.
- **RTDB rules harness (Cycle 58)**: added Realtime Database emulator config and tests for community upload metadata, owner upload indexes, reports, report resolutions, quota/dedupe ledgers, and collection shares; aligned collection share rules to `shared_collections` with `createdByUid`; and made `database.rules.json` emulator/deploy-compatible.
- **Storage rules harness (Cycle 57)**: added tracked Firebase Storage rules, Firebase emulator config, a local npm rules-unit-testing harness, and Storage emulator tests for owner-only community upload writes/deletes, MIME/size ceilings, public reads, and unmanaged path denial.
- **Visible community owner deletes (Cycle 56)**: owner-owned community sound and wallpaper detail surfaces now show delete actions only when Firebase metadata proves the signed-in owner and a `storagePath` deletion handle; confirmations call the existing blob and metadata delete paths.
- **Community upload deletion handles (Cycle 55)**: new community sound and wallpaper uploads now store canonical Storage paths, write private owner indexes, and expose repository owner-delete methods that remove Storage blobs plus public metadata/index rows for new uploads.
- **Community quota policy (Cycle 54)**: added typed quota/rate-limit rows for reports, sound uploads, wallpaper uploads, votes, follows, and profile edits, reserved admin-only RTDB quota/dedupe ledgers, and documented the App-Checked callable migration path.
- **Firebase App Check client rollout (Cycle 53)**: debug builds now install the Firebase App Check debug provider, release builds install the Play Integrity provider before Firebase-backed community startup work, and the rollout runbook covers debug tokens, side-loaded distribution settings, metrics burn-in, and enforcement gates.
- **Admin report review (Cycle 52)**: custom-claim admins can open Settings > Community reports, review open reports, hide reported content through the global moderation list, dismiss reports, or restore hidden content with resolution metadata.
- **Community report queue intake (Cycle 51)**: sound and wallpaper detail screens now submit private reports with rights/source-removed/safety/spam/other reasons, source/license/uploader context, RTDB report and resolution rules, and admin resolution metadata.
- **Community upload rights metadata (Cycle 50)**: community sound and wallpaper uploads now require rights attestation, selected CC0/CC BY/CC BY-NC metadata, optional HTTPS source URLs, RTDB rule validation, community sound license gates, and wallpaper license detail display.
- **Sound license capability gates (Cycle 49)**: sounds now derive action capabilities from source/license/provenance metadata; YouTube apply/download requires confirmation, SoundCloud is link-only until reviewed, missing remote licenses disable live-source actions, saved sound favorites preserve license metadata, and sound shares include source/uploader/license provenance.
- **Provider removal reconciliation (Cycle 48)**: explicit 404/410/gone/removed/deleted provider failures now mark saved wallpaper/sound favorites and matching download-history rows as source-unavailable during apply/download paths.
- **Pexels enhancement guardrails (Cycle 47)**: Discover and video-wallpaper discovery now treat Pexels as an enhancement source; Pexels-only batches are dropped, disabled-Pexels Discover still returns Wallhaven/Pixabay fallback inventory, and Pexels photo rows keep creator/source-page context.
- **Saved-source availability states (Cycle 46)**: favorites and download history now persist a source-availability state; marked items show "Source unavailable" in saved surfaces and detail screens, hide live-source affordances, and keep local saved wallpaper paths usable.
- **Generated wallpaper source switch (Cycle 45)**: Settings now has a default-on generated-wallpapers source switch; disabled mode hides generation entry points, blocks Stability requests before prompt or key validation, and keeps saved generated local wallpapers visible.
- **Pixabay video request-cache and backoff (Cycle 44)**: Pixabay video metadata now uses an app-private 24-hour fresh-cache path before API calls, persists 429 backoff from `Retry-After` or `X-RateLimit-Reset`, and falls back to stale cached video rows during active backoff.
- **Pixabay photo request-cache and backoff (Cycle 43)**: Pixabay photo results now use a 24-hour fresh-cache path before API calls and 429 responses set an in-session backoff from `Retry-After` or `X-RateLimit-Reset`; video metadata policy handling followed in Cycle 44.
- **Wallhaven source switch (Cycle 42)**: Settings now has a default-on Wallhaven source switch; disabled mode hides Wallhaven browsing and color/random/similar actions, removes Wallhaven from rotation pickers, skips Wallhaven API calls before key reads/cache fallback, and records disabled diagnostics separately from outages.
- **Bing Daily source switch (Cycle 41)**: Settings now has a default-on Bing Daily source switch; disabled mode skips daily-image API calls before cache fallback or Retrofit use, hides Bing from rotation pickers, and records disabled diagnostics separately from outages.
- **Community source switch (Cycle 40)**: Settings now has a default-on Community source switch; disabled mode skips startup identity warm-up, hides community tabs/uploads/votes/creator profile entry points, blocks feed/upload/follow Firebase calls, and records disabled diagnostics separately from Firebase outages.
- **Pexels and Pixabay source switches (Cycle 39)**: Settings now has default-on Pexels and Pixabay source switches; disabled mode hides their wallpaper tabs, skips Discover/search/style-biased/video API calls before bundled keys are read, removes disabled Pixabay from rotation pickers, and records disabled source diagnostics separately from outages.
- **Reddit source switch (Cycle 38)**: Settings now has a default-on Reddit feature switch; disabled mode hides Reddit wallpaper browsing, skips daily picks, background rotations, repository calls, and video wallpaper discovery, and records disabled source diagnostics separately from outages.
- **YouTube legal-mode switch (Cycle 37)**: Settings now has a default-on YouTube feature switch; disabled mode hides YouTube sound browsing, falls back to bundled sounds, skips YouTube video wallpaper discovery, blocks stream resolution before cache/downloader use, and records disabled source diagnostics separately from outages.
- **Provider runtime controls (Cycle 36)**: added a checked runtime-control matrix for every content source, documented current disabled-provider behavior, and identified YouTube as the next legal-mode/offline-risk switch.
- **Generated notice metadata parity (Cycle 35)**: `tools/dependency_notice_lock.py` now has a `check-metadata` mode, and PR/main plus release workflows fail when raw Google OSS metadata rows no longer match the reviewed dependency notice lockfile.
- **Generated notice search and review markers (Cycle 34)**: the in-app generated dependency notice viewer now supports filtering by dependency name or license label and highlights generated rows that map to curated high-risk dependency review surfaces.
- **In-app generated dependency notices (Cycle 33)**: Settings > Open source licenses now reads generated Google OSS raw resources directly, lists generated dependency notices in-app, and opens full notice text without adding the stock Play services OSS licenses runtime dependency.
- **Raw Google OSS input retention (Cycle 32)**: documented that `GOOGLE-OSS-RAW-INPUTS.zip` stays attached to every tagged public release, clarified release/dry-run docs, and kept the bundle validator enforcing the archive in release files, checksums, and notes.
- **Dependency license policy gate (Cycle 31)**: added `docs/legal/dependency-license-policy.json` and `tools/dependency_license_policy.py`, then wired PR/main verification and release builds to fail unknown, disallowed, or unreviewed curated license IDs before publishing release artifacts.
- **FFmpeg source-correspondence evidence (Cycle 30)**: native compliance now extracts embedded FFmpeg 7.1.1 configure lines and license-mode flags from the resolved youtubedl-android FFmpeg payload, locks those facts for drift review, and adds a source-correspondence document as the release-owner checklist for remaining Termux source/build-log evidence.
- **Generated notice access in Settings (Cycle 29)**: Settings > Open source licenses now starts with release notice cards for `THIRD-PARTY-NOTICES.md`, `GOOGLE-OSS-RAW-INPUTS.zip`, and `NATIVE-COMPLIANCE.md`, while keeping manual library rows and content-source disclosures separate.
- **Raw release notice input archive (Cycle 28)**: release builds now create `GOOGLE-OSS-RAW-INPUTS.zip` with generated `dependencies.json`, `third_party_license_metadata`, `third_party_licenses`, and a manifest, then include the archive in checksums, release notes, workflow artifacts, tagged release assets, and bundle validation.
- **Release artifact dry-run validation (Cycle 27)**: added `tools/release_artifact_bundle_check.py` and a release dry-run runbook so manual release workflow runs and tag releases fail when the final APK/notices/native/checksum/release-note bundle is incomplete or internally inconsistent.
- **Curated dependency overlay gate (Cycle 26)**: added `docs/legal/dependency-notice-overrides.json` and `tools/dependency_overlay_check.py` so PR/main verification and release builds require reviewed source URLs, license IDs, usage notes, and release-review notes for high-risk dependencies and native payloads.
- **Native compliance drift gate (Cycle 25)**: `tools/native_compliance_inventory.py` now writes/checks `docs/legal/native-compliance.lock.json`, and PR/main verification plus release builds fail when native/copyleft artifact hashes or extracted payload facts drift without review.
- **Dependency notice drift gate (Cycle 24)**: added `tools/dependency_notice_lock.py` and `docs/legal/dependency-notices.lock.json` so PR/main verification and release builds fail when generated release dependency notices drift without review.
- **Native compliance packet (Cycle 23)**: release builds now generate `NATIVE-COMPLIANCE.md`, include it in `SHA256SUMS.txt`, and upload/attach it beside tagged APK releases. Added `tools/native_compliance_inventory.py` and committed `docs/legal/native-compliance.md` with youtubedl-android, yt-dlp/Python, QuickJS, FFmpeg, and NewPipeExtractor payload evidence.
- **Release third-party notices (Cycle 22)**: release builds now generate Google OSS license outputs, convert them to `THIRD-PARTY-NOTICES.md`, include the notices in `SHA256SUMS.txt`, and upload/attach the notices beside tagged APK releases. Added `tools/google_oss_to_markdown.py` and documented the local notice-generation path.
- **Provider disclosure matrix (Cycle 17 partial)**: Settings > Open source licenses now gets content-source disclosures from a central `ProviderDisclosure` model covering every `ContentSource`, including dormant legacy sources, local media, community uploads, bundled Aura Picks, and AI-generated content. Added `docs/legal/provider-policy.md`, expanded visible runtime/native dependency notice rows, and added a unit test that fails when new content sources lack policy coverage.
- **Baseline Profile + macrobenchmark harness (L-8/U-13 / Cycle 2 P1 partial)**: added a `:baselineprofile` producer module, `ProfileInstaller`, a shell-profileable manifest entry, startup and grid-scroll Macrobenchmark tests, manual self-hosted physical-device CI artifact upload, and the runbook for generating/attaching Baseline Profile and frame-timing evidence. Physical-device generation is pending because no adb target is attached locally.
- **Developer verification + Izzy prep (NX-8 / Cycle 2 P1)**: release notes now include Android developer verification status for `com.freevibe`, and new distribution docs capture the owner-only ADC/PDC package registration path, IzzyOnDroid submission checklist, F-Droid blocker state, and branch-protection owner action for requiring `verify`.
- **Supply-chain CI follow-up (NX-8/NX-12 / Cycle 2 P1)**: OpenSSF Scorecard now runs as SARIF-only with job-scoped code-scanning upload permissions, and Gradle dependency verification metadata includes the clean-runner JUnit BOM module hashes and Linux `aapt2` artifact exposed by CI.
- **Crash/ANR diagnostics (NX-8 / Cycle 2 P1)**: Settings now exposes a local-only crash diagnostics bundle with last crash timestamp, manual Copy/Share actions, app/Android/ABI/source context, reproduction fields, and sanitized `crash.log` tail. Added a crash report issue template, support docs, sanitizer/parser tests, and the missing Windows `aapt2` dependency-verification checksums uncovered by the focused test run.
- **Supply-chain verification (NX-8/NX-12 / Cycle 2 P1)**: release workflow now grants attestation permissions and uses `actions/attest@v4` against `SHA256SUMS.txt`, release notes include the artifact attestation URL, pull requests run Dependency Review, OpenSSF Scorecard runs on main/schedule/manual triggers with SARIF upload, `gradle/verification-metadata.xml` records resolved dependency checksums, and `docs/distribution/supply-chain.md` documents release verification and deferred SBOM scope.
- **Distribution channel strategy (NX-8 / Cycle 2 P0)**: new `docs/distribution/channel-strategy.md` records the full-vs-foss decision. Aura stays full-only for GitHub Releases/Obtainium and treats IzzyOnDroid as the realistic near-term app-store target; F-Droid mainline is blocked until Firebase, the Google Services plugin, and Play Services ML Kit are isolated behind a real FOSS flavor or removed. New `tools/fdroid_preflight.py` provides a no-build check that reports the current blocker state.
- **Release integrity (NX-8 / Cycle 2 P0)**: `.github/workflows/release.yml` now builds signed `assembleRelease` artifacts instead of debug APKs, restores signing material from GitHub secrets, rejects debuggable APKs, runs `apksigner verify --print-certs`, and publishes `SHA256SUMS.txt` plus release notes with versionCode/versionName and signing certificate SHA-256. New distribution docs cover required secrets, local release verification, and Obtainium checksum checks.
- **Unit-test harness repair**: stale JVM test fixtures now construct `SelectedContentHolder` with mocked SharedPreferences + Moshi, wire the Smart Crop detector dependency into crop ViewModel tests, stub NX-6 rotation-trigger preference flows, and use a pure `SmartCropCalculator.SubjectBounds` overload so local tests do not depend on stubbed Android `RectF` constructors.
- **Android 17 EyeDropper API (NX-10)**: new "Pick colour" FAB on the wallpaper Discover tab opens the system EyeDropper overlay on Android 17+ devices. The picked colour seeds a Wallhaven `colors=` search. Raw-string Intent integration is compatible with compileSdk 35 today and resolves to a direct API call once the toolchain bumps. FAB auto-hides on builds where the system EyeDropper app isn't installed (un-updated GSI).
- **Photo Picker 9:16 portrait grid (NX-11)**: wallpaper community upload, collection QR import, and parallax-from-photo gallery picker now request the Android 17 `PhotoPickerUiCustomizationParams` 9:16 portrait aspect ratio via a drop-in `AuraPickVisualMedia` subclass. Reflection ships the runtime behaviour at compileSdk 35; becomes a straight-line API call once the toolchain bumps. Android 16 and below pass through transparently to the existing 1:1 grid.
- **Smart Crop video variant (NX-3)**: TopAppBar "Smart" action on the video crop screen extracts the loop-start frame, runs the same subject segmentation wallpaper crop uses, and pans the video so the subject lands at the viewport centre. Keeps the user's chosen zoom (different from the wallpaper variant, which auto-zooms). Toasts a "drag to position" fallback when segmentation can't find a subject.
- **Smart Crop (NX-3)**: new "Smart Crop" chip on the wallpaper crop screen runs ML Kit Subject Segmentation against the loaded bitmap, then centres the detected subject in the 9:16 viewport at ~75 % coverage with a fill-viewport floor. Falls back to "Couldn't detect a subject, drag to position manually" when segmentation returns no foreground subject. Seven unit tests cover the pure-geometry helper.
- **Editor unsaved-changes guard (NX-13)**: backing out of the wallpaper editor with non-default filters or the sound editor with active trim / fade settings now prompts a "Discard edits?" confirmation instead of silently throwing away the work. Discard resets state and exits; Keep editing dismisses.
- **Contributor docs (U-12)**: new `CONTRIBUTING.md` covers the charter (no ads, no tracking, AMOLED-first, free by default), build steps, code style, commit conventions, and test guidance. New `ARCHITECTURE.md` describes the layered model, package map, key abstractions, process-death + live-wallpaper engine discipline, and design system rules.
- **Rotation triggers (NX-6)**: opt-in per-unlock and screen-off pre-stage rotation via a new `RotationTriggerService` foreground service. Two Settings toggles ("Change on every unlock" + "Pre-stage on screen off") gate the service lifecycle; users see a low-priority notification only when at least one trigger is on. Each fire enqueues a one-shot expedited `AutoWallpaperWorker` that respects the existing rotation source / target / constraint prefs.
- **Tasker hook (L-2)**: new `com.freevibe.action.ROTATE_NOW` + `com.freevibe.action.SHUFFLE_NOW` exported broadcast actions. Tasker / MacroDroid / adb-shell scripts can wire Aura into calendar events, geofences, Bluetooth-connected, etc. with a one-line Send Intent.
- **Lockscreen widget (NX-2)**: widget category bumped from `home_screen` to `home_screen|keyguard` so Android 16 QPR2+ users can place the existing widget on the lockscreen surface without code changes. Older Android versions silently ignore the keyguard bit.
- **Back-press cancellation (NX-13)**: pressing back during a Stability AI generation now cancels the in-flight job and saves the user's API credit budget. Video crop guards against accidental back-out mid-FFmpeg with a "Cropping in progress" toast.
- **Process-death selection survival (NX-4)**: `SelectedContentHolder` now persists the single selected wallpaper + selected sound to a SharedPreferences JSON snapshot on every selection, so detail screens are no longer blank after process death. Pager list is intentionally still in-memory only.
- **CI verification (NX-12)**: new `.github/workflows/verify.yml` runs `assembleDebug` + `testDebugUnitTest` + `lintDebug` on every push to main and every PR. Uploads test + lint reports as artifacts on failure.
- **Fastlane refresh (NX-8 partial)**: fastlane metadata bumped from stale FreeVibe naming to Aura with current feature set; `changelogs/111.txt` lands v6.31.0 release notes; new `obtainium.json` at repo root lets Obtainium users track Aura via the GitHub Releases feed.

## v6.31.1
- **Fix: Sounds/search crash on Android < 13 (issue #2)**: enabled core library desugaring (`desugar_jdk_libs:2.1.5`). NewPipeExtractor's `Utils.encodeUrlUtf8` calls `URLEncoder.encode(String, Charset)`, an API 33 method, on every YouTube search, which threw `NoSuchMethodError` and crashed the app the moment the Sounds tab loaded on Android 8 to 12. Desugaring backports the method down to the minSdk 26 floor.

## v6.31.0
- **Shareable collections**: wallpaper collections now publish Firebase-backed Aura links, include those links in the system share sheet, and can display scannable QR codes.
- **Collection import**: Collections now has an import action for pasted Aura links, shared JSON files, and QR images, with imported media remaining URL-backed until opened or applied.
- **Deep-link support**: `aura://collection/import/{token}` and shared JSON intents route directly into the Collections import flow.

## v6.30.0
- **Creator profiles**: Settings now links to a creator profile dashboard with current identity, upload count, total votes, saved favorites count, followed creators, followed uploads, and top creators leaderboard.
- **Follow creators**: creator follows persist through Firebase RTDB and the profile screen surfaces new uploads from followed creators.
- **OAuth guardrail**: Google sign-in remains disabled until the Firebase config includes an OAuth client; anonymous Firebase identity continues to back community uploads.

## v6.29.0
- **Community wallpaper uploads**: Wallpapers now includes a Community source where users can pick gallery images, crop them automatically to the phone aspect ratio, and upload compressed JPEGs under 4 MB to Firebase Storage.
- **Wallpaper upload metadata**: community uploads require name, category, and tags, then store Palette-derived colors, dimensions, uploader label, and Firebase RTDB metadata for discovery.
- **Wallpaper community moderation**: community wallpapers use the existing vote/hide controls and hide negative-score uploads from the feed.

## v6.28.0
- **Community sound uploads completed**: Sounds > Community can now record from the microphone or pick an audio file, then require name, category, and searchable tags before upload.
- **Community Picks**: top-voted community sounds surface in a dedicated section, while community results are sorted by vote count and hidden once the user hides them.
- **Moderation polish**: negative-score community uploads are filtered out of the feed, and sound cards expose upvote/hide actions for uploaded content.

## v6.27.0
- **Video battery dashboard**: Settings > Video Wallpapers now shows live device battery, wallpaper-service heartbeat, effective FPS, media type, presentation mode, and estimated impact.
- **Auto battery saver**: Video/GIF live wallpapers can automatically cap playback at 15 FPS when the device drops below 15% battery and is not charging.
- **Debug FPS overlay**: Canvas-rendered motion wallpapers can show a compact FPS readout for development and frame-pacing checks.

## v6.26.0
- **Touch-reactive live wallpaper effects**: Weather live wallpapers now support transient touch ripples and spark bursts, rendered as bounded Canvas overlays.
- **Settings control**: Settings > Smart Features adds Touch effects with Off, Subtle ripples, and Ripples + sparkles modes.
- **Guardrails**: touch bursts are capped and expire quickly so inactive wallpapers do not keep extra work alive.

## v6.25.0
- **Video timeline thumbnails**: Loop & Crop now renders a bounded strip of sampled video frames beneath the loop scrubber, with graceful fallback to the plain slider when extraction is unavailable.
- **Frame sampling guardrails**: thumbnail positions are evenly spread across the clip and capped to six frames to avoid expensive work on long videos.
- **Phase 5.2 completion**: roadmap now marks the video loop editor complete: thumbnails, loop range selection, loop preview, and FFmpeg trim/crop export are all implemented.

## v6.24.0
- **Video loop trim editor**: the crop editor is now a Loop & Crop flow with start/end range controls and a preview that loops only the selected segment.
- **Trimmed video export**: FFmpeg crop output now includes the selected `-ss`/`-t` range, so applied live wallpapers skip intros/outros instead of always exporting the full clip.
- **Loop helper coverage**: added focused tests for loop-range coercion and FFmpeg trim argument formatting.

## v6.23.0
- **Video wallpaper presentation controls**: online video apply now offers Fill and Fit before setup. Fill keeps the premium full-screen crop behavior, while Fit preserves the complete frame with letterboxing.
- **Runtime scale-mode support**: `VideoWallpaperService` now reads the selected scale mode for both MediaPlayer videos and canvas-rendered GIF wallpapers.
- **Roadmap closure**: Phase 5.1 fit/fill/crop controls are now represented in the apply flow; remaining video work is the deeper loop trim/timeline editor.

## v6.22.0
- **Local video/GIF wallpapers**: Video Wallpapers and Settings now open a single system picker for local `video/*` clips and animated GIFs, then copy the selection into Aura-managed storage for live wallpaper setup.
- **Animated GIF live wallpaper playback**: `VideoWallpaperService` now detects `.gif` selections and renders them through a bounded canvas loop while keeping the existing MediaPlayer path for videos.
- **Import UX cleanup**: removed the dead "GIF not supported" Settings entry, updated gallery actions and fallback toasts to use motion-wallpaper copy, and expanded storage tests for GIF/MOV/MKV extension handling.

## v6.21.0
- **YouTube-only sound feed**: Sounds browsing and in-tab search now use YouTube results only. Audius is removed from the active Sounds experience and user-facing source copy; legacy Freesound attribution remains only for older saved content.
- **Intent-specific YouTube discovery**: default sound searches now seed from `Ringtones`, `Notifications`, and `Alarms`, then add one precise sound-effect query per tab. Duration filters clamp notifications to very short clips, keep alarms short and direct, and avoid long ringtone compilations.

## v6.20.0
- **Wallpaper detail overlay placement**: the compact wallpaper apply card now sits lower on devices with three-button navigation, using the previously empty bottom inset so more of the wallpaper remains visible above the controls.

## v6.19.0
- **Wallpaper detail visibility**: opening a wallpaper detail now keeps the image visible by default with a compact bottom action card instead of the full metadata/apply panel covering the wallpaper. Dense metadata, palette, tags, and extended actions remain available from Details, with a clear Show image action to collapse the panel again.

## v6.18.0
- **Sound source cleanup**: Sounds browsing and search now aggregate only Freesound, Audius, and YouTube, removing Aura Picks/bundled results, ccMixter, SoundCloud, and the old Openverse fallback from the user-facing sound feed.
- **YouTube readiness**: Opening or clearing the YouTube sounds tab now loads a default YouTube query automatically, and YouTube play buttons show a loading spinner plus clearer copy while the stream resolves or buffers before playback starts.

## v6.17.0
- **Secondary-flow premium polish**: refined the post-browse UX for sound detail, contact assignment, wallpaper preview, video preview, wallpaper edit/crop, and sound trim/edit flows so recovery, permission, loading, empty, and action states now match the v6.16 design system instead of falling back to ad hoc centered spinners and copy.
- **First-run finish**: tightened onboarding status labels, feature badges, page indicators, and navigation buttons to the same rectangular 4-12dp shape language, and simplified the first welcome page so the primary CTA is not crowded by a partially visible feature card.
- **Contact ringtone assignment**: replaced plain permission prompts and empty contact views with shared `AuraStateCard` recovery affordances, upgraded contact search to the shared compact search field, switched circular initials to rectangular avatars, and added per-contact applying feedback while assignments run.
- **Sound detail quality**: upgraded the waveform play control, permission warning, secondary action row, disabled share handling, similar-sound skeleton loading, and empty-similar state for clearer hierarchy, stronger touch targets, and more trustworthy feedback.
- **Editor and preview consistency**: brought wallpaper editor/crop and sound editor unavailable/loading/first-run states onto the shared state-card pattern, tightened chip/button radii to the 4-12dp system, clarified audio editor microcopy, and normalized preview action controls.

## v6.16.0
- **Premium UX polish pass**: tightened Aura's Compose design system around neutral AMOLED surfaces, brass/mist/coral accents, rectangular 4-12dp radii, zero letter spacing, calmer elevation, and no pill-shaped status backdrops.
- **Navigation and component consistency**: removed decorative gradient orbs from the app root, replaced Material pill indicators/badges with quieter rectangular count badges, normalized `GlassCard`, `HighlightPill`, search dropdowns, bottom navigation, cards, settings rows, sheets, preview surfaces, and diagnostic metrics.
- **States and feedback**: added a shared `AuraStateCard` pattern and applied it to wallpapers, sounds, video wallpapers, downloads, favorites, collections, wallpaper history, and loading/error/empty states so recovery copy, actions, icons, and spacing feel consistent.
- **Workflow clarity**: clarified the wallpaper generation entry point, improved sound/video retry and gallery fallback affordances, improved API-key visibility accessibility copy, and made empty states explain the next useful action instead of stopping at "nothing here."
- **Verification**: `assembleDebug`, `testDebugUnitTest`, and `lintDebug` are green. USB install was not performed because the connected phone already has `com.freevibe` installed with a different signing key; uninstalling it would remove or disturb the user's installed app.

## v6.15.0
- **Deep audit pass**: eleven real bugs found in the v6.13 to v6.14 deltas (AI wallpaper, Phase 6.2 dark/light auto-switch, Phase 6.4 adaptive tint, Phase 2.5 seasonal/Pexels). All fixes ship with unit-test regression nets.
- **Data integrity (P0)**: `WeatherUpdateWorker` was storing latitude/longitude with `putLong(value.toLong())`, silently truncating fractional degrees. A user at 39.7392° was stored as `39`, a user near the equator at 0.5° was stored as `0`. The reader then used the `tintLat != 0.0 && tintLon != 0.0` sentinel to gate adaptive tinting, so anyone within 1° of Null Island had tinting disabled entirely. Switched to `putFloat` (~7 sig figs, sub-meter precision) plus a `location_present` boolean sentinel. Reader falls back to the legacy Long keys for a single update cycle so existing installs don't lose tinting between upgrade and the next 30-min worker tick.
- **Correctness (P1)**: `SolarCalculator.sunTimes` default UTC-offset arg used `TimeZone.getDefault().rawOffset` which ignores DST. Every region observing daylight saving had sunrise/sunset shifted by an hour for ~half the year, which the adaptive-tint phase math depends on. Switched to `getOffset(System.currentTimeMillis())`.
- **Battery + correctness (P1)**: `SystemThemeListener` (Phase 6.2 new code) ran a 500 ms `while (true)` polling loop that (a) never stopped when the user disabled auto-switch, (b) trapped the outer flow-collector so further preference emissions couldn't propagate, and (c) woke the CPU twice a second forever. Replaced with `ComponentCallbacks.onConfigurationChanged`, an actual event, delivered even while the app is fully backgrounded.
- **Reliability (P1)**: `SystemThemeListener.applyStoredWallpaper` called `WallpaperApplier.applyFromUrl`, which only speaks HTTP, `OkHttp.Request.Builder().url(...)` throws `IllegalArgumentException` for `file://` or `content://` schemes. Users whose last applied wallpaper was AI-generated (`file:/data/.../foo.png`) silently lost auto-switch. New `WallpaperApplier.applyByLocator` dispatches on scheme: http(s) → existing OkHttp path, file/content/absolute-path → bounded two-pass `BitmapFactory` decode with the same 64 MB ceiling and `inSampleSize` sampling.
- **Storage leak (P1)**: `AiWallpaperRepository.pruneOldFiles` was defined but never called, the 50-image cap was a promise, not an enforcement. Now invoked after every successful generation. Also sweeps stale `.tmp` files left by interrupted writes.
- **Thread safety + responsiveness (P1)**: `AiWallpaperViewModel.applyWallpaper` decoded the full-resolution PNG via `BitmapFactory.decodeFile` on the Main coroutine context (a 3 to 4 MB PNG → ~10 MB bitmap synchronously on the UI thread). Re-routed through `applyByLocator` so the disk read + decode + sampling all happen on `Dispatchers.IO`.
- **Structured concurrency (P2)**: `AiWallpaperRepository.generate` wrapped the body in `runCatching` which captures `CancellationException`. A back-navigation mid-generation was surfaced as a generic error message instead of a clean coroutine teardown. Switched to explicit `try`/`catch` with cancellation rethrow.
- **Performance (P2)**: `WeatherWallpaperService.draw` allocated a new `ColorMatrix` + `Paint` every frame at 30 FPS whenever adaptive tint was enabled (~30 allocations/sec under steady-state). Cached the `Paint` by 5-minute time bucket; only rebuilds when the bucket changes. Also short-circuits to the no-tint draw path during the neutral-midday window.
- **UX (P2)**: Settings dark/light mode wallpaper slot opened an `AlertDialog` only when wallpaper history was non-empty, a fresh install / cleared history made the slot affordance a dead click. Now opens regardless and shows a "No wallpapers applied yet" explanatory empty state with guidance.
- **UX (P3)**: Settings VFX picker confirm button was labeled "Cancel" even though each radio click already committed synchronously. Relabeled to "Close". Mirrored to the dark/light slot picker.
- **Error messages (P2)**: `AiWallpaperRepository` now maps Stability AI HTTP codes (401/402/403/422/429/5xx) to actionable user copy ("API key invalid", "Out of credits", "Content policy", "Rate limited") instead of "Generation failed (HTTP 429): {raw JSON}".
- **Maintenance**: Hoisted the per-call `\\s+` regex in `AiWallpaperRepository` to a file-level constant. Restored DRY between WallpaperApplier's HTTP and local decode paths via shared `computeSampleSize`.
- **Tests**: 30 new unit tests across `SolarCalculatorTest` (10, DST regression, polar day/night clamps, equinox day length, golden-hour tint band, intensity scaling), `AiWallpaperRepositoryFriendlyErrorTest` (10, per-status-code copy, body-append rules), `WallpaperLocatorSchemeTest` (10, http/file/content/path/unknown classification, case-insensitivity, three-part split with URLs containing pipes). Fixed pre-existing `SettingsViewModelTest` fixture gap (missing mocks for `adaptiveTintIntensity`, `darkModeWallpaperId`, `lightModeWallpaperId`, `stabilityAiKey` added in v6.13/6.14). 248/248 unit tests green.

## v6.14.0
- **AI Wallpaper Generation (Phase 3.1)**: New dedicated screen accessible via the "AI" chip in the Wallpapers header row. Enter a text prompt, pick a style (Photographic, Anime, Digital Art, Cinematic, Fantasy, Neon, Pixel Art, or None), and generate a 9:16 PNG via the Stability AI API. The result can be set as Home screen, Lock screen, or Both, and saved to Favorites. API key is entered in-screen (animated field, password-masked) and persisted in DataStore. Generated images are stored in `filesDir/ai_wallpapers/` with automatic pruning to the 50 most recent.
- **ContentSource.AI_GENERATED**: New enum value in `ContentSource`; `sourceDisplayName()` updated to return "AI Generated".
- **Version fix**: `build.gradle.kts` was still at 6.12.0/versionCode 92 despite the 6.13.0 commit. Bumped directly to 6.14.0/versionCode 94 since Phase 3.1 lands here.
- **ROADMAP cleanup**: Marked Phase 2.4 "Change your style" Settings entry and Phase 5.3 VFX Particle Overlays as done, both were already implemented in prior sessions but left unchecked.

## v6.13.0
- **Seasonal content**: `SeasonalContentManager` provides date-driven themes, Holiday (Dec), Halloween (Oct 15 to 31), New Year (Jan 1 to 3), Valentine (Feb 10 to 14), Summer (Jun 21 to Sep 1). Returns null off-season; fully injectable singleton.
- **Sounds tab seasonal carousel**: When a seasonal theme is active, a `SoundCollectionSpec` with the seasonal query and amber-gold `SEASONAL` tone is prepended to the sound collection carousel on all three tone tabs (Ringtones, Notifications, Alarms).
- **Wallpapers Discover seasonal banner**: A `SeasonalBannerCard` full-line item appears in the staggered grid between the daily pick hero and the curated collection shortcuts. Tapping it searches for the seasonal wallpaper query.
- **Style-personalized Discover feed**: `WallpaperRepository.getDiscover()` now accepts `userStyles` from the user's onboarding preferences. When styles are non-empty, an additional style-biased Wallhaven search runs alongside the toplist, widening the feed toward the user's aesthetic preferences.
- **ROADMAP reconciliation**: Marked 1.2 (Freesound v2), 1.3 (SoundCloud CC), 1.4 (Drop IA), 2.3 (QuickApplySheet), 2.6 (Sound Detail redesign) as done, all were previously implemented but left unchecked.
- **Tests**: 19 new unit tests in `SeasonalContentManagerTest` covering all season windows, boundary dates, and off-season null returns. Existing ViewModel tests updated for new constructor params.

## v6.12.0
- Round 20 audit, Wallhaven SafeSearch toggles, auto-wallpaper rotation constraints, in-session source diagnostics, NewPipe stream-leak re-verify
- **Privacy / control**: Settings → API Keys now exposes the long-orphaned `showNsfwContent` toggle as a real UI control, plus a new `showSketchyContent` toggle for Wallhaven's intermediate sketchy tier. Without an API key both opt-ins coerce back to SFW-only, Wallhaven would otherwise reject the request and leave the user with an empty grid. `computeWallhavenPurity` extracted as a pure helper with full 8-combo unit coverage
- **Battery / data hygiene**: Auto-wallpaper rotation gains three opt-in execution constraints, Charging only, Wi-Fi only (sets `NetworkType.UNMETERED`), and Device idle only. ViewModel re-schedules the WorkManager job on every toggle change so the running worker picks up new constraints without waiting for the next interval boundary. `buildAutoWallpaperConstraints` extracted as a pure helper for unit testing
- **Observability**: New `SourceMetrics` singleton tracks per-source request count, success ratio, last error, and rolling p50/p95 latency for the current session. Settings → Diagnostics surfaces a snapshot dialog with a Reset button. Initial hooks land in `WallpaperRepository.getWallhaven` and `FreesoundV2Repository.search`; pattern is documented for follow-up coverage of the remaining content sources. CancellationException intentionally excluded from failure stats (it's structured-concurrency teardown, not a source failure)
- **Maintenance**: NewPipe Extractor v0.24.8 stream lifecycle re-verified clean (no `InputStream` / `BufferedReader` without `.use { }`). Version pinned with a documenting comment in `build.gradle.kts` so future bumps trigger a re-audit
- **Tests**: 19 new unit tests (5 `WallhavenPurityTest`, 5 `AutoWallpaperConstraintsTest`, 9 `SourceMetricsTest`); 186/186 total green

## v6.11.0
- Round 19 audit, Freesound rate-limit resilience, smarter Material You accent fallback, cancellation rethrow sweep
- **Reliability**: New `RateLimitInterceptor` wraps the OkHttp client and bounds-retries Freesound v2 API on HTTP 429. Honors `Retry-After` (capped at 30 s ceiling so a pathological response can't stall the app), max 2 retries, 1.5 s default fallback when the header is missing or negative. Scoped to `freesound.org` only, Wallhaven / Reddit / Pexels / Pixabay / SoundCloud pass through unchanged. Previously a routine search past Freesound's 60 req/min limit would silently blank the Sounds tab
- **Theming**: `ColorExtractor` now exposes `bestAccentColor`, a saturation/lightness-gated fallback ladder (dominant → vibrantDark → vibrant → vibrantLight → mutedDark → muted → mutedLight → dominant). Cartoon, monochrome, or near-greyscale wallpapers no longer hand the widget a dim grey "accent" via `Palette.getDominantColor`. The widget reads the new `tint_accent` SP key with a graceful fallback to legacy `tint_vibrant_light` for palettes cached before the upgrade
- **Structured concurrency**: 5 catch sites now rethrow `CancellationException`, `WallpaperHistoryManager.record` (widget palette write + widget refresh), `WallpapersViewModel.loadRandom`, `VideoWallpapersViewModel.applyVideoWallpaper` yt-dlp branch, `AudioTrimmer.applyFadeViaFfmpeg`. Cancellation now tears down cleanly instead of being surfaced as a generic state error or a swallowed log line
- **Tests**: 16 new unit tests (7 for `RateLimitInterceptor`, 9 for `ColorAccentSelector`); 167/167 total green

## v6.10.0
- Round 18 audit, finalized writes, widget intent safety, editor download caps, startup concurrency
- **Reliability**: `SoundEditorViewModel.downloadToCache` now checks the return value of `tmpFile.renameTo(file)`. Previously a rename failure (cross-volume rename on some OEM scoped-cache dirs, stale target file, or SELinux) was silent, the editor then tried to open a file that wasn't there. Falls back to `copyRecursively` + delete before throwing
- **Intent safety**: Three remaining widget callbacks (`OpenFavoritesAction`, `OpenCurrentWallpaperAction`, `OpenAppAction`) now wrap `startActivity` in try/catch. A missing or disabled launch activity no longer crashes the widget host process
- **Structured concurrency**: `FreeVibeApp.evictStaleCaches` now rethrows `CancellationException` instead of swallowing it. This matched the already-corrected `warmCommunityIdentity` pattern; the full app-startup background block now uniformly respects cancellation
- **Bounds**: `WallpaperCropViewModel.load` and `WallpaperEditorViewModel.loadFromUrl` now cap buffered image downloads at 64 MB (Content-Length + streamed), matching `WallpaperApplier` / `DualWallpaperService` / `DownloadManager`. A hostile CDN URL can no longer OOM the crop/edit flow

## v6.9.0
- Round 17 audit, last-mile download caps
- **Bounds**: `ColorExtractor.extractFromUrl` caps buffered response at 32 MB (palette tinting only needs a 200×200 downsample; a hostile redirect to a giant image would otherwise balloon the heap just for widget tint extraction). Also hardened `calculateSampleSize` against `sample` integer overflow on pathological near-Int.MAX dimensions
- **Bounds**: `SoundApplier.saveUrlToMediaStore` caps downloads at 64 MB (matches `DownloadManager`). Previously a misresolved URL returning an endless stream could write to MediaStore until the user's storage filled

## v6.8.0
- Round 16 audit, video cropper hardening, offline-cache bounds, preferences consistency
- **Safety**: `VideoCropScreen` HTTP download for remote crop input now caps at 256 MB (Content-Length + streamed). Local file paths are validated with `File.exists() + canRead()` before handing to FFmpeg (previously surfaced as cryptic "Invalid data found" errors)
- **Resources**: `VideoCropScreen` FFmpeg process now uses a 4 KB bounded drain for its merged stdout/stderr instead of `readText()`, a chatty ffmpeg run could previously allocate MBs of String data just to log the last 500 chars
- **Structured concurrency**: `VideoCropScreen` outer and inner catch blocks now rethrow `CancellationException`
- **Bounds**: `OfflineFavoritesManager.cacheOffline` enforces an 80 MB per-file ceiling (in addition to the existing 512 MB total budget) so one hostile favorite URL can't blow the whole offline cache in a single download. Also added `CancellationException` rethrow
- **Bounds**: `SoundEditorViewModel.downloadToCache` caps audio downloads at 96 MB, the editor is for short clips, and a misresolved YouTube URL previously could fill cacheDir while the user waits
- **Consistency**: `PreferencesManager.setVideoFpsLimit` / `setVideoPlaybackSpeed` now write SharedPreferences FIRST, then DataStore. `VideoWallpaperService` (which can only read SharedPreferences because WallpaperService can't easily subscribe to DataStore) always sees the new value even if the suspending DataStore write is cancelled mid-flight. Previously the opposite order could leave the runtime service stale for the remainder of its lifetime

## v6.7.0
- Round 15 audit, deeper sweep across bitmap download paths, locale correctness, intent safety, and startup hardening
- **Safety**: `WallpaperApplier.downloadBitmap` and `DualWallpaperService.downloadBitmap` now enforce a 64 MB ceiling on the buffered byte array (Content-Length + actual size) so a hostile CDN can't OOM us during decode
- **Safety**: `DailyWallpaperWorker` notification-thumbnail download now caps at 4 MB + propagates `CancellationException` (previously swallowed, which let a cancelled worker continue allocating)
- **Reliability**: `WeatherWallpaperService.scaleBitmap` no longer leaks the intermediate `scaled` bitmap when `Bitmap.createBitmap(scaled, x, y, …)` throws, and now uses the real `scaled.width/height` consistently (previous code computed crop coordinates from a theoretical value that could diverge from the actual bitmap size, causing slightly off-center crops)
- **Startup**: `FreeVibeApp.warmCommunityIdentity` is now try/caught so a Firebase-auth failure at boot can't reach the uncaught-exception handler and crash the app (CancellationException still propagates)
- **Locale.ROOT sweep**: `AutoWallpaperWorker.normalizeWallpaperRotationSource` (Turkish locale broke source comparison), `SoundQuality` source-name titlecase, `WallpaperDetailScreen` file-type uppercase + `formatCompactCount` + `formatFileSizeLabel`, `SettingsViewModel.formatBytes`, `SharedComponents.formatBytes`, `SoundEditorScreen.formatMs` timestamp, `WallpaperCropScreen`/`VideoCropScreen` zoom-percent, `WallpaperEditorScreen` slider value. All machine-use numeric formatting now uses `Locale.ROOT` so non-English locales don't substitute commas or non-Latin digits
- **Intent safety**: `SettingsScreen.openNotificationSettings` falls back to app-details when an OEM Android build doesn't expose `ACTION_APP_NOTIFICATION_SETTINGS` (previously crashed with ANFE on some MIUI/EMUI devices). `SoundDetailScreen` + `WallpaperDetailScreen` share buttons now skip empty share URLs (was opening a blank share sheet) and wrap `startActivity` in try/catch. `ContactPickerScreen` "Open Settings" wrapped in try/catch
- **Schema resilience**: `WallhavenWallpaper.id` and `url` fields now have `""` defaults, so a malformed Wallhaven response (null id/url) yields a filterable Wallpaper with blank fields instead of a JsonDataException that kills the whole page

## v6.6.0
- Round 14 audit, reliability, safety, resource bounds, and unit-test recovery
- **Security/safety**: `DownloadManager` now enforces a 64 MB ceiling per file for both images and audio (rejects both Content-Length-advertised and streamed overruns) to prevent a malicious/broken server from filling storage
- **Reliability**: `ParallaxWallpaperService` no longer double-closes the ML Kit segmenter when a new image arrives before the previous segmentation callback fires (tracked per-segmenter with explicit nulling + synchronized guard in success/failure listeners)
- **Reliability**: `ParallaxWallpaperService.scaleBitmapCenterCrop` no longer leaks the intermediate `scaled` bitmap when `Bitmap.createBitmap(scaled, x, y, …)` throws OOM/IllegalArgument
- **Reliability**: `VideoWallpaperService` now tracks the last-played path in addition to `lastModified`, so picking a different video file that happens to share the previous file's timestamp triggers re-init instead of silently keeping the old stream
- **Resources**: `AudioTrimmer` replaced four unbounded `readText()` calls on FFmpeg's merged stdout/stderr with a bounded drain (8 KB chunks, unlimited reads but no retention), previously a chatty FFmpeg run could allocate MBs of throwaway String data
- **Structured concurrency**: Added missing `CancellationException` rethrow across 8 more catch sites, `FreeVibeWidget` (OpenCurrentWallpaper, applyFromSource, applyRandom), `WallpapersViewModel` (loadWallpapers, findSimilar), `ContactPickerViewModel` (search), `VoteRepository` (moderateHide, getTopVotedIds), `FavoritesExporter.parseJson`
- **Cleanup**: Removed unused `Canvas`/`Matrix`/`Paint`/`SurfaceTexture` imports from `VideoWallpaperService`
- **Testability**: `MainActivity.isAllowedLaunchUrl` now uses pure-JVM scheme extraction instead of `android.net.Uri.parse`, so launch-URL validation is directly unit-testable (was previously broken in local unit tests with a "Method parse in android.net.Uri not mocked" runtime failure)
- **Tests**: Fixed pre-existing `MainActivityLaunchNavigationTest.buildLaunchWallpaper preserves wallpaper metadata` failure; updated `FavoritesExporterValidationTest` to match v6.5.0's HTTPS-only policy; added a new test covering unsafe launch-URL rejection (http/file/content/javascript schemes); 151 total unit tests pass.

## v6.5.3
- Fix adaptive icon support: generate proper 108dp foreground PNGs, circular round icons, restore mipmap-anydpi-v26 XML wrappers
- Remove orphaned vector icon drawables that didn't match brand

## v6.5.2
- Restore original glowing-A beam icon from v6.1.0 across all mipmap densities

## v6.5.1
- Restore original adaptive vector app icon (reverts PNG logo changes from v6.2.0)

## v6.5.0
- Security: OOM-safe bitmap decode, HTTPS-only URL validation, SoundUrlResolver HTTP fix
- Correctness: CancellationException rethrow in 8 more catch sites
- Accessibility: IconButton touch targets to 36dp minimum (8 targets)
- Performance: remember() wrapping, regex hoisting, LaunchedEffect key fixes

## v6.4.0
- Structured concurrency audit: CancellationException sweep across 16 catch sites, 4 ViewModels

## v6.3.0
- Upload/download security hardening, UI polish pass

## v6.2.0
- Undo correctness, preview-apply stability

## v6.1.0
- Video preview, adaptive widget tint, parallax from gallery, collection sharing

## v6.0.0
- Undo, Widget preview, Bulk favorites, Preview mode, Collection rotation

## v5.26.0
- ModifierParameter lint cleanup

## v5.25.0
- UI state @Immutable, DailyWallpaperWorker backoff

## v5.24.0
- Compose stability, HTTPS enforcement, API key input sanitization

## v5.23.0
- Coil disk cache, shared OkHttp, crossfade

## v5.22.0
- Final locale sweep, remaining Regex hoisting, ProGuard verified

## v5.21.0
- Regex hoisting, dead code removal, perf

## v5.20.0
- Parallax atomicity, bitmap decode safety, widget feedback, locale

## Roadmap archive, 2026-08-10, ROADMAP.md

<details>
<summary>Original roadmap snapshot</summary>

```markdown
# Aura Roadmap

This file contains incomplete, actionable work only. Completed work lives in git and
`CHANGELOG.md`; externally blocked work belongs in `Roadmap_Blocked.md`.

## Research-Driven Additions

### P0

### P1

- [ ] P1: Test production composables instead of look-alike route fixtures
  Why: screenshot/accessibility gates can stay green while real screens regress because debug fixtures redraw simplified UIs.
  Evidence: `debug/.../AuraRouteStateFixtures.kt`; `AuraRouteStateScreenshotTest.kt`; `tools/accessibility_release_gate_check.py`; Android Compose testing guidance.
  Touches: production screen state injection, Roborazzi tests, accessibility gate, pseudo/RTL/theme fixtures.
  Acceptance: major loading/empty/error/ready/permission states render actual production composables with fake dependencies in light/dark, compact/expanded, pseudo/RTL, and 200% font cases; Compose accessibility checks run; deleting a production symbol breaks the gate; fixture-only surfaces cannot satisfy release.
  Complexity: L

### P2

- [ ] P2: Trim SettingsViewModel into feature-slice delegates (960 lines)
  Why: settings keeps growing across providers, rotation, community, and diagnostics, concentrating state/job ownership in one ViewModel.
  Evidence: `ui/screens/settings/SettingsViewModel.kt` (960 lines).
  Touches: `SettingsViewModel.kt`, feature delegates, tests and split gate.
  Acceptance: the file is under about 500 lines, behavior is unchanged, delegate job ownership is explicit, a split gate exists, and tests pass.
  Complexity: M

- [ ] P2: Extend Settings search from sections to row-level anchors
  Why: the shipped section-title/description search cannot find visible controls such as OLED theme, Wi-Fi, backup, or App Check.
  Evidence: `SettingsSearch.kt`; isolated API 35 queries “theme” and “OLED.”
  Touches: settings search index, row metadata/anchors, localized resources, navigation/highlight tests.
  Acceptance: localized row labels, descriptions, and intentional aliases match; selecting a result expands and scrolls/highlights the exact row; tests cover OLED, Wi-Fi, backup, App Check, YouTube, battery saver, and no-result behavior.
  Complexity: M

- [ ] P2: Close residual runtime localization gaps
  Why: the pseudo/RTL gate exists, but user-visible editor labels and ViewModel messages remain outside resources and outside the current scanner.
  Evidence: `WallpaperEditorScreen.kt`; `WallpaperEditorViewModel.kt`; `FavoritesViewModel.kt`; `SettingsViewModel.kt`; `tools/compose_hardcoded_string_check.py`.
  Touches: residual string resources/formatters, ViewModels/models, hardcoded-string gate, production pseudo-locale tests.
  Acceptance: identified runtime literals are resource-backed and locale-formatted, the gate scans composables plus ViewModels/models, production route tests exercise them under XA/XB, and real translations/language picker remain deferred until reviewed.
  Complexity: M

- [ ] P2: Accept user-owned shared image and audio through bounded ingestion
  Why: Aura supports JSON sharing and image “Set as,” but not normal share/edit entry into its existing image crop and Sound Editor workflows.
  Evidence: `AndroidManifest.xml`; `MainActivity.kt`; DarkModeLiveWallpaper sharing; Ringdroid open/edit flow.
  Touches: manifest filters, external-media dispatcher, `MediaIngestion`/`ShareOutbox`, image editor/crop and Sound Editor navigation/tests.
  Acceptance: user-owned/generated `ACTION_SEND`/`ACTION_EDIT` image/audio routes to a target preview; MIME is sniffed, copy is bounded, `content://` ClipData/read grants are used, cleanup is tested, and malformed/revoked inputs recover; remote items remain link-only/disabled until the blocked per-license capability model permits them.
  Complexity: M

- [ ] P2: Build an indexed multi-folder local wallpaper catalog
  Why: one rotation folder cannot represent collectors' existing libraries, tags, missing folders, or independent home/lock source sets.
  Evidence: current single-folder preferences/SAF path; Paperize, Peristyle, Muzei, and Fossify Gallery.
  Touches: persisted SAF grants, Room media index/tags, scanner/dedupe, local browse/search, rotation source picker/diagnostics.
  Acceptance: users can add/remove multiple SAF folders, rescan incrementally, tag/search/dedupe items, diagnose revoked/missing grants, and choose per-home/lock collections without broad storage permission.
  Complexity: L

### P3

- [ ] P3: Add Microsoft Spotlight as an opt-in daily-image source after terms validation
  Why: a keyless daily-image source adds low-frequency breadth without another high-volume feed.
  Evidence: WallYou source registry; existing Bing/NASA/Wikimedia daily-source plumbing.
  Touches: provider registry/client, attribution/licensing, network-endpoints manifest, source toggle UI/tests.
  Acceptance: after the P0 capability registry lands, a stable endpoint and use/attribution terms pass its policy gate; Spotlight is opt-in, preserves source URL/provenance, degrades visibly, and is recorded in the endpoint manifest. Lorem Picsum is intentionally excluded because `ProviderDisclosure.kt` forbids new default sourcing.
  Complexity: M

- [ ] P3: Optional clock/date overlay on applied/live wallpapers
  Why: Paperize issue 533 validates the niche, and Aura already has an overlay composer; it adds no background cost while off.
  Evidence: Paperize issue 533; `WallpaperEditorScreen.kt` overlay pipeline.
  Touches: editor overlay composer, live-wallpaper renderer, settings/format controls, screenshots.
  Acceptance: an opt-in overlay renders localized time/date with time-zone and 12/24-hour behavior, contrast/burn-in-safe position choices, and no background work while off; supported static/live paths have production screenshot coverage.
  Complexity: L
```

</details>
