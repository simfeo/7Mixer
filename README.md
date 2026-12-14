# 7Mixer

Per-app volume for Android phones that have no built-in app mixer, such as Pixels. Turn the music
down under the navigation voice, on the phone or from the car's Android Auto screen.

- **A slider per app**, plus one **Navigation voice** channel that covers Waze, Google Maps and other
  apps that speak directions through the text-to-speech engine.
- **Levels stick:** saved per app and put back automatically when an app starts a new player, after a
  phone or messenger call, an Android Auto reconnect or anything else that resets audio.
- **Sound panel:** a Quick Settings tile opens a sheet with the sliders over any app.
- **Volume keys:** optionally, the mixer card also pops up next to the system volume panel when you
  press a volume key. It uses an accessibility service that only watches volume keys; 7Mixer turns
  it on itself through Shizuku, so the "Allow restricted settings" step is not needed.
- **Android Auto:** 7Mixer shows in the car's app list; pick an app, then a level.
- **No added latency:** the sound is not rerouted or recorded.

## How it works

Android gives a per-player volume control to holders of `MODIFY_AUDIO_ROUTING`, a permission the
shell user has. 7Mixer's engine runs as the shell user through [Shizuku](https://shizuku.rikka.app/)
and puts a constant volume shaper on each playing app, the same mechanism Android uses to duck music
under navigation. That is why levels can only go down: keep the phone or car volume up and lower the
louder apps.

## Setup

1. Install Shizuku from Google Play and start it with Wireless debugging.
2. Install 7Mixer and tap **Allow** when it asks for Shizuku.
3. After every reboot, open Shizuku and tap Start again. 7Mixer reconnects by itself.

For Android Auto, sideloaded apps need **Unknown sources**: in the Android Auto settings on the phone,
tap the version 10 times to unlock developer settings, then turn on Unknown sources.

## Build

```bash
./gradlew assembleDebug
```

## Testing the engine without Shizuku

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
