<div align="center">

# Melody Player

**Your album art picks the theme — not the wallpaper.**

A local-first music player for Android. Not a RetroMusicPlayer fork: it's a from-scratch
Kotlin + Jetpack Compose rewrite of its design language, with one twist — every accent color is
pulled from the cover art of whatever's playing. Everything stays on device except the optional
online lyric and cover-art lookups and the update checks you trigger or leave enabled.

![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.0.21-7F52FF?logo=kotlin&logoColor=white)
![Compose](https://img.shields.io/badge/Jetpack%20Compose-BOM%202024.10-4285F4?logo=jetpackcompose&logoColor=white)
![Media3](https://img.shields.io/badge/Media3-1.4.1-FF6F00)
![Version](https://img.shields.io/badge/version-2.17.0-1f6feb)
[![Download](https://img.shields.io/github/v/release/Sanye223/Melody-Player?label=download&color=2ea043)](https://github.com/Sanye223/Melody-Player/releases/latest)
![Tests](https://img.shields.io/badge/tests-510-2ea043)
![License](https://img.shields.io/badge/license-GPL--3.0-blue)

[简体中文](README.md) | **English** | [日本語](README.ja.md)

</div>

---

## TL;DR

| | |
| --- | --- |
| **What** | Offline music player, Material 3 bones, RetroMusicPlayer's skin |
| **Why** | Half your library has no lyrics, no cover art, no tags. This one goes and gets them. |
| **How** | `MediaStore` + Media3/ExoPlayer, Compose UI, zero backend, no account |
| **Stack** | Kotlin 2.0.21 · `compileSdk 35` · `minSdk 24` |
| **State** | 510 unit tests (43 test classes), including live endpoint smoke tests that skip when offline |

No telemetry. Two network switches plus an optional update check (on by default, at most once a day
on launch, can be turned off); with both switches off and no update check triggered, zero requests.

## Why bother

Most local players look the same: white list, one fixed accent color, lyrics that either don't
exist or don't scroll. Three things here are deliberately different:

1. **Every track gets its own palette.** `Palette` pulls `vibrant` out of the cover art and drives
   the whole player — full-screen gradient, play button, seek bar, mini player, lyric highlight.
   Change the track, the entire UI changes with it.
2. **You don't hand-curate lyrics and art.** Files ripped from wherever usually ship without ID3
   tags, without embedded art, without lyrics. The app goes out and finds them, scores the matches,
   caches the winners, and never asks again.
3. **The UI stays out of the way.** Lyrics are left-aligned; tap one and it flashes for 0.4s, then
   fades. The focus line sits at 24% of the viewport and holds still — when the song moves on, each
   row springs to its new spot on its own, staggered by distance, so you get a wave instead of a
   block of text sliding. Distant rows fade and blur out slightly. All of it is `graphicsLayer`, so
   nothing ever re-measures and the list never jumps.
4. **One swipe each way.** Pull the player down to collapse it; flick the mini player up to expand.
   The mini player actually *lives on top of the panel* — the whole thing just translates, no scaling
   or squashing, so the mini player rides up with your finger and fades out on the way. Distance +
   velocity decide where it lands; playback never stops. When collapsed, swipe left / right on the
   mini player to skip tracks: the next track's art and title follow your finger in from the right
   (the previous track from the left) and settle in the centre. Past the threshold it switches;
   otherwise it springs back.

## Features

| | |
| --- | --- |
| **Scan** | `MediaStore` sweep over every audio file (MP3 / FLAC / M4A / OGG / WAV / AIFF); configurable minimum length and excluded folders; sort by title / date added / artist / album / duration / year |
| **Browse** | Song list with a sticky top bar, live search, now-playing highlight, user playlists and detail screens; **Songs, Albums, Artists and Playlists each have a RetroMusicPlayer-style two-level top-right menu**: grid size 1–4, grid style (6 choices), sort, Settings; Artists also toggles “show album artists”; For you's top-right corner is now a Settings gear |
| **Playback** | Play / pause / prev / next / seek / shuffle / repeat-one / repeat-all; swipe horizontally on the mini player to switch tracks (three-page, finger-following carousel: next enters from the right, previous from the left); the Circle theme progress ring supports press-and-drag seeking (keeps playing or paused as before); the Songs shuffle button is a rounded-square icon-only button (no text) coloured from the current cover accent and picks a random first song on each tap |
| **Speed & pitch** | Playback speed 0.5–2.0× (0.05 steps) and pitch -6 to +6 semitones with quick presets; adjust from the new Speed button on the player or Settings → Play, persisted across launches |
| **Equalizer** | 5-band system equalizer (60Hz / 230Hz / 910Hz / 3.6kHz / 14kHz) with Flat / Pop / Rock / Jazz / Classical / Vocal / Custom presets, an on/off toggle, preset dialog, five sliders and reset; unsupported devices or Bluetooth fall back silently |
| **App icon** | Four MD3-style launcher icons (Light blue / Purple / Dark / Mono) previewed and switched in Settings → Appearance → App icon; switching reopens the app directly on the new icon without crashing or dropping to the home screen |
| **Queue** | The rightmost button in the player's bottom control row opens the queue (replacing the old shuffle button); the shuffle toggle now lives in the queue sheet header. See the real playback order, tap to jump, reorder by dragging the left handle, remove items; **dragging to the top or bottom edge auto-scrolls the list with a floating dragged row that pins to the top / bottom edge and never leaves the viewport, and dragging from the folded state expands it to full screen as it scrolls**; song-row menu with “Play next” / “Add to queue”; shuffle reorders the real queue without repeats in a round |
| **Resume playback** | Reopening the app (including after the process is killed / restarted) restores the last track, play queue, position, shuffle order and repeat mode; playback stays paused at the saved position and does not start automatically, and tracks no longer in the library are skipped; Settings → Play gains a switch to remember the last playback (on by default); the playback session (queue, position, etc.) is not written to JSON backups |
| **Playlists** | Create / rename / delete playlists, add or remove tracks, reorder by dragging the left handle (**dragging to the bottom or top edge of the list auto-scrolls it — same 72dp edge zone and up to 1200px/s as the play queue, faster closer to the edge — so long playlists can be dragged all the way to the end or the top; the dragged row now sits on a fixed gesture layer with a floating overlay above the list that always stays inside the viewport, pinning to the top / bottom edge while auto-scrolling and settling into its slot once the list reaches the top / bottom; it keeps following your finger even when its original row scrolls out of view; a quick tap on the handle does not start a drag, and normal tap-to-play / list scrolling are unchanged**); import M3U files as new playlists (duplicate names get a number suffix) and export UTF-8 M3U files; play a playlist in order; the top-right menu offers grid size 1–4, sorting, New playlist, Import M3U and Settings |
| **For you home** | Aligned with RetroMusicPlayer: a two-tone title plus listening stats and Settings in the top bar; a banner (recently played album-colour gradient or a custom image, time-of-day greeting, nickname / artist, initial avatar) that can be switched to a compact row in Settings → Appearance; 2×2 quick actions for History / Recently added / Most played / Favorites (Most played greys out when there is no play history; Favorites greys out when empty); New music mix — tracks never played or last played over 30 days ago, hidden when fewer than 10 candidates exist, shown as a 5-column diagonal collage of 8 covers plus one 2×2 text card (tap a cover to play it next, tap the card to queue all 8 in order, refresh to cycle the shuffled pool), switchable in Settings → Appearance; Daily recommendations — up to 12 tracks seeded by the local date (stable within a day, refreshed each day), weighted by favourites, top artists / albums, recent additions and unheard tracks, computed offline on device, with the heading opening the Daily list; Recently added (latest 10) and a last-7-days listening summary card (hidden with no recent plays); most / recently played artists and albums (up to 10 each, recently played still keyed by last-played time) and Favourites |
| **Listening stats** | Bar-chart entry on the For you top bar with 7 days / 30 days / all time; shows a Today row (plays today / listening time today / tracks heard today, same card style and equal height as the overview), total plays, listening time, unique tracks, top 5 songs / albums / artists, 24-hour distribution, 30-day trend and recent plays (hold a bar for 0.3 seconds to see that hour / date, play count and actual listening time; keep holding and drag sideways to switch bars, and swipe vertically after the hold to scroll the page; bars are capped at 24dp and centred in their slots so the 7-day trend bars stay slim); listening time accumulates actual playback time (paused time excluded, older records estimated from track length) and is included in JSON backups |
| **Background** | `MediaSessionService` + ExoPlayer: notification and lock-screen controls, audio focus, pause on headphone unplug, keeps playing screen-off |
| **Notification** | System media controls show cover art, title / artist, seek bar, previous / play-pause / next plus custom **Shuffle** and **Favorite** buttons whose icon state syncs live with the app; the small icon is the app's own music note (on Android 13+ the two custom buttons appear in the expanded media card; compact / OEM layouts are decided by the system) |
| **Sleep timer** | From Settings or the player, stop playback after 15 / 30 / 60 minutes or a custom 1–720 minutes, at the end of the current track, or at the end of the current queue; fades out over the last 10 seconds before stopping; the player's sleep button is outlined when off and filled when on, matching neighbouring buttons |
| **Lyrics** | Manual `.lrc` import (offered only while a track has no lyrics) → sidecar `.lrc` → tags embedded in the file → QQ Music → LRCLIB. Existing lyrics hide the local-import icon; manually imported lyrics can still be removed. Per-row wave scroll, tap-to-seek, disk cache, ±5s timing offset; the lyrics page can search for lyrics again (QQ Music + LRCLIB combined), tap a result to save it as manual lyrics, remove it from the source row, and manual search still works when automatic online lyrics is off |
| **Cover art** | Embedded art first; otherwise queried by title / album / artist, scored, validated, cached |
| **Track info** | One small line under the artist: `FLAC • 24-bit • 1411 kb/s • 48 kHz`. Toggleable |
| **Looks** | Artwork-driven palette, light / dark / system, `NavigationBar` on phones and `NavigationRail` on tablets; 12 player themes including Circle with a press-and-drag progress ring; cover accents are prefetched and cached so switching tracks never flashes the default colour |
| **Settings** | Two-level menu grouped by type: **Appearance** (theme mode, dynamic colour, AMOLED, Manrope, wallpaper accent, desaturation, artwork colours, custom accent, home grid styles, app icon, show home banner, show new music mix), **Now playing appearance** (player theme, cover transition, carousel, snowfall, blur, track info, sleep timer), **Play** (playback speed & pitch, equalizer, remember last playback), **Lyrics settings** (online lyrics, font scale 0.8–1.5×, spacing 2–24dp, timing offset, live preview), **Library** (online covers, backfill covers, rescan, minimum duration, excluded folders), **Backup & restore** (export / restore a JSON backup), **Language** (a home entry that opens the language picker directly) and **About**; each entry shows an icon, a current-value summary and a chevron, all persisted via DataStore |
| **Backup & restore** | Export settings, playlists, favourites, play history and listening stats (including actual listening time) plus manually imported lyrics to a JSON file (music files, cover cache and the resumed playback session excluded); after choosing a backup file you can **merge** (playlists, favourites and play history combined and deduplicated) or **overwrite** (replace all current data), with theme, language and library refreshing afterwards; read and written locally through the system file picker, never uploaded |
| **About & updates** | Dedicated About screen: app icon and version (including versionCode), author and copyright, GPL-3.0 open-source licence, third-party credits, an in-app licence viewer with the full GPL-3.0 text, GitHub repository / issue links and a privacy note; **Changelog** opens a Material 3 bottom sheet (50% screen height by default, swipe up to expand to the bottom edge of the status bar without covering it; no top-right close button — tap the scrim, press back, or drag the handle / list down to dismiss; sticky title, scrollable, Chinese / English, no GitHub redirect); after an update or fresh install the changelog pops up automatically on first launch and won't repeat once that version is marked as read; **check for updates** (manual plus an automatic check at launch, at most once every 24 hours, can be turned off; a newer version is flagged on the About screen and the Settings entry with a link to the release page) |

> **New in 2.14.0**: independent grid styles for home and lists, a complete song menu (play next, queue, add to playlist, details, jump to album/artist, share, ringtone, delete) with a song-details dialog, 18 player themes / 6 cover styles / 8 cover transitions / carousel / snowfall / blur, AMOLED black, Manrope font, custom accent / wallpaper accent / dark desaturation / app-wide artwork colors, 7 home-screen widgets, and 8 languages (简体中文, 繁體中文, English, 日本語, 한국어, Español, Français, Deutsch). “Swipe anywhere on the cover to skip” and full-screen immersive mode are intentionally not included.
> **2.14.1 / 2.14.2**: hid the sleep/favourite buttons and page dots on the lyrics page; grid styles and song sorting moved from Settings to each page's top-right ⋮ menu, and the playlists page gained a card-list / two-column-grid style switch.
> **2.14.3**: fully fixed lyrics going blank after a long upward swipe / fast fling and only returning two seconds later; the oversized blank tail padding is gone and the per-row springs no longer fight inertial scrolling, while the original fade-and-blur effect during scrolling is preserved.
> **2.14.4**: reworked progress-bar seeking in the full-screen lyrics view. Tapping (or rapidly tapping) the bottom progress bar now scrolls the whole page with a spring that has a clearly visible bounce: it peaks at its farthest point around 0.8 s with up to ~160 px of overshoot, then returns near the target around 1.3 s and settles, with the row spacing unchanged so lines no longer bunch up or overlap. Normal one-line advances keep the top-to-bottom wave springs. Also corrected the focus-line landing position (it used to stop in the lower middle of the screen; it now sits at 24% of the lyrics viewport). Late-song lines (from about 2:40, where the list has hit its bottom) now keep scrolling up to the focus position through a whole-page visual lift; the 56 dp minimum bottom padding stays, and the lift is cleared while dragging so the old large blank never returns.
> **2.14.5**: Songs / Albums / Artists / Playlists now use a RetroMusicPlayer-style two-level top-right menu (chevron submenus) with grid size 1–4, grid style, sorting and Settings; Artists adds “show album artists”, Playlists adds New playlist, and For you drops its ⋮ menu for a Settings gear. The playback queue gesture was reworked: it opens at the initial ~8-row height; dragging the list content upward expands it, while dragging down first returns it to that initial height and holds there (one continuous swipe does not dismiss it); after a ~0.2 s pause at the collapsed height, continuing downward dismisses it, and a direct pull-down from the collapsed state also dismisses it. Fixed the cover / lyrics shifting down when switching to the lyrics page (sleep and favourite buttons plus page dots now keep same-size placeholders), and fixed Spanish / Japanese and other bottom-nav labels wrapping onto two lines and misaligning (single-line labels that shrink to fit).
> **2.14.6**: The top-right “Grid size” menu on Songs / Albums / Artists / Playlists is trimmed to four choices, 1–4 columns (5–8 removed); all four pages share the same set. A previously saved 5–8 is clamped to 4, and the default layout is unchanged (Songs / Playlists 1 column, Albums / Artists 2 columns). For you's “Most played albums” and “Recently played albums” return to the default square-card style (an existing non-default style is reset once on upgrade and can still be changed in Settings → Grid styles). On all 18 player themes, the sleep/favourite buttons and page dots now travel with the cover: they slide out with it when swiping to lyrics and slide back in with it when swiping right from lyrics to the cover. The playback queue gesture is reworked: from the folded height (~8 rows) swipe down to dismiss; swipe up to expand with the finger, and a quick upward flick carries the list into inertial scrolling after expanding; when expanded, swiping down first scrolls the list back to the top, then the same gesture collapses the sheet to the folded height and stops there with a spring bounce (it does not dismiss); swipe down again from the folded height to dismiss. The up/down arrow buttons on each queue row are removed, the left drag handle is wider and starts dragging immediately on press, the song content shifts right, and the dragged song gets a contrasting tinted background.
> **2.14.7**: Settings is now a two-level menu grouped by type (Appearance / Now playing appearance / Lyrics settings / Library / About; the Language entry stays on the home screen and opens the language picker directly), with an icon, current-value summary and chevron on each entry while every existing setting and dialog is preserved in its category screen. Added a dedicated About screen (app icon and version, author/copyright, GPL-3.0 licence and third-party credits, an in-app GPL-3.0 licence viewer, GitHub repository / changelog / issue links, privacy note) and update checking (manual check plus an automatic check at launch, at most once every 24 hours, with a toggle on the About screen; a newer version is flagged on the Settings entry and About screen and opens the release page, failures show a network hint; if the GitHub API is rate-limited, the check falls back to the Releases redirect page to read the version). All new strings are translated into the 8 supported languages.
> **2.15.0**: Queue drag-reordering now auto-scrolls when dragged to the top or bottom edge, keeps the dragged row under the finger as a floating overlay, and expands the folded sheet to full screen while auto-scrolling. Added four MD3-style app icons (Light blue / Purple / Dark / Mono) with a preview picker in Settings → Appearance → App icon; switching reopens the app on the new icon without crashing or dropping to the home screen. The player's sleep button is now outlined when off and filled when on, matching neighbouring buttons. Added playback speed (0.5–2.0×) and pitch (-6 to +6 semitones) via a Speed button on the player and Settings → Play. Added a 5-band equalizer with Flat / Pop / Rock / Jazz / Classical / Vocal / Custom presets. Added backup & restore (JSON export / import with merge and overwrite restore). All new strings are translated into the 8 supported languages.
> **2.15.1**: Added Shuffle and Favorite buttons to the media notification with icon state synced live with the app, and replaced the notification small icon with the app's own music note. The About screen's Changelog now opens an in-app bottom sheet (starts partially expanded, drag up for the full history, Chinese / English) instead of redirecting to GitHub.
> **2.15.2**: The changelog now pops up automatically on first launch after an update or fresh install, and won't repeat once that version is marked as read. The changelog bottom sheet opens at about 60% of the screen by default, can expand to full screen by swiping up at the top without covering the status bar, and scrolls its content.
> **2.15.3**: Reworked the changelog sheet following the play queue implementation: a custom bottom sheet opening at about 60% screen height, following your finger up to the bottom edge of the status bar without covering it; from full screen, swiping down collapses back to about 60% and stops, and swiping down again dismisses; sticky title with scrollable content.
> **2.15.4**: Enabled R8 code shrinking and resource shrinking; the APK drops from about 16 MB to about 4.8 MB with no feature or UI changes.
> **2.15.5**: Reworked the play queue and changelog sheets to Material 3 standards (28dp top corners, MD3 drag handle, standard scrim and tonal elevation, finger-following drag, 56dp positional / 125dp/s velocity thresholds, 300ms FastOutSlowIn settle); the play queue now stays at about 9 rows with no full-screen state while keeping drag reordering, edge auto-scroll, shuffle, remove and tap-to-play; the changelog opens at 50% screen height, expands up to the status bar edge, drops the top-right close button, and closes via scrim / back / handle or list drag-down; the app remembers the last bottom tab when reopened.
> **2.15.6**: Main tabs remember scroll positions (For you, Songs, Albums, Artists and Playlists restore after a restart); the play queue and changelog sheets support predictive back and accessibility semantics; releases now use a proper release signing key (older debug-signed installs must be uninstalled and reinstalled, so back up first); added GitHub Actions CI, in-repo release scripts and R8 mapping archiving.
> **2.15.7**: Added a Listening stats screen from the For you top bar (7 days / 30 days / all time; overview, top 5 songs / albums / artists, 24-hour distribution, 30-day trend, recent plays); listening time now accumulates actual playback time (paused time excluded, saved on pause / track change / about every 30 seconds, older records estimated from track length); lyrics can be searched again (QQ Music + LRCLIB, tap to apply as manual lyrics and remove it, manual search still works when automatic online lyrics is off); playlists support M3U import / export and reorder by dragging the left handle instead of up/down arrows; the project folder is renamed to `MelodyPlayer`.
> **2.15.8**: The For you home screen is realigned with RetroMusicPlayer: the top bar keeps the two-tone title, listening stats and Settings; the banner can be collapsed into a compact row (initial avatar, greeting and nickname) via the home-banner switch in Settings → Appearance; quick actions are History / Recently added / Most played / Favorites (Most played greys out when there is no play history; Favorites greys out when empty); most / recently played artists and albums (up to 10 each, recently played still keyed by last-played time) and Favourites remain. Three new on-device features: Daily recommendations (up to 12 tracks seeded by the local date — stable within a day and refreshed the next — weighted by favourites, top artists / albums, tracks added in the last 30 days and unheard tracks, excluding anything played in the last 24 hours; the heading opens the new Daily list), Recently added (the latest 10 tracks) and a last-7-days listening summary card (listening time, play count and most-played track; hidden when there are no plays in the last 7 days). The New music mix is aligned upstream: its pool is tracks never played or last played more than 30 days ago, and the whole section is hidden when fewer than 10 candidates exist; it is now a 5-column diagonal collage of 8 covers plus one 2×2 text card — tap a cover to play it next, tap the text card to queue all 8 in order from the first, and the refresh button cycles through the shuffled pool. Settings → Appearance gains two switches for the home banner and the new music mix (on by default), 10 new strings are translated into all 8 languages, and two bugs are fixed: the Rescan button did nothing in an empty library, and with fewer than 8 tracks the New music mix showed blank cells, a wrong “these 8 tracks” label and a start index clamped to the last track. Pressing or dragging a bar on either Listening stats chart now shows that hour / date, play count and actual listening time; bars are capped at 24dp and centred in their slots, so the 7-day trend bars no longer look oversized. All recommendations are computed offline on device; nothing is uploaded.
> **2.15.9**: Fixed dragging the left handle in playlist details not auto-scrolling when dragged to the end of the list: dragging to the bottom or top edge now scrolls the list (same feel as the play queue — 72dp edge zone, up to 1200px/s, faster closer to the edge), so long playlists can be dragged all the way to the end or the top; the dragged row is now a fixed gesture layer plus a floating overlay above the list that always stays inside the list viewport (pinned to the top / bottom edge while auto-scrolling, then settling into its slot once the list reaches the top / bottom), so scrolling its original row out of view no longer drops the gesture; the play queue's dragged row is pinned the same way; a quick tap on the handle no longer starts a drag, and normal tap-to-play / list scrolling are unchanged.
> **2.17.0**: Added Resume last playback — reopening the app (including after the process is killed, force-stopped or the device restarts) restores the last song, play queue, position, shuffle order and repeat mode, paused at the saved position without auto-play, and tracks no longer in the library are skipped automatically; Settings → Play gains a Remember last playback switch (on by default), and the playback session is not included in backups; the sleep timer adds custom 1–720 minutes, stop after the current song and stop after the current queue, with a linear 10-second fade-out before stopping; active sleep timer / speed / favorite buttons on the player and the shuffle toggle and current-track highlight in the play queue now follow the cover accent.
> **2.16.1**: The Circle theme progress ring can be pressed and dragged to seek (keeps playing or paused as before); Listening stats gains a Today row in the same card style as the overview; bar charts show details after a 0.3-second hold and allow vertical scrolling after holding; the Songs shuffle button is now a rounded-square icon-only button (no text) coloured from the current cover accent and picks a random first song on each tap; fixed a one-frame blue flash in the mini player when starting shuffle.
> **2.16.0**: Player themes are trimmed to 12 (Full / Card / Tiny / Blur Card / Peek / Classic removed) and the cover style setting is gone, leaving just themes; the player page now respects the three-button navigation bar and gesture navigation so the seek bar, controls and bottom panels are no longer covered (Fit and MD3 panels sit flush against the navigation bar); the sleep / speed / favorite action row moved right under the track info for even spacing; speed dialog presets are drawn on a single line and no longer wrap; the changelog text is larger and now lists every GitHub release (2.12.2 / 2.11.0 / 2.6.1); mini player favorite / previous / next icons are brighter in dark mode.

## Under the hood: the two pipelines

**Lyrics.** Manually imported `.lrc` first, then sidecar, then whatever the file already carries in
its tags, and only then the network. Remote is best-effort; a total miss degrades to a
placeholder — never an error dialog.
Tagged lyrics are usually timed, so plenty of tracks scroll without a single request.

```mermaid
flowchart LR
    A[Track starts] --> M{"Manually imported .lrc?"}
    M -->|yes| MM["Manual lyrics<br/>label: imported"]
    M -->|no| B{"Sidecar .lrc?"}
    B -->|yes| C["Local lyrics<br/>source label: local file"]
    B -->|no| K{"Lyrics in the tags?"}
    K -->|yes, timed| L["Embedded lyrics<br/>label: embedded<br/>offline, no request"]
    K -->|no / plain text| D{Online lyrics toggle}
    D -->|off| E["No lyrics<br/>prompt to enable in Settings"]
    D -->|on| F["QQ Music search<br/>several candidates tried"]
    F -->|hit| G[Fetch + parse LRC]
    F -->|miss| H[LRCLIB fallback]
    H -->|hit| G
    H -->|miss| E
    G --> I["Cache to cacheDir/lyrics/"]
    I --> J[Per-row spring wave + focus hierarchy]
    MM --> J
    C --> J
    L --> J
```

> Plain text with no timestamps still shows, but it won't scroll — the source label says so.
> The QQ step walks several candidates until one comes back with timings; the first result is
> often a cover or a knock-off upload with untimed lyrics.

**Cover art.** First hit wins. No "let me double-check with another source" — that's how you get
rate-limited.

```mermaid
flowchart LR
    A[UI needs art] --> B{In-memory LRU?}
    B -->|hit| Z[Render]
    B -->|miss| C{"Embedded / on disk?"}
    C -->|hit| Z
    C -->|miss| D{"Toggle on<br/>and not in the 7-day miss cache?"}
    D -->|no| Y[Note placeholder]
    D -->|yes| E["QQ Music → iTunes"]
    E -->|hit| F["Validate<br/>HTTP 200 + image/* + 6KB~4MB + magic bytes"]
    F --> G[Persist + warm the LRU]
    G --> Z
    E -->|miss| H[Cached as a miss for 7 days]
    H --> Y
```

Full scoring tables, cache layout, concurrency limits and every user-facing string per failure
mode live in [`MelodyPlayer/README.md`](MelodyPlayer/README.md) (Chinese) — chapters 4 and 5.

## Quick start

**Needs:** JDK 17, Android SDK Platform 35, Build Tools 35.0.0. No Android Studio required.

```bash
git clone https://github.com/Sanye223/Melody-Player.git
cd Melody-Player

# Windows: bootstrap JDK 17 + the Android SDK into .buildtools/, accept licenses,
# and write local.properties for you.
powershell -ExecutionPolicy Bypass -File tools\setup-buildtools.ps1

cd MelodyPlayer
./gradlew.bat --no-daemon --console=plain assembleDebug
```

> Already running Android Studio? Skip the bootstrap script. Just make sure `MelodyPlayer/local.properties`
> points `sdk.dir` at an SDK with platform 35 and build-tools 35.0.0.

Ship it to a device (grant the audio permission on first launch):

```bash
adb install -r MelodyPlayer/dist/Melody-Player-2.17.0-release.apk
```

> Starting with 2.15.6, release builds are **signed with a proper release key**. Versions 2.15.5 and
> earlier were debug-signed: back up first, then uninstall the old app before installing this one
> (local data will not be migrated).
> Since 2.12 the application ID is `com.melody.player`; it is a separate app from the old
> `com.melody.retro` build and does not migrate the old app's data.

Tests — 510 cases in 43 test classes, including live-endpoint smoke tests that `assumeTrue`-skip when offline:

```bash
./gradlew.bat testDebugUnitTest
```

## Layout

```
.
├── MelodyPlayer/
│   ├── app/src/main/java/com/melody/player/   # application ID and namespace: com.melody.player
│   │   ├── data/       # MediaStore scan, artwork, lyrics, track info, DataStore
│   │   ├── playback/   # MediaSessionService + PlayerManager
│   │   └── ui/         # Compose. theme/RetroColors.kt is the artwork color extraction
│   ├── app/src/test/   # 510 unit tests (43 classes), incl. live smoke tests
│   ├── tools/          # on-device verification script + sample audio
│   └── dist/           # prebuilt APKs
├── tools/              # toolchain bootstrap + release scripts + share-package builder
├── docs/               # release process, signing, device regression checklist
└── backup/             # local backup archive (gitignored)
```

## Stack

| Layer | Pick |
| --- | --- |
| Language / UI | Kotlin 2.0.21 + Jetpack Compose (BOM 2024.10.01, Material 3 1.3.x) |
| Playback | Media3 / ExoPlayer 1.4.1 (`ExoPlayer` + `MediaSession` + `MediaSessionService`) |
| Nav / state | Navigation Compose + ViewModel + `StateFlow` |
| Persistence | DataStore Preferences |
| Images | Coil to load, `Palette` to extract |
| Networking | Plain `HttpURLConnection`, no HTTP client dependency |
| Architecture | Single Activity, MVVM, no backend, no account |

## Permissions

| Permission | Why |
| --- | --- |
| `READ_MEDIA_AUDIO` (13+) / `READ_EXTERNAL_STORAGE` (≤12) | Scan local audio |
| `POST_NOTIFICATIONS` (13+) | Media notification |
| `FOREGROUND_SERVICE(_MEDIA_PLAYBACK)` | Background playback |
| `WAKE_LOCK` | Keep playing with the screen off |
| `WRITE_SETTINGS` | Only for “Set as ringtone”; requires allowing “Modify system settings” first |
| `INTERNET` | Online lyrics, cover art and update checks only (manual, or an automatic check at most once a day on launch, which can be turned off on the About screen). With both network toggles off and no update check triggered, no requests are made |

Online requests carry **title / artist / album / duration** and nothing else; update checks only
query GitHub's `releases/latest` — no device ID, no account, no listening history. Audio, artwork
and playlists never leave the device.

## Known limits

- No tag editor, no cross-device sync, no Android Auto and no full-screen immersive mode
  (playlists do support M3U import / export — see Playlists above). Playlists, settings and
  play history live in the local DataStore and can be exported / imported as a JSON file via
  Backup & restore.
- Home-screen widget controls need a live app playback session; after the process is killed a widget
  still shows the last snapshot, but its buttons can only try to reopen the app.
- App language covers in-app text and widget labels; system notification strings follow the system language.
- The online features lean on undocumented public endpoints (QQ Music / iTunes / LRCLIB). **They will
  break eventually**, and there's no API key to fall back on. The endpoints and gotchas are
  documented in [`MelodyPlayer/README.md`](MelodyPlayer/README.md).
- No embedded art + a filename that gives nothing away = placeholder art. Can't magic it.
- Tested on exactly one physical device. YMMV.

## Credits

Shamelessly built on the design work of
[RetroMusicPlayer](https://github.com/RetroMusicPlayer/RetroMusicPlayer). Aligned with it:

| What | Where it came from |
| --- | --- |
| Control order `repeat → previous → playPause → next → queue` (shuffle moved into the queue sheet), FAB play button | `fragment_adaptive_player_playback_controls.xml` |
| One timestamp on each side of the seek bar | same |
| Mini player at 56dp with 40dp art and a single title line | `fragment_mini_player.xml` |
| Track info as one ` • `-separated line of small type | `getSongInfo()` |
| Tight album / artist grids (10dp radius, 10dp gutter) | item layouts |

The UI here is Kotlin + Compose; upstream is `compileSdk 36` + KSP/Realm + classic View/XML, so no
code was lifted — what's shared is the design spec and the layout numbers.

Hat tip to the RetroMusicPlayer authors and contributors. This design language deserved its own
Compose implementation.

### Lyrics motion

The focus-line scrolling and the hierarchy around it are ported from
**[Kifranei/Halcyon](https://github.com/Kifranei/Halcyon)** (Apache-2.0): `ui/components/LyricFocusMotion.kt`
comes from its `ReferenceLyricMotion.kt`, and `LyricsContent` from `AppleMusicLyricsView.kt` +
`AppleMusicLyricLine.kt`.

What's carried over is the algorithm and the numbers — the closed-form spring, the
`CubicBezier(.4, .1, 0, 1)` curve, the 30ms-per-row stagger, the "jump the layout, let each row
spring after it" scroll model, plus the 1.0 / 0.98 scale and 0.24→0.13 alpha ladder. What isn't:
we have no per-word timing, so there's no word lift or karaoke fill, and the focus line takes the
cover-derived accent instead of a single flat content colour.

Apache-2.0 wants its notice kept, so the attribution sits at the top of the ported file.

## License

**GPL-3.0**, same as upstream.

```
Copyright (C) 2026 Sanye223

This program is free software: you can redistribute it and/or modify
it under the terms of the GNU General Public License as published by
the Free Software Foundation, either version 3 of the License, or
(at your option) any later version.
```

Use it, fork it, ship it, sell it — but if you distribute a derivative, it ships under GPL-3.0 too,
source included. Full text in [`LICENSE`](LICENSE).

---

<div align="center">

<sub><code>com.melody.player</code> · versionCode 60 · 2.17.0</sub>

</div>
