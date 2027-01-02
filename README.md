<div align="center">

<img src="assets/showcase.png" alt="Interlude app showcase" />

# Interlude

### A YouTube Music client for Android




<p align="center">
  <a href="https://buymeacoffee.com/naklirajveer">
    <img
      src="https://cdn.buymeacoffee.com/buttons/v2/default-yellow.png"
      alt="Buy Me a Coffee"
      width="217"
      height="60"
    />
  </a>
</p>

</div>

An unofficial, ad-free YouTube Music client for Android, built with **Material 3 Expressive**.


> [!IMPORTANT]
> Interlude is not affiliated with, endorsed by, or sponsored by Google or YouTube.

Interlude is a fork of [Metrolist](https://github.com/MetrolistGroup/Metrolist). It is a personal project under active development, so some features may still have rough edges.

## Download

Get the latest APK from [GitHub Releases](https://github.com/naklirajveerfr/Interlude-Music/releases/latest). Interlude needs **Android 8.0 or newer**.

| APK | Includes |
| --- | --- |
| `Interlude-Music.apk` | Standard build |
| `Interlude-Music-with-Google-Cast.apk` | Standard build plus Google Cast |

Both can check for updates from inside the app.

## Screenshots

<div align="center">

<table>
  <tr>
    <td align="center">
      <img src="assets/screenshots/Home-new.jpeg" height="450" alt="Home">
    </td>
    <td align="center">
      <img src="assets/screenshots/lyrics.gif" height="450" alt="Lyrics">
    </td>
    <td align="center">
      <img src="assets/screenshots/now-playing.gif" height="450" alt="Now Playing">
    </td>
  </tr>
  <tr>
    <td align="center">
      <img src="assets/screenshots/Search-new.jpeg" height="450" alt="Search">
    </td>
    <td align="center">
      <img src="assets/screenshots/stats-screen.jpeg" height="450" alt="Statistics">
    </td>
    <td align="center">
      <img src="assets/screenshots/spotify-canvas.gif" height="450" alt="Spotify Canvas">
    </td>
  </tr>
</table>

<i>Experience Interlude — designed with Material 3 Expressive and Frosted Glass UI</i>

</div>



## Features

### Playback

* Stream songs, albums, artists, playlists and podcasts from YouTube Music, and sign in to sync your library.
* Song cache and downloads, with a choice of AAC or Opus.
* Play music stored on your device.
* **Smooth Skip (beta):** hold the next button for 1.5 seconds to mix into the next song. It analyzes both songs on your device and matches their tempos, with options for beat alignment, vocal muting and DJ-style effects.
* Crossfade, and an option to keep the current song playing until a skipped-to song has loaded.
* Equalizer, audio normalization, skip silence, and tempo and pitch controls.
* Sleep timer, including an automatic schedule.

### Lyrics

* Word-by-word and line-by-line synced lyrics.
* Providers include BetterLyrics, Paxsenix, LyricsPlus, LrcLib, KuGou, SimpMusic, Zemer and YouTube. You can enable, disable and reorder them.
* Word-by-word results are picked first, then line-by-line, then plain text. Your provider order breaks ties.
* **Per-song provider:** choose a provider for one song from the player menu.
* **Musixmatch (beta, off by default):** uses an unofficial endpoint and may stop working without notice.
* Romanization, and AI translation using your own API key.

### Look and feel

* Four player styles: **Default**, **Full Art**, **Immersive** and **Minimal**.
* Player button shapes: **Round**, **Pill**, **Soft** and **Modern**.
* Player backgrounds: Frosted, Gradient, Blur (Android 12+), Ambient or None.
* **Material 3 Expressive** design with an optional **Frosted Glass UI**.
* Adjustable thumbnail roundedness, list text weight, and optional rounded **Soft icons**.

Some player options are only available with certain player styles.

### Canvas and animated artwork

* Looping artwork from BetterLyrics, Apple Music and TIDAL.
* **Spotify Canvas:** available in the Full Art and Immersive styles. It needs a Spotify account, connected by pasting your `sp_dc` login cookie. The other sources are used when Spotify has no Canvas.

Treat the `sp_dc` cookie like a password and never share it.

### More

* Music recognition, with a home screen widget and Quick Settings tile
* Home screen widgets
* Playlist import from Spotify links, M3U and CSV files
* Backup and restore
* Android Auto
* Listen Together
* Discord Rich Presence
* Last.fm scrobbling

## Build from Source

You need **JDK 21** and the **Android SDK** (API 37). Android Studio can install and configure both for you.

```bash
git clone https://github.com/naklirajveerfr/Interlude-Music.git
cd Interlude-Music
./gradlew assembleFossDebug
```

The first build may take several minutes. The debug build is named **Interlude Music Debug** and installs alongside the release app.

There are three build variants: `foss` (no Google Cast), `gms` (with Google Cast) and `izzy` (no Google Cast or in-app updater).

Last.fm scrobbling needs your own API keys in `local.properties`:

```properties
LASTFM_API_KEY=your_key
LASTFM_SECRET=your_secret
```

The APK will be generated at:

```text
app/build/outputs/apk/foss/debug/
```

### Install on Android

With USB debugging enabled on your device:

```bash
adb install -r app/build/outputs/apk/foss/debug/*.apk
```

If multiple APKs are present in the directory, install the desired APK by its filename instead of using `*`.

### Troubleshooting

**Missing debug keystore**

If Gradle reports that `debug.keystore` is missing, generate one using your JDK's `keytool`:

```bash
keytool -genkeypair -v \
  -keystore ~/.android/debug.keystore \
  -storepass android \
  -alias androiddebugkey \
  -keypass android \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000 \
  -dname "CN=Android Debug,O=Android,C=US"
```

This is only required if the debug keystore does not already exist. It does not replace the release signing key.

## Credits

* [Metrolist](https://github.com/MetrolistGroup/Metrolist) — the base project Interlude is built upon.
* [SimpMusic](https://github.com/maxrave-dev/SimpMusic) — community lyrics database.
* BetterLyrics — word-by-word lyrics, unison, and artwork.
* [MaterialKolor](https://github.com/jordond/MaterialKolor) — dynamic colour.
* ArchiveTune — UI inspiration.
* [NewPipeExtractor](https://github.com/TeamNewPipe/NewPipeExtractor) — stream extraction.
* [TarsosDSP](https://github.com/JorenSix/TarsosDSP) — audio analysis.

## Contributing

Bug reports, suggestions, and ideas are welcome. See [CONTRIBUTING.md](CONTRIBUTING.md) to get started.

When opening an issue, please include:

* Your Interlude version
* Your Android version
* What you expected to happen
* What actually happened
* Any relevant logs or screenshots

## License

Interlude is licensed under the **GPL-3.0**.

See the [LICENSE](LICENSE) file for details.
