<div align="center">

# Melody Player

**Whatever color the album art is, the player is too.**

A local-first music player for Android. Keep your music on your phone — Melody Player takes care of the rest: album art, lyrics (including word-by-word lyrics), and an interface that takes its colors from the song that's playing.

![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)
![Version](https://img.shields.io/badge/version-2.18.0-1f6feb)
[![Download](https://img.shields.io/github/v/release/Sanye223/Melody-Player?label=download&color=2ea043)](https://github.com/Sanye223/Melody-Player/releases/latest)
![License](https://img.shields.io/badge/license-GPL--3.0-blue)

[简体中文](README.md) | **English** | [日本語](README.ja.md)

</div>

---

<p align="center">
  <img src="docs/screenshots/home.jpg" width="18%" alt="For you home" />
  <img src="docs/screenshots/now-playing.jpg" width="18%" alt="Now playing: colors from the album art" />
  <img src="docs/screenshots/lyrics.jpg" width="18%" alt="Word-by-word lyrics" />
  <img src="docs/screenshots/queue.jpg" width="18%" alt="Play queue" />
  <br />
  <sub>For you home · Now playing · Word-by-word lyrics · Play queue</sub>
</p>

## What it is

Melody Player is an Android music player built for local music. It scans the audio files on your phone and organizes them into songs, albums, artists and playlists. If a track has no cover, it helps find one; if it has no lyrics, it finds those too — including word-by-word karaoke-style lyrics.

The interface takes its colors from the cover of the song that's playing: change the song and the now-playing screen, progress bar, mini player and lyric highlight change with it. No account, no ads — playlists, favorites, settings and backups all stay on your device.

## What you can do with it

### 🎨 Every song gets its own color

- The cover's dominant color drives the now-playing gradient, play button, progress bar, mini player and lyric highlight, with a smooth transition between songs.
- 12 now-playing themes and 8 cover transition effects, plus cover carousel, snow and blur intensity.
- Light / dark / follow system, with pure-black AMOLED, Manrope font, custom accent color, wallpaper-based color, dark-mode desaturation and app-wide cover coloring.

### 🎤 Lyrics that keep up — word by word

- Automatically matches **word-by-word lyrics** (AMLL TTML / NetEase YRC / QQ QRC / Kugou KRC), falling back to line-by-line lyrics (QQ Music / LRCLIB) when word timing isn't available.
- Manually import `.lrc` (including enhanced LRC), `.ttml`, `.yrc`, `.qrc` and `.krc`; encrypted KRC files are decrypted when possible. When lyrics are already showing, you can open the search panel, pick a word-by-word or line-by-line candidate and save it; manual search still works with automatic online lyrics turned off.
- Local first: manually chosen / imported lyrics → same-name lyric files → lyrics embedded in the audio → online lyrics. Embedded line-by-line lyrics appear first and are seamlessly replaced when word-by-word lyrics arrive.
- In the lyrics view you can tap a line to seek, adjust the timing by ±5 seconds (positive = lyrics appear later), set the font size from 0.8× to 2.8× and line spacing from 2 to 24 dp, with live preview.
- Online lyrics are cached on the device, so the next play doesn't need the network again.

> **Word-by-word lyrics in testing**: excluding one song (童话镇) from 21 deduplicated samples from our library, the other 20 out of 20 matched real word-by-word lyrics automatically (AMLL TTML 6, NetEase YRC 9, QQ QRC 5), taking about 1.5–5.2 seconds per song. This is a small-sample result; actual hit rates vary by song and online service, and unmatched tracks still fall back to line-by-line lyrics.

### 🎧 Your local library, neatly organized

- Scans MP3 / FLAC / M4A / OGG / WAV / AIFF; filter by minimum duration and exclude folders you don't want.
- Dedicated pages for songs, albums, artists and playlists, with instant search, sorting, 1–4 column grids and several card styles.
- Create, rename, delete and drag-reorder your own playlists; import and export M3U playlist files.
- A song's "More" menu lets you play next, add to queue, add to playlist, favorite, view song details, jump to album / artist, share, set as ringtone or delete from device.

### ▶️ Playback that feels right

- Background playback with lock-screen and notification controls; on Android 13+, expand the media notification to shuffle or favorite the current song directly.
- Unplugging headphones pauses playback; reopening the app restores your last song, queue and position — paused where you left off, never auto-playing (turn "Remember last playback" off in Settings → Playback).
- Pull the now-playing screen down to collapse it, or swipe the mini player up to expand it. Swipe left / right on the mini player to change songs with a three-page follow-the-finger carousel.
- The queue shows the real play order and supports tap-to-jump, drag-to-reorder and remove; dragging near the top or bottom edge auto-scrolls, so long queues are easy to rearrange.
- Cycle playback modes with one tap: Play in order → Repeat all → Repeat one → Shuffle.
- Playback speed 0.5–2.0× (in 0.05 steps), pitch ±6 semitones, and a system 5-band equalizer (Flat / Pop / Rock / Jazz / Classical / Vocal / Custom; silently falls back on devices or Bluetooth outputs that don't support it).
- Sleep timer: stop after 15 / 30 / 60 minutes, a custom 1–720 minutes, the current song or the current queue, with a gentle fade-out over the last 10 seconds.

### 🖼 Album art, filled in automatically

- Embedded cover art is preferred; when it's missing, Melody Player looks it up online by song, album and artist (QQ Music → iTunes) and caches what it finds.
- Online cover lookup can be switched off entirely or triggered manually. Once a cover is found, the interface colors follow it too.

### 📊 A For you page that learns as you listen

- A listening-stats entry in the top bar: Today / last 7 days / 30 days / all time, with play counts, listening time, Top 5 songs / albums / artists, 24-hour distribution, 30-day trend and recent plays.
- Daily recommendations refresh every day with up to 12 songs; New Music Mix brings back tracks you haven't heard in a while; plus recently added, a 7-day summary, history, most played, favorites, and top and recently played artists / albums.
- All recommendations and statistics are computed offline on your device — no network needed, nothing uploaded.

### 🧩 A few extra touches

- **7 home-screen widgets**: full-art cover, card, circular cover, classic, MD3 card, small and minimal text — showing the current song with play / previous / next controls.
- **4 app icons**: light blue, purple, dark and monochrome, previewed and switched in Settings → Appearance → App icon.
- **8 languages**: Simplified Chinese, Traditional Chinese, English, Japanese, Korean, Spanish, French and German, or follow the system language. Changes take effect immediately.
- **Backup & restore**: export settings, playlists, favorites, play history, listening stats and manually imported lyrics as JSON; restore by merging or overwriting. Music files, cover cache and the last playback session are not included.
- **Changelog**: browse past releases in the About page; it also pops up once after an update or first install.
- **Update check**: check manually in Settings → About, or leave automatic checks on (at most once a day on launch, and can be turned off); it only contacts GitHub release information.

## Download and install

Get the latest APK (currently version 2.18.0) from [Releases](https://github.com/Sanye223/Melody-Player/releases/latest) and install it on your phone.

- Requires **Android 7.0 or later**.
- On first launch, allow access to "Music and audio" (storage permission on older Android versions), otherwise local songs can't be scanned. Android 13+ also asks for notification permission for the media playback notification.
- **Upgrading from older versions**: official signing has been used since 2.15.6. If you're still on 2.15.5 or earlier (debug-signed), export a backup in the app first, then uninstall the old version before installing the new one — uninstalling clears local data.
- Since 2.12, the package name is `com.melody.player`, which is a separate app from the older `com.melody.retro`. Old data does not migrate automatically; use a JSON backup to restore it in the new app.

## Tips

- **No lyrics showing?** Make sure "Online lyrics" is on in Settings → Lyrics. You can also tap the search icon at the top right of the lyrics view to pick a candidate manually, or import a local lyric file.
- **Lyrics out of sync?** Adjust "Lyric time offset" in Settings → Lyrics; a positive value makes lyrics appear later.
- **Wrong cover for a song?** Embedded art is used first; when it's missing, online matching relies on song / album / artist names, so vaguely named files may not match and will show a placeholder. Turn online covers off or re-fetch covers in Settings → Library.
- **Saving data?** Turn off "Online lyrics" and "Online covers", and disable automatic update checks in Settings → About — after that the app won't go online on its own.
- **New phone?** Export a JSON backup in Settings → Backup & restore and import it in the same place on the new device; copy your music files yourself.

## Privacy

- No sign-up or login, no accounts, no ads or analytics SDKs.
- Audio files, play history, playlists, favorites, settings and backups stay on your device.
- Song title / artist / album / duration are sent to lyric services only when online lyrics are enabled or you search for lyrics manually; corresponding song info is sent to cover services only when online covers are enabled; update checks only contact GitHub release information. Device identifiers, account details and listening history are never sent.

## Known limitations

- No tag editing, cross-device sync, Android Auto or full-screen immersive mode.
- Online lyrics and covers rely on third-party public APIs, so they may fail if a service changes or the network is unavailable; lyric search occasionally returns covers or same-name tracks — check the artist and duration in the candidate list.
- Word-by-word lyrics currently show the original lines only; translations, transliterations and backing vocals are not displayed yet.
- Manually importing encrypted QQ QRC (QMC1) files is not supported; regular `.qrc` files, encrypted `.krc` files and decryptable online QRC / KRC work normally.
- Some word-by-word lyric source labels, request error messages and manual-import validation messages added in 2.18.0 are not translated yet and may appear in Chinese in non-Chinese interfaces.
- Widget controls rely on the app's playback session; if the system stops the app, the widget still shows the last song, but tapping a control will try to reopen the app.
- Translations cover in-app UI and widget text; system-provided content such as the notification shade and lock screen follows the system language.
- The equalizer silently falls back on devices or Bluetooth outputs that don't support it.

## Credits

Thanks to these open-source projects and data services for making Melody Player possible:

- [RetroMusicPlayer](https://github.com/RetroMusicPlayer/RetroMusicPlayer) — source of the design language and interaction patterns (GPL-3.0)
- [Kifranei/Halcyon](https://github.com/Kifranei/Halcyon) — lyric scrolling and motion reference (Apache-2.0)
- [MeiloX](https://github.com/MeiloX/MeiloX) — lyric sources and word-by-word lyric interaction reference (GPL-3.0)
- [accompanist-lyrics-ui](https://github.com/6xingyv/accompanist-lyrics-ui) — lyric rendering and word-by-word lyric interaction reference (Apache-2.0)
- [jixunmoe-go/qrc](https://github.com/jixunmoe-go/qrc) — QRC lyric decryption algorithm reference (MIT)
- [Jetpack Compose](https://github.com/androidx/androidx) / [Media3](https://github.com/androidx/media) / [Coil](https://github.com/coil-kt/coil) — UI, playback and image loading
- [AMLL Hub](https://github.com/amll-dev/amll-hub) / [AMLL TTML DB](https://github.com/amll-dev/amll-ttml-db) / [LRCLIB](https://github.com/tranxuanthang/lrclib) — word-by-word and line-by-line lyric data

A complete list of open-source credits is also available in the app's About page, where each entry links to its repository. Online lyrics and covers also use public APIs from QQ Music, NetEase Cloud Music, Kugou Music and iTunes — thanks to these services too.

## License

This project is licensed under [GPL-3.0](LICENSE). You are free to use, modify and distribute it, but derivative works must also be released under GPL-3.0 with copyright notices preserved. See [LICENSE](LICENSE) for the full terms.

## Feedback and development

- Found a problem or have a suggestion? Open an issue on [Issues](https://github.com/Sanye223/Melody-Player/issues).
- Want to build it yourself or learn how it works? See the [developer docs](MelodyPlayer/README.md).

<details>
<summary>Build from source (for developers)</summary>

You need JDK 17, Android SDK Platform 35 and Build Tools 35.0.0 — Android Studio is not required:

```bash
git clone https://github.com/Sanye223/Melody-Player.git
cd Melody-Player
powershell -ExecutionPolicy Bypass -File tools\setup-buildtools.ps1   # Windows only: set up JDK 17 and the Android SDK in one step
cd MelodyPlayer
./gradlew.bat --no-daemon --console=plain assembleDebug
```

The APK is written to `MelodyPlayer/app/build/outputs/apk/debug/app-debug.apk`. If you already use Android Studio, just make sure `sdk.dir` in `MelodyPlayer/local.properties` points to your SDK. To run tests: `./gradlew.bat testDebugUnitTest`.

</details>

---

<div align="center">

<sub><code>com.melody.player</code> · v2.18.0</sub>

</div>
