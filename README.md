<div align="center">

<img src="assets/logo.jpeg" alt="Interlude app icon" width="200" />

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

Interlude is a fork of [Metrolist](https://github.com/MetrolistGroup/Metrolist). It is a personal project that is actively evolving, so some features may still have rough edges. Interlude is Actively getting updates and fixes to make it better for users



## Showcase

<div align="center">

<table>
  <tr>
    <td align="center">
      <img src="assets/screenshots/home.jpeg" height="450" alt="Home">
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
      <img src="assets/screenshots/search.jpeg" height="450" alt="Search">
    </td>
    <td align="center">
      <img src="assets/screenshots/stats-screen.jpeg" height="450" alt="Statistics">
    </td>
    <td align="center">
      <img src="assets/screenshots/spotify-canvas.gif" height="450" alt="Spotify Canvas">
    </td>
  </tr>
</table>

<i>Experience Interlude — designed with Material 3 Expressive, now with looping Spotify Canvas video in the player.</i>

</div>



## Features

### Playback

* **Smooth Skip** analyzes the BPM of the ending and upcoming songs on your device, gradually matching their tempos before the mix. The next song begins after any silent intro, with the transition timed around fade-outs.
* Listening cache and downloads.
* Spotify Canvas
* Sleep timer.
  

### Lyrics

* Synced lyrics, including word-by-word lyrics.
* Multiple lyrics providers with a customizable priority order in Content settings.
* **Musixmatch (beta):** uses an unofficial endpoint and may stop working without notice.
* **Per-song lyric provider:** choose a specific provider for an individual song from the player menu. The selection remains active until changed back to automatic.

### Look and Feel

* **Spotify Canvas:** looping Canvas videos play full-screen behind the player in the Full Art and Immersive styles. The next song's Canvas is prefetched and cached on disk. Canvas requires a connected Spotify account. Animated artwork from Apple Music is supported too.
* **Material 3 Expressive** design with wavy progress components.
* **Frosted Glass UI**
* Three player styles: **Default**,**Full Art**,**Minimal** and **Immersive**
* **Player button shapes:** Round, Pill, or Soft.
* Custom player button colours.
* Customizable backgrounds for the player, mini player, and menus:

  * Blur
  * Transparent
  * Gradient
  * Opaque
    
* Adjustable roundedness for song thumbnails.
* Redesigned bottom navigation bar with a subtle fade into the content above.


### More

Interlude also includes features from Metrolist, including:

* Listen Together
* Discord Rich Presence
* Last.fm scrobbling
* And more

See the in-app settings for the complete list of features and options.

## Build from Source

You need a JDK and the Android SDK. Android Studio can install and configure both for you.

```bash
git clone https://github.com/naklirajveerfr/Interlude-Music.git
cd Interlude-Music
./gradlew assembleFossDebug
```

The first build may take several minutes.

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

## Status

Interlude is actively being developed.




  

## Credits

* [Metrolist](https://github.com/MetrolistGroup/Metrolist) — the base project Interlude is built upon.
* [SimpMusic](https://github.com/maxrave-dev/SimpMusic) — community lyrics database.
* BetterLyrics — word-by-word lyrics, unison, and artwork.
* [MaterialKolor](https://github.com/jordond/MaterialKolor) — dynamic colour.
* ArchiveTune — UI inspiration.

## Contributing

Bug reports, suggestions, and ideas are welcome.

When opening an issue, please include:

* Your Android version
* What you expected to happen
* What actually happened
* Any relevant logs or screenshots

## License

Interlude is licensed under the **GPL-3.0**.

See the [LICENSE](LICENSE) file for details.
