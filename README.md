# 7Mixer

Per-app volume for Android phones that have no app mixer of their own, such as Pixels.

Navigation voice drowned out by music in the car? With 7Mixer you turn YouTube Music, Spotify or the
radio app down and leave Waze or Google Maps at full volume, right from the Android Auto screen. The
levels hold after phone calls, reconnects and app restarts, so you set them once and drive.

<p>
  <img src="docs/screenshots/phone-main.png" width="240" alt="Main screen with profiles and app sliders">
  <img src="docs/screenshots/phone-overlay.png" width="240" alt="Sliders next to the volume panel">
  <img src="docs/screenshots/phone-panel.png" width="240" alt="Sound panel from Quick Settings">
</p>
<p>
  <img src="docs/screenshots/car.png" width="480" alt="7Mixer on the Android Auto screen">
</p>

## Features

- **A slider per app.** Every app that plays sound gets its own level. A switch on each row says
  whether 7Mixer controls that app or leaves it alone.
- **Navigation voice.** One always-present row covers the spoken directions of Waze, Google Maps and
  other navigation apps, so you can set it even between prompts.
- **Profiles per output.** Phone speaker, wired headphones, Bluetooth and Android Auto each keep
  their own levels, and 7Mixer switches between them by itself. Switch a profile off to leave every
  app untouched on that output, for example to use 7Mixer only in the car.
- **Android Auto.** 7Mixer shows in the car's app list with minus and plus buttons for each app.
- **Volume keys.** Optionally, vertical sliders appear next to the system volume panel when you press
  a volume key.
- **Quick Settings tile.** Opens the sliders as a sheet over any app.
- **Levels stick.** They come back by themselves after a call, an Android Auto reconnect, or when an
  app starts a new track or player.
- **No added delay.** Sound is not rerouted or recorded, so there is no lag and no quality loss.
- **Update notice.** The app tells you when a newer release is out on GitHub.

Levels can only turn apps down. Keep the phone or car volume up and lower the louder apps.

## Install

7Mixer is not on Google Play, so you install the APK yourself, once.

1. **Install Shizuku** from [Google Play](https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api)
   and start it with Wireless debugging, following the steps in the Shizuku app.
2. **Download 7Mixer** from the [latest release](https://github.com/simfeo/7Mixer/releases/latest)
   and open the APK.
3. **If Play Protect blocks the install** with "App blocked to protect your device": in the Play Store,
   tap your profile, then Play Protect, the gear icon, and turn off "Scan apps with Play Protect".
   Install 7Mixer, then turn scanning back on. Play Protect blocks it because of the volume-key
   feature, which uses an accessibility service. Alternatively, install over USB with
   `adb install 7Mixer-1.0.0.apk`, which is not checked.
4. **Open 7Mixer** and tap **Allow**, then "Allow all the time" in Shizuku's dialog.
5. **After every reboot,** open Shizuku and tap Start again. 7Mixer reconnects by itself.

### Android Auto

Android Auto hides apps that were not installed from Google Play until you allow them:

1. On the phone, open **Settings > Connected devices > Connection preferences > Android Auto**.
2. Scroll down and tap **Version** about 10 times, then accept the developer-mode prompt.
3. Open the menu at the top right, then **Developer settings**, and turn on **Unknown sources**.

7Mixer then appears in the car's app launcher.

### Updating

Install the new APK over the old one. Levels and settings are kept.

## How it works

Android lets holders of `MODIFY_AUDIO_ROUTING` put a volume shaper on any app's audio player. It is
the same mechanism Android uses to duck music under navigation prompts. The shell user has that
permission, and [Shizuku](https://shizuku.rikka.app/) lets an app run code as the shell user without
root. 7Mixer's engine runs there, watches which apps are playing, and keeps a constant shaper on each
one you lowered. That is also why levels can only go down.

The app itself does no audio work: it shows the sliders, picks the profile from the current output,
and sends the levels to the engine.

## Build

```bash
./gradlew assembleRelease
```

Release builds are signed when `SEVENUI_KEYSTORE` and `SEVENUI_KEY_ALIAS` are set in
`~/.gradle/gradle.properties` and the key password is in the macOS Keychain as `7ui-release-key`.
Without them the build is unsigned.

### Testing the engine without Shizuku

The engine also runs straight from adb, which is handy for checking a device:

```bash
adb shell 'CLASSPATH=$(pm path com.idimus.sevenmixer | cut -d: -f2) app_process /system/bin com.idimus.sevenmixer.engine.AdbMainKt list'
```

```bash
adb shell 'CLASSPATH=$(pm path com.idimus.sevenmixer | cut -d: -f2) app_process /system/bin com.idimus.sevenmixer.engine.AdbMainKt run uid:10123=0.25 nav=1 30'
```

`adb shell dumpsys media.audio_flinger` then shows the applied level in the `VS dB` column of the track.

## License

PolyForm Noncommercial 1.0.0, see [LICENSE.md](LICENSE.md). Free for personal and other noncommercial use; commercial use needs separate permission.
