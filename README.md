<h1 align="center">Inicio</h1>

<p align="center">
  <b>A calm, fast home screen for Android TV, Google TV and Fire TV.</b><br>
  No ads. No tracking. Just your apps, a clock and a little light.
</p>

<p align="center">
  <a href="https://github.com/LarryRdz/inicio-launcher/releases/latest"><img alt="Latest release" src="https://img.shields.io/github/v/release/LarryRdz/inicio-launcher?label=download&color=4c1"></a>
  <img alt="Android 8+" src="https://img.shields.io/badge/Android-8.0%2B-3ddc84">
  <img alt="60 fps" src="https://img.shields.io/badge/animations-60%20fps-informational">
  <img alt="No ads" src="https://img.shields.io/badge/ads-none-success">
  <a href="LICENSE"><img alt="MIT License" src="https://img.shields.io/badge/license-MIT-blue"></a>
</p>

<p align="center"><a href="README.es.md">Leer en español</a></p>

<p align="center">
  <img src="docs/screenshots/hero.png" alt="Inicio on a TV: a centred carousel of apps with the focused card glowing in its own colour" width="900">
</p>

TV home screens have turned into billboards: autoplaying trailers, sponsored rows and a remote that
fights you. **Inicio** goes the other way. It shows the apps you choose, lets the one in focus glow in
its own colour, and stays out of the way. It runs in 70–80 MB of memory and animates at 60 fps on a
budget streaming stick.

## In motion

<p align="center">
  <img src="docs/screenshots/orbit.gif" alt="Moving through the Orbit carousel with the remote" width="760">
</p>

## Screenshots

| | |
|---|---|
| ![Home with the Orbit layout](docs/screenshots/home.jpg) | ![Focused card lighting the room in its colour](docs/screenshots/focus-rtve.jpg) |
| **Orbit.** The focused app sits in the middle, the rest orbit around it. | **Light.** Each app glows in its own colour, picked from its banner. |
| ![Customize panel](docs/screenshots/customize.jpg) | ![Calm screensaver](docs/screenshots/calma.jpg) |
| **Customize** everything from the remote. | **Calm**, the screensaver: your photos, one at a time, with a quiet clock. |

## Highlights

**Design**
- **Orbit layout**: a centred carousel where the focused app grows and the rest drift aside. Also
  available: a centred row, a grid, or classic rows by category.
- **Light that belongs to the app**: the focused card lights the wall behind it with its own colour,
  breathing slowly.
- **Flip clock** with hours and minutes, a thin seconds line and the date. Memory and weather at the bottom.
- **A wall, not a wallpaper**: a dark blue-grey Venetian-plaster texture with dust drifting through it.
  Or use your own image.
- Neutral whites at any hour, never a yellow cast. Themes: Graphite, Nord, Aurora, Amber, Pure black.

**Light and fast**
- Animations at **60 fps**, synced to the display.
- **70–80 MB** of memory in use; it lets go of what it doesn't need while you watch something else.
- Cold start in under a second. Pure Java, no frameworks, a ~300 KB APK.

**Private**
- No ads, no analytics, no accounts.
- The only network request is the weather, from [Open-Meteo](https://open-meteo.com) (no key, no
  sign-up).

**Made for Fire TV too**
- Fire OS doesn't let you change the home screen. Inicio ships a small helper, the **Doorman**
  (`Portero`), that takes over the moment Amazon's home appears: Home button, power on, leaving an app.
- **Calm** screensaver replaces Amazon's Ambient Experience.
- The remote's **APPS** button opens LTube, a personal YouTube client, when it's installed (making this
  configurable is on the list).

## Install

### Option A: Downloader (no computer needed)
1. Install **Downloader** (AFTVnews) from your TV's app store.
2. Allow it to install unknown apps (Settings → Privacy/Security → Unknown sources).
3. Open Downloader and enter:
   ```
   https://github.com/LarryRdz/inicio-launcher/releases/latest/download/inicio.apk
   ```
