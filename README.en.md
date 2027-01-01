<div align="center">

# Melody Player

**Simple. Light. Small.**

An Android player that just wants your local music to sound good.

![Android](https://img.shields.io/badge/Android-7.0%2B-3DDC84?logo=android&logoColor=white)
![Version](https://img.shields.io/badge/version-2.20.0-1f6feb)
![Size](https://img.shields.io/badge/APK-~5.2%20MB-2ea043)
[![Download](https://img.shields.io/github/v/release/Sanye223/Melody-Player?label=download&color=2ea043)](https://github.com/Sanye223/Melody-Player/releases/latest)
![License](https://img.shields.io/badge/license-GPL--3.0-blue)

[简体中文](README.md) | [English](README.en.md) | **日本語**

</div>

---

<p align="center">
  <img src="docs/screenshots/home.jpg" width="22%" alt="For you home" />
  <img src="docs/screenshots/now-playing.jpg" width="22%" alt="Now playing: colors from the album art" />
  <img src="docs/screenshots/lyrics.jpg" width="22%" alt="Word-by-word lyrics" />
  <img src="docs/screenshots/queue.jpg" width="22%" alt="Play queue" />
  <br />
  <sub>For you home · Now playing · Word-by-word lyrics · Play queue</sub>
</p>

## Three things we care about

- **Simple**: the interface takes its colors from the current cover, and everything you need is easy to find — no clutter.
- **Light**: your local library comes first and playback starts right away; switching songs, dragging the queue and scrolling lyrics feel effortless.
- **Small**: the installer is about **5.2 MB** — barely noticeable on your phone.

No accounts, no ads, no analytics SDKs. Songs, playlists, favorites, settings and backups stay on your device.

## What you can do with it

### 🎵 Your local library, neatly organized

- Scans MP3 / FLAC / M4A / OGG / WAV / AIFF, with a minimum-duration filter and folder exclusions.
- Dedicated pages for songs, albums, artists and playlists, with search, sorting, 1–4 column grids and several card styles.
- Artists use real artist images: set, change or remove a custom image from the top-right menu on an artist page; without a custom image, artist images are looked up by artist name online from QQ Music / NetEase Cloud Music and cached on the device (both directly reachable from mainland China), falling back to the first album cover when nothing matches. Turn "Online artist images" off in Settings → Library.
- Create, rename, delete and drag-reorder playlists; import and export M3U files.

### 🎤 Lyrics that keep up — word by word

- Automatically matches **word-by-word lyrics** (AMLL TTML / NetEase YRC / QQ QRC / Kugou KRC), falling back to line-by-line lyrics (QQ Music / LRCLIB) when word timing isn't available.
- Manually import `.lrc` (including enhanced LRC), `.ttml`, `.yrc`, `.qrc` and `.krc`; encrypted KRC files are decrypted when possible. You can also pick a candidate from the search panel at any time; manual search still works with automatic online lyrics turned off.
- Local first: manually chosen / imported lyrics → same-name lyric files → lyrics embedded in the audio → online lyrics. Embedded line-by-line lyrics appear first and are seamlessly replaced when word-by-word lyrics arrive.
- Tap a line to seek, adjust timing by ±5 seconds, set the font size from 0.8× to 2.8× and line spacing from 2 to 24 dp, with live preview; online lyrics are cached on the device.

> **Word-by-word lyrics in testing**: excluding one song (童话镇) from 21 deduplicated samples from our library, the other 20 out of 20 matched real word-by-word lyrics automatically (AMLL TTML 6, NetEase YRC 9, QQ QRC 5), taking about 1.5–5.2 seconds per song. This is a small-sample result; actual hit rates vary by song and online service, and unmatched tracks still fall back to line-by-line lyrics.

### 🎧 Playback that feels right

- Background playback with lock-screen and notification controls; on Android 13+, expand the media notification to shuffle or favorite the current song directly.
- Unplugging headphones pauses playback; reopening the app restores your last song, queue and position — paused where you left off, never auto-playing (turn "Remember last playback" off in Settings → Playback).
- Pull the now-playing screen down to collapse it, or swipe the mini player up to expand it. Swipe left / right on the mini player to change songs with a three-page follow-the-finger carousel.
- The queue shows the real play order and supports tap-to-jump, drag-to-reorder and remove; dragging near the top or bottom edge auto-scrolls.
- Cycle playback modes with one tap: Play in order → Repeat all → Repeat one → Shuffle.
- Playback speed 0.5–2.0× (in 0.05 steps), pitch ±6 semitones and a system 5-band equalizer (7 presets; silently falls back on unsupported devices or Bluetooth outputs).
- Sleep timer: stop after 15 / 30 / 60 minutes, a custom 1–720 minutes, the current song or the current queue, with a 10-second fade-out.
- The now-playing action row has 5 buttons by default: Sleep timer, Speed & pitch, Equalizer, Add to favorites and Add to playlist; reorder, replace, remove or add up to 5 (also Song details, Share audio file, Share song info, Play next and Add to queue) or restore defaults in Settings → Now playing appearance → Now playing → Player page action buttons; all 12 themes are supported and the lyrics page hides the row.

### 🎨 Every song gets its own color

- The cover's dominant color drives the now-playing gradient, play button, progress bar, mini player and lyric highlight, with a smooth transition between songs; missing covers are looked up by song, album and artist (QQ Music → iTunes).
- 12 now-playing themes and 8 cover transition effects, plus cover carousel, snow and blur intensity.
- Light / dark / follow system, pure-black AMOLED, Manrope font, custom accent color, wallpaper-based color, dark-mode desaturation and app-wide cover coloring.
- 4 app icons and 7 home-screen widgets, previewed and switched in Settings → Appearance.

### 📊 Learns as you listen — entirely on-device

- For you page: daily recommendations, New Music Mix, recently added, 7-day summary, history, most played, favorites, and top / recently played artists and albums.
- Listening stats: Today / last 7 days / 30 days / all time, with play counts, listening time, Top 5, 24-hour distribution, 30-day trend and recent plays.
- All recommendations and statistics are computed offline on your device — no network needed, nothing uploaded.

### 🧩 A few extra touches

- **8 languages**: Simplified Chinese, Traditional Chinese, English, Japanese, Korean, Spanish, French and German, or follow the system language. Changes take effect immediately.
- **Backup & restore**: export settings, playlists, favorites, play history, listening stats and manually imported lyrics as JSON; restore by merging or overwriting.
- **Changelog and update check**: browse past releases in the About page; it also pops up once after an update or first install. Check for updates manually, or leave automatic checks on (at most once a day on launch, and can be turned off); it only contacts GitHub release information. When a manual check finds a new version, a sheet shows what's new with a Download now button at the bottom that opens that release page.
- **Support the author**: the About page has a new Support entry where you can voluntarily tip the author by scanning the Alipay or WeChat QR code; the QR posters are shown offline, make no network requests and do not affect any features.

## Download and install

Get the latest APK (currently version 2.20.0, about 5.2 MB) from [Releases](https://github.com/Sanye223/Melody-Player/releases/latest) and install it on your phone.

- Requires **Android 7.0 or later**.
- On first launch, allow access to "Music and audio" (storage permission on older Android versions); Android 13+ also asks for notification permission for the media playback notification.
- **Upgrading from older versions**: official signing has been used since 2.15.6, so those versions can be installed over each other. Versions 2.15.5 and earlier were debug-signed — export a backup in the app first, then uninstall the old version before installing the new one.
- Since 2.12, the package name is `com.melody.player`, a separate app from the older `com.melody.retro`. Old data does not migrate automatically; use a JSON backup to restore it in the new app.

## Tips

- **No lyrics showing?** Make sure "Online lyrics" is on in Settings → Lyrics. You can also tap the search icon at the top right of the lyrics view to pick a candidate manually, or import a local lyric file.
- **Lyrics out of sync?** Adjust "Lyric time offset" in Settings → Lyrics; a positive value makes lyrics appear later.
- **Wrong cover for a song?** Embedded art is used first; when it's missing, online matching relies on song / album / artist names, so vaguely named files may not match. Turn online covers off or re-fetch covers in Settings → Library.
- **Saving data?** Turn off "Online lyrics", "Online covers", "Online artist images" and automatic update checks — after that the app won't go online on its own.
- **New phone?** Export a JSON backup in Settings → Backup & restore and import it on the new device; copy your music files yourself.

## Privacy

- No sign-up or login, no accounts, no ads or analytics SDKs.
- Audio files, play history, playlists, favorites, settings and backups stay on your device.
- Song title / artist / album / duration are sent to lyric services only when online lyrics are enabled or you search for lyrics manually; corresponding song info is sent to cover services only when online covers are enabled; when online artist images are enabled, only the artist name is sent to QQ Music / NetEase Cloud Music to find artist images; update checks only contact GitHub release information. Device identifiers, account details and listening history are never sent.

## Known limitations

- No tag editing, cross-device sync, Android Auto or full-screen immersive mode.
- Online lyrics, covers and artist images rely on third-party public APIs, so they may fail if a service changes or the network is unavailable; artist images fall back to an album cover when nothing matches; lyric search occasionally returns covers or same-name tracks — check the artist and duration in the candidate list.
- Word-by-word lyrics currently show the original lines only; translations, transliterations and backing vocals are not displayed yet.
- Manually importing encrypted QQ QRC (QMC1) files is not supported; regular `.qrc` files, encrypted `.krc` files and decryptable online QRC / KRC work normally.
- Widget controls rely on the app's playback session; if the system stops the app, the widget still shows the last song, but tapping a control will try to reopen the app.
- Translations cover in-app UI and widget text; system-provided content such as the notification shade and lock screen follows the system language.
- The equalizer silently falls back on devices or Bluetooth outputs that don't support it.

## Credits

- Design and interaction references: [RetroMusicPlayer](https://github.com/RetroMusicPlayer/RetroMusicPlayer) (GPL-3.0), [Halcyon](https://github.com/Kifranei/Halcyon) (Apache-2.0), [MeiloX](https://github.com/MeiloX/MeiloX), [accompanist-lyrics-ui](https://github.com/6xingyv/accompanist-lyrics-ui)
- Lyric decryption and data: [jixunmoe-go/qrc](https://github.com/jixunmoe-go/qrc) (MIT), [AMLL Hub](https://github.com/amll-dev/amll-hub), [AMLL TTML DB](https://github.com/amll-dev/amll-ttml-db), [LRCLIB](https://github.com/tranxuanthang/lrclib)
- Foundations: [Jetpack Compose](https://github.com/androidx/androidx), [Media3](https://github.com/androidx/media), [Coil](https://github.com/coil-kt/coil)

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

<sub><code>com.melody.player</code> · v2.20.0</sub>

</div>
