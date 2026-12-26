# App size on the phone and the baseline profile

What a phone shows as the app's size is mostly not the APK. Measured on an Android 10 emulator (x86_64),
after normal use and Android's nightly optimisation:

| | before | now |
|---|---|---|
| APK (download) | 1.99 MB | 3.33 MB |
| unpacked copy of the code (`base.vdex`) | ~3.2 MB | 0.02 MB |
| native code made by Android (`base.odex`, `base.art`) | ~11.8 MB | ~8.6 MB |
| settings and presets | 0.08 MB | 0.08 MB |
| **total code on the phone** | **17.0 MB** | **11.9 MB** |

- **Native code**: Android compiles what a profile lists, plus everything the app runs on that phone (from
  the first starts on). The libraries bring long profiles of their own; those are switched off
  (`ignoreFromAllExternalDependencies`) and replaced by `app/src/main/baseline-prof.txt`, which lists our
  start and main screen. Without any profile the total is 11.5 MB, so this is close to the floor.
- **Unpacked copy**: the code is stored uncompressed in the APK (`dex { useLegacyPackaging = false }`), so
  Android 9 and newer run it from there.

## When to record the profile again
After a big change of the main screen or a Compose update. An outdated profile does no harm: unknown
lines are ignored and the first start after an install is a little slower.

## How
Needs an emulator with root (`system-images;android-29;default;x86_64`), never a phone in use.
1. `./gradlew assembleRelease -PprofileBuild=true` (unshrunk, readable names; never ship it).
2. `adb root`, install it, start it, close the tip, tap around on the main screen, then
   `am force-stop` and start it two more times, waiting 6 s each time.
3. Save and read the recorded profile:
   ```
   adb shell 'kill -10 $(pidof com.devmindz.beamctl)'
   adb shell 'profman --dump-classes-and-methods --dex-location=base.apk \
     --profile-file=/data/misc/profiles/cur/0/com.devmindz.beamctl/primary.prof \
     --apk=$(pm path com.devmindz.beamctl | cut -d: -f2)' > dump.txt
   python tools/baseline-profile/make-profile.py dump.txt app/src/main/baseline-prof.txt
   ```