4. Install.

### Option B: USB stick
Download `inicio.apk` from [Releases](https://github.com/LarryRdz/inicio-launcher/releases/latest), copy it
to a USB stick and open it with a file manager on the TV.

### Option C: ADB
```
adb connect TV_IP:5555
adb install inicio.apk
```

### Make it your home screen
Press **Home**. If Android asks which launcher to use, pick **Inicio** → *Always*. If it doesn't ask
(common on Google TV and on Xiaomi with PatchWall):
```
adb shell cmd package set-home-activity dev.larry.inicio/.Home
```
Grant storage access the first time it asks, so your settings live in `/sdcard/Inicio/`.

### Fire TV extras
Fire OS ignores `set-home-activity`. Turn on the Doorman (an accessibility service that only watches
Amazon's home screen; it reads no keys and no content) and, if you like, the Calm screensaver:
```
adb shell pm grant dev.larry.inicio android.permission.READ_EXTERNAL_STORAGE
adb shell pm grant dev.larry.inicio android.permission.WRITE_EXTERNAL_STORAGE
adb shell settings put secure enabled_accessibility_services dev.larry.inicio/dev.larry.inicio.Portero
adb shell settings put secure accessibility_enabled 1
# optional: Calm instead of Amazon's Ambient Experience (reboot once afterwards)
adb shell settings put secure amazon_ambient_enabled 0
adb shell settings put secure screensaver_components dev.larry.inicio/.Calma
```
Reinstalling Inicio with `adb install` turns the Doorman off: run the two accessibility lines again.
For Calm, copy your photos (1920×1080 JPG) to `/sdcard/Inicio/fondos/`.

## Using it

| Remote | Action |
|---|---|
| **OK** | Open the app |
| **Hold OK** or **Menu** | App options: move, rename, hide |
| **Home** | Back to the top |
| **Up** to the header | **Customize** (theme, background, layout, card size, reflections, names) and system **Settings** |

Everything is saved in `/sdcard/Inicio/config.json` and reloads by itself when the file changes, so you
can also edit it from a computer (see [`config.ejemplo.json`](config.ejemplo.json)). Custom background:
copy an image to `/sdcard/Inicio/wallpaper.jpg` and choose *Background → Custom image*.

## Performance

Measured on a Fire TV Stick 4K Max (2nd gen, 1.7 GB RAM, 1080p60), warm, with `dumpsys gfxinfo`:

| | Result |
|---|---|
| Idle on the home screen | 60 fps, 0 % slow frames, p99 11 ms |
| Moving through the carousel | 0 % slow frames, p99 10 ms |
| Calm screensaver | 60 fps, 0 % slow frames, p99 5 ms |
| Memory (PSS) | 64–80 MB |
| Cold start | ~0.9 s |

The wall texture is rendered once and cached on disk; each frame only draws the wall, the light and the
dust.

## Build

Pure Java, no Gradle. `./build.sh` compiles inside Docker with aapt2, javac and d8 and writes
`out/inicio.apk`. It needs an Android SDK (platform 34, build-tools 34.0.0) in `../.sdk`.
`./deploy.sh` builds, installs and pre-compiles (AOT) on a TV (`TV=ip:port ./deploy.sh`).

If there is no `inicio.keystore`, a new signing key is generated. An APK signed with a different key
can't update the one from Releases: uninstall first.

## Going back

Uninstall Inicio, or set your previous launcher again:
```
adb shell cmd package set-home-activity <package>/<activity>
```
On Fire TV, turning off the Doorman is enough:
```
adb shell settings put secure enabled_accessibility_services null
```

## License

[MIT](LICENSE) © LarryRdz. Weather data by [Open-Meteo](https://open-meteo.com) (CC BY 4.0).
App names, logos and banners shown in the screenshots belong to their owners.
