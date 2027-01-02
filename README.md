# Super Recomp Ball Jr. - Wear OS, Android, Desktop & Web Port

[![CI](https://github.com/gusdslara/supermonkeyballjr-recomp/actions/workflows/ci.yml/badge.svg)](https://github.com/gusdslara/supermonkeyballjr-recomp/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/gusdslara/supermonkeyballjr-recomp?sort=semver)](https://github.com/gusdslara/supermonkeyballjr-recomp/releases/latest)
[![License: GPL-3.0](https://img.shields.io/badge/license-GPL--3.0-blue.svg)](LICENSE)
![Platforms](https://img.shields.io/badge/platforms-Wear%20OS%20%7C%20Android%20%7C%20Windows%20%7C%20Linux%20%7C%20macOS%20%7C%20iOS%20%7C%20Web-informational)
[![Listed on PlayPorted](https://playported.com/badge.svg)](https://playported.com/ports/4749-super-monkey-ball-jr/)
<a href="https://recompa.app/port/supermonkeyballjr-recomp/"><img src="https://recompa.app/badge-en.svg" alt="Available on Recompa" height="28"></a>
<a href="https://recomplauncher.com/game/supermonkeyballjr-recomp"><picture><source media="(prefers-color-scheme: dark)" srcset="https://recomplauncher.com/assets/press/launcher/badge-light.svg"><img alt="Get it on RecompLauncher" src="https://recomplauncher.com/assets/press/launcher/badge-dark.svg" height="28"></picture></a>
[![Listed on Greates Games Decompilations List](https://img.shields.io/badge/listed%20on-Greates%20Games%20Decompilations%20List-3361d6)](https://github.com/Carter54git/Greates-Games-Decompilations-List/blob/main/platforms/game-boy-advance.md)
[![Listed on Web Game Ports Catalog](https://img.shields.io/badge/listed%20on-Web%20Game%20Ports%20Catalog-3361d6)](https://github.com/Carter54git/Ultimate-Catalog-Of-Web-Game-Ports)
[![Listed on GamePort](https://img.shields.io/badge/listed%20on-GamePort-3361d6)](https://gameport.games/projects/github-com-gusdslara-supermonkeyballjr-recomp)
[![Listed on EmuNews](https://img.shields.io/badge/listed%20on-EmuNews-3361d6)](https://www.emunews.fr/emulators/supermonkeyballjr-recomp.html)

**Super Monkey Ball Jr.** (GBA, 2002, Realism/THQ) on **Wear OS smartwatches** with round displays, and also on Android phones, Windows, Linux, macOS, iOS and the web. A custom **SDL3** shell adds wrist-gyro tilt, a round lens and a HUD redrawn for the round screen.

This is an original project, not a fork, and it stands on other people's work: the recompiler comes from [FFTARecomp](https://github.com/Jorge262007/FFTARecomp) by Jorge Rios, built on [gba-recomp](https://github.com/JRickey/gba-recomp) by JRickey, and the desktop, iOS and web versions run on [mGBA](https://github.com/mgba-emu/mgba) by endrift. Full list in [Credits](#-credits--acknowledgments).

> **Bring your own ROM.** We do not host, include, send or link to ROMs or BIOS files. You need your own, legally obtained copy of Super Monkey Ball Jr. (GBA), and it stays on your device.

**How the game runs, by platform**

| Platform | How the game's code runs |
| :--- | :--- |
| Wear OS and Android | **Recompiled.** The app translates your ROM to native code on the device itself, 32-bit (Galaxy Watch) and 64-bit alike. On a slow device you can [compile it on a computer](#-build-with-your-own-rom-on-a-computer) instead. |
| Windows, Linux, macOS, iOS and web downloads | **Emulated.** The game runs on the mGBA core, inside the same shell. |
| Desktop or web [built by you with your ROM](#-phase-2-real-static-recompilation-desktop-and-web-from-your-rom) | **Recompiled** ahead of time. These builds contain game code, so we never publish them. |

**[Download the latest release](https://github.com/gusdslara/supermonkeyballjr-recomp/releases/latest)** · **[Play in the browser](https://gusdslara.github.io/supermonkeyballjr-recomp/)** (bring your own ROM)

> **Legal:** this project contains **no game data**. It is not affiliated with or endorsed by SEGA, THQ or Realism; Super Monkey Ball is a trademark of SEGA, and all trademarks belong to their owners. See [Legal](#%EF%B8%8F-legal).

---

## 📦 Download & Install

Every file is on the [Releases page](https://github.com/gusdslara/supermonkeyballjr-recomp/releases/latest), with a `SHA256SUMS` file to verify them (`sha256sum -c SHA256SUMS --ignore-missing`). No release carries the game or code made from it: each app asks for your own ROM.

| Platform | File | How to install |
| :--- | :--- | :--- |
| ⌚ Wear OS watch | `smbjr-<ver>-wearos.apk` | `adb connect <WATCH_IP>:<PORT>` then `adb install smbjr-<ver>-wearos.apk` (enable Wi-Fi debugging in the watch's Developer options). |
| 📲 Phone companion (optional) | `smbjr-<ver>-wearos-companion.apk` | Install on the paired phone; it sends your ROM to the watch over Wi-Fi or Bluetooth. Same package and signing key as the watch app. |
| 📱 Android 7+ phone / tablet | `smbjr-<ver>-android-phone.apk` | Open the APK on the phone (allow "install unknown apps"), or `adb install`. Pick your `.gba` on first launch. |
| 🪟 Windows 10/11 x64 | `smbjr-<ver>-windows-x86_64.zip` | Unzip, run `smbjr.exe`. SmartScreen may warn (unsigned): *More info > Run anyway*. |
| 🐧 Linux x86_64 | `smbjr-<ver>-linux-x86_64.AppImage` / `.tar.gz` | `chmod +x` the AppImage and run it, or extract the tarball and run `./smbjr`. |
| 🍎 macOS 11+ (Apple Silicon & Intel) | `smbjr-<ver>-macos-universal.zip` | Unzip and move the app to Applications. It is not notarized: right-click > **Open** the first time, or `xattr -dr com.apple.quarantine "Super Recomp Ball Jr.app"`. |
| 📱 iOS / iPadOS 14+ | `smbjr-<ver>-ios-unsigned.ipa` | Unsigned: sideload with [AltStore](https://altstore.io), [SideStore](https://sidestore.io) or Sideloadly (they sign it with your Apple ID), or install with TrollStore / on a jailbroken device. Share your `.gba` to the app, or copy it to *Files > On My iPhone > Recomp Ball Jr.*. |
| 🌐 Web | `smbjr-<ver>-web.zip` | [Play online](https://gusdslara.github.io/supermonkeyballjr-recomp/), or unzip and serve the folder with any static web server (`python3 -m http.server`). |

**Upgrading from an older build:** v1.0.0 is the first release signed with the project's release key. If you installed an earlier debug build of the watch, companion or phone app, uninstall it once before installing this one (Android refuses an update signed with a different key). The game save lives in the app folder, so back up `smbjr.sav` first if you want to keep it.

<p align="center">
  <img src="watch_smbjr_gyro_demo.png" alt="Super Monkey Ball Jr. on Wear OS - wrist gyro tilt and round lens" width="800">
</p>

### ⏱️ First start on Android and Wear OS
The first time, the app compiles the game: seconds on a phone, longer on a watch (a progress bar shows it). The result is kept, so the next starts are immediate. Code that only shows up later, such as a new stage, is compiled in the background while you play.

---

## 💻 Build with your own ROM on a computer
For a slow watch or phone: the computer does all the work and the game starts at once, with better optimized code.

1. `git clone --recursive https://github.com/gusdslara/supermonkeyballjr-recomp.git`
2. Put your own Super Monkey Ball Jr. `.gba` in that folder.
3. Run `./build-with-rom.sh`. The APKs appear in `personal/`.

`--target watch --abi armeabi-v7a` builds only what a Galaxy Watch needs, and `--install SERIAL` installs it (serial from `adb devices`). Needs Linux or macOS, JDK 17 or 21, the Android SDK (platform 34, CMake 3.22.1, NDK 28.2.13676358), Python 3, a C compiler and [Rust](https://rustup.rs) with its Android targets; the script says what is missing.

> ⚠️ A personal APK contains your ROM and code made from it. Keep it for yourself and do not publish it. It is signed with your debug key, so uninstall the public app first (this deletes its save), or pass your own key in `SMBJR_SIGNING`. It does not update itself.

---

## 🧭 Project Phases

### ✅ Phase 1: Native shell on the libmgba core
Where it started, and still what the desktop, iOS and web downloads use: the game's ARM7TDMI code runs on the **libmgba** core (MPL-2.0), which interprets the CPU and emulates the GBA hardware. Everything around the core is new code written for this port:
- an SDL3 shell that runs on Wear OS, Android, desktop and the web from a single C code base;
- a HUD read from the GBA sprite memory (OAM/VRAM) every frame and redrawn natively for round and wide screens;
- the round lens, the flat-menu frame and the widescreen smart-stretch;
- a single input layer (finger, wrist/phone gyro, gamepad, keyboard) that turns analog tilt into fine D-pad pulses (sigma-delta PWM);
- ROM import with validation (watch: Wi-Fi QR, the watch's own network or the companion phone app over Bluetooth; file picker on the phone; welcome screen picker + IndexedDB on the web) and EEPROM saves.

### ✅ Phase 3: Recompilation on the device (Android and Wear OS, since v1.0.6)
There is no mGBA in the Android apps. `src/emu_recomp.c` runs on `librecomp_gba.so`, the recompiler shared with [FFTARecomp](https://github.com/gusdslara/FFTARecomp-wearOS) (`externals/gba-recomp`): it analyzes the ROM, writes C and compiles it with TinyCC inside the app, for arm64-v8a, armeabi-v7a and x86_64. RAM code (the 3D renderer) is guarded by its contents, and each overlay keeps its own translation. Picture, sound, DMA and timers are the recompiler's own runtime, written in Rust.

It is not cycle-exact: interrupts are taken between blocks, so frames can differ from mGBA by small timing differences. Code never seen before is interpreted until its translation is ready (about 2 instructions per frame once a stage is running). Every 600 frames the log shows `perf:` with the time per frame and how much was still interpreted.

**What was tested:** the recompiler ran the real ROM for 1,800 frames with identical picture hashes on x86-64 and on 32-bit ARM (ARM under qemu, on a computer). A long play session of the current release on a physical watch is not on record yet; if something misbehaves, please open an issue with your device model.

### ✅ Phase 2: Real static recompilation (desktop and web, from your ROM)
In a build made with your ROM the game is no longer interpreted. Every instruction of Super Monkey Ball Jr. is translated **ahead of time** into C and compiled by each platform's own compiler (MinGW/GCC/Clang on desktop, Emscripten for the web), so the game runs as native x86-64, ARM64 or WebAssembly code.

**How it works**
- **`tools/recomp/recomp.py`** reads your ROM at build time and finds the code by recursive descent from the entry point, code pointers in literal pools and pointer tables, and the entry points learned at runtime (`entries.txt`). About 101,100 instructions are translated.
- Each contiguous block of code becomes one C function. Every guest instruction becomes straight-line C with its opcode fields as constants, branches inside a block become `goto`s, and calls/returns go through a small address dispatcher.
- The instruction semantics are mGBA's reference implementation (`isa-thumb.c` / `isa-arm.c`, MPL-2.0), turned into always-inline functions. The compiler folds the decoding away, and the recompiled code stays **cycle-exact** with the interpreter, so interrupts, timers and DMA happen at exactly the same instruction.
- **RAM code:** the 3D renderer is ARM code that the game unpacks (LZ77) into IWRAM, in several overlays that replace each other between scenes. Each overlay is recompiled from its LZ77 stream in the ROM, and a guard checks the live bytes before a block runs, so the matching overlay is always the one that executes. The boot-time copies to IWRAM and mGBA's HLE BIOS (the interrupt dispatcher) are recompiled the same way.
- The GBA hardware (video, sound, DMA, timers, interrupts, EEPROM) stays as a runtime library, the same split every console recompilation uses. In this phase that runtime is mGBA's hardware layer.

**How it is verified**
- **Coverage:** any address without native code falls back to the interpreter and is counted. `--misses FILE` writes them out, and `tools/recomp/learn.py` turns them into new entry points and RAM-code sources (`ramcode.txt`). Both files hold addresses only, never game bytes.
- **Equivalence:** `--hashlog FILE` writes a hash of the framebuffer + EWRAM + IWRAM after every frame. The same autoplay run with and without `--interp` must give identical files.
- Current result on the 3,600-frame autoplay (boot, menus, stage play): **100% native: 0 interpreted instructions, 0 guard misses, per-frame hashes identical to the interpreter.**

**Verified on:** x86-64 desktop (20,000 frames, 0 interpreted, hashes identical to the interpreter) and WebAssembly (Chromium). Android used this path before v1.0.6 and now uses Phase 3. Every run logs `recomp: 101098 native instructions`.

**Building it**
```bash
cmake -S . -B build/rc -G Ninja -DCMAKE_BUILD_TYPE=Release -DSMBJR_ROM="path/Super Monkey Ball Jr. (USA).gba"
cmake --build build/rc
./build/rc/smbjr rom.gba            # F10 switches between native code and the interpreter
```
Without a ROM at build time you get the Phase 1 shell. The generated C is derived from the game, so it is **never committed or distributed**: you produce it from your own ROM. A build from another ROM revision detects the mismatch and uses the interpreter.

> ⚠️ A build made with `SMBJR_ROM` (`.exe` or `.wasm`) contains code translated from the game. Keep it for yourself: do not upload it to a store, a release page or a public web host. The published releases and the public web build are the interpreter-only shell, which asks each player for their own ROM.

### 🔭 Next phases
- **Phase 2b, leaner native code:** drop the per-instruction pipeline bookkeeping where it is provably unused, keep registers in locals across a block, and link known call targets directly instead of through the dispatcher.
- **Phase 4, native analog input:** patch the recompiled input routine so tilt reaches the game as a real analog value instead of D-pad pulses.
- **Phase 5, native renderer:** replace the game's software 3D rasterizer with a native one for high resolution, true widescreen and 60 fps.

---

## ⌚ What We Ported & Built for Wear OS

- **🤚 Wrist Gyro Tilt**: Roll the monkey by tilting your wrist, holding the watch the way you look at the time. The neutral pose is calibrated automatically at the start of every stage.
- **👆 Finger Stick**: Drag anywhere to steer; the anchor follows your thumb. In gyro mode the finger adds on top of the tilt for fine corrections.
- **🎮 One Simple `M` Button**: **Tap `M`** to switch **Finger ↔ Gyro**. **Hold `M`** to recalibrate the wrist's neutral pose ("Calibrado").
- **🔵 Round Lens In-Stage**: During play, the 3D stage fills the whole disc. The core around the ball is a plain, undistorted zoom, and only the outer band is compressed so the frame border meets the rim.
- **📄 Flat Menus**: Menus and 2D screens are never bent. The whole frame is the largest 3:2 picture that fits the glass, with full-size buttons in the free caps around it. The switch between the flat frame and the lens is animated and seamless.
- **📊 Native Round HUD**: HUD sprites are read from OAM each frame, the game's own sprite layer is hidden, and the HUD is redrawn for the round screen:
  - the timer bomb and fuse curve along the top rim;
  - SCORE / lives, BANANA(S) and FLOOR sit upright near the edge;
  - center messages (GO!, GOAL!) go through the same lens as the stage;
  - the result screens never overlap.
- **🎯 Rim Buttons**:
  - **In menus**, the buttons are full-size and placed around the picture: **`L` / `M` / `R`** on the top cap, and **`A` / `START` / `SELECT` / `B`** at the bottom.
  - **In-stage**, they shrink to a thin band on the rim at the same angles, so the center stays free for the swipe. They dim after 4 s without a touch.
- **⌚ Rotary Crown / Bezel**: Adjusts the lens strength (0 = whole flat frame in-stage too). The watch **back** button is `START` (pause).
- **🕹️ Analog → D-pad PWM (sigma-delta)**: A small tilt gives a small push, just like an analog stick.
- **📲 Wi-Fi ROM Transfer (QR Code)**: The watch shows a QR code: scan it with your phone and send your `.gba` over Wi-Fi. The ROM is validated (title `MONKEYBALLJR`, code `ALUE`), imported, and the upload copy is deleted right away.
- **🔒 Portrait Lock**: The game never rotates on the watch.
- **💾 Saves**: EEPROM (8 KB) persists in `smbjr.sav` in the app folder.

### Unified Controls on Every Platform
| Source | Details |
| :--- | :--- |
| Finger (swipe) | Anchor follows the thumb (gen1recomp-style trail stick) |
| Gyro / accelerometer | Watch, phone, web and **gamepads with motion sensors** (DualSense, Switch Pro…) |
| Gyro + finger | Both added together |
| Gamepad | Analog + D-pad + buttons (SDL3) |
| Keyboard | Arrows/WASD, Z = A, X = B, Enter = Start, Backspace = Select, Q/E = L/R |

---

## 🚀 How to Build & Install for Wear OS

### 0. Get the code
```bash
git clone --recursive https://github.com/gusdslara/supermonkeyballjr-recomp.git
# already cloned? git submodule update --init
```
mGBA 0.10.5 (desktop and web), SDL 3.4.10 and the recompiler are git submodules in `externals/`. The Android build also compiles the recompiler: it needs Python 3, a C compiler and [Rust](https://rustup.rs) with `rustup target add aarch64-linux-android armv7-linux-androideabi x86_64-linux-android`. The web build applies `patches/mgba-emscripten-no-pthreads.patch` to mGBA by itself.

### 1. Build the Wear OS APK
```bash
cd android
./gradlew :wear:assembleDebug
```
Output APK:
`android/wear/build/outputs/apk/debug/wear-debug.apk`

Use JDK 17/21 (for example, set `JAVA_HOME` to Android Studio's `jbr`). ABIs: armeabi-v7a (Galaxy Watch), arm64-v8a, x86_64 (emulator).

Release builds (`assembleRelease`) are signed with your own key when you pass `-PsmbjrSigning=/path/to/release.properties` (keys `storeFile`, `storePassword`, `keyAlias`, `keyPassword`); without it they fall back to the debug key. Keep the keystore outside the repository. The watch app and the companion app must be signed with the same key.

### 2. Install on your Smartwatch via ADB Wi-Fi
```bash
adb connect <WATCH_IP>:<PORT>
adb install -r android/wear/build/outputs/apk/debug/wear-debug.apk
```

### 3. ROM Setup
Open the app on the watch: it shows the transfer screen. Any of these works, no internet needed:

| Route | How | Speed |
| :--- | :--- | :--- |
| **Wi-Fi** | Phone/PC on the same Wi-Fi as the watch (the router needs no internet): scan the QR or type the address, pick your `.gba`. | Fastest |
| **Watch network** | No router around: long-press the QR (or tap when there is no Wi-Fi). The watch opens its own network: scan QR 1 to join, tap, scan QR 2 to open the page. Not every watch supports it. | Fast |
| **Bluetooth** | Install the companion phone app (`android/companion`, same package as the watch app, signed with the same key) and pick the ROM there. It uses Wi-Fi by itself when it can reach the watch, otherwise Bluetooth. | Slower, fine for a 4 MB ROM |

The watch validates the ROM (title `MONKEYBALLJR`), imports it into private storage and deletes the uploaded copy. Keep the app on screen during the transfer (Wear OS blocks the network for background apps).

**No build ever contains a ROM** (debug or release). For development, `adb push` your `.gba` into `/sdcard/Android/data/com.wearosports.smbjr.wear/files/`.

---

## 📱 Building for Android Phones / Tablets

```bash
cd android
./gradlew :app:assembleDebug
```
Output APK: `android/app/build/outputs/apk/debug/app-debug.apk`

On the phone, the app opens the system file picker for the ROM. Only Super Monkey Ball Jr. ROMs (any region) are accepted; another file is refused and the current ROM is kept. To switch ROMs later, long-press the app icon > **Trocar ROM**. In landscape it combines touch, a gyro that accounts for screen orientation, and Bluetooth/USB controllers. The touch overlay hides while a controller is in use.

Rectangular screens pick the layout by aspect ratio:
- up to about 1.6:1, the original **3:2** picture;
- up to 2.4:1 (21:9), **widescreen smart-stretch**, where the center stays 1:1 and only the sides stretch;
- beyond that (32:9), side bars.

The native HUD follows the real corners of the visible area.

---

## 🖥️ Desktop Build (Windows/MinGW, Linux, macOS)

```bash
cmake -S . -B build/desktop -G Ninja -DCMAKE_BUILD_TYPE=Release
cmake --build build/desktop
# Windows .exe from Linux (MinGW-w64):
cmake -S . -B build/win -G Ninja -DCMAKE_BUILD_TYPE=Release -DCMAKE_TOOLCHAIN_FILE=cmake/mingw-w64-x86_64.cmake
# macOS universal .app:
cmake -S . -B build/mac -G Ninja -DCMAKE_BUILD_TYPE=Release -DCMAKE_OSX_ARCHITECTURES="arm64;x86_64"
# iOS .app (Xcode); CI zips it into an unsigned .ipa:
cmake -S . -B build/ios -G Xcode -DCMAKE_SYSTEM_NAME=iOS -DCMAKE_OSX_ARCHITECTURES=arm64
cmake --build build/ios --config Release -- -sdk iphoneos CODE_SIGNING_ALLOWED=NO
./build/desktop/smbjr "path/Super Monkey Ball Jr. (USA).gba"
./build/desktop/smbjr rom.gba --round --size 432x432   # simulates a round watch
./build/desktop/smbjr rom.gba --test 3600              # autoplay + screenshots in shots/
```
**Choosing the ROM:** started without a path, the window asks for the ROM: click it (or press Ctrl+O) to open the file dialog, or drag the `.gba` onto the window. The file is validated and copied to the user folder (`%APPDATA%/wearosports/smbjr/rom.gba` on Windows), so the next launch starts straight into the game. Ctrl+O swaps the ROM at any time.

**Options:**
- `--size WxH` (for example `2560x1080` ultrawide)
- `--touch` (shows the phone overlay)
- `--smooth`

**Shortcuts:**

| Key | Action |
| :--- | :--- |
| F1 | Control mode |
| F2 | Calibrate |
| F3 | Round: lens on/off; rectangular: 3:2 / widescreen / zoom |
| F4 | Overlay |
| F5 / F7 | Save / load state |
| F6 | Filter |
| F8 | PWM |
| F9 | Debug |
| Ctrl+O | Choose / swap ROM |
| Tab | Turbo |
| P | Pause |
| F11 | Fullscreen |

---

## 🌐 Web Build (WebAssembly)

```bash
source <emsdk>/emsdk_env.sh
emcmake cmake -S . -B build/web -G Ninja -DCMAKE_BUILD_TYPE=Release
cmake --build build/web
python -m http.server 8090 --directory build/web    # open http://localhost:8090/smbjr.html
```
- **Hosting:** single-threaded (no SharedArrayBuffer/COOP-COEP), so it runs on any static host (GitHub Pages, Netlify…). About 1.5 MB of WASM.
- **Top bar:**
  - **Load ROM:** pick the `.gba` (or drag it onto the page). Only Super Monkey Ball Jr. is accepted; it is stored only in your browser's IndexedDB and loads by itself next time. Picking another file swaps it.
  - **Gyro:** asks for motion permission on iOS.
  - **Calibrate.**
  - **Fullscreen:** locks landscape on phones.
- **Saves:** EEPROM saves persist in IndexedDB.
- **Input:** touch, mouse, keyboard and the Gamepad API. The gyro comes from `devicemotion`, with screen-orientation correction.
- **Debug:** `?sw=1` switches to the software renderer and a timer loop, for automated canvas captures.

---

## 🗂️ Project Structure
```
src/main.c     SDL3 loop (callbacks), audio, hotkeys, --test mode
src/emu_recomp.c  the game on the recompiler (Android, Wear OS)
src/emu.c      the game on libmgba (desktop, iOS, web)
src/input.c    touch/gyro/gamepad/keyboard -> analog -> D-pad PWM, calibration
src/view.c     round lens, flat menus, widescreen, native HUD, overlay, toasts
src/sprites.c  GBA sprite decoder (OAM/VRAM) -> RGBA HUD layers
src/hud.c      SMB Jr HUD groups, OAM detection
src/recomp/    static recompilation runtime: dispatcher, RAM-code guards, coverage, miss log
tools/recomp/  recomp.py (ARM/Thumb -> C), learn.py (runtime misses -> entries), entries.txt, ramcode.txt
web/shell.html web page (ROM, gyro, fullscreen, IndexedDB)
android/       :wear and :app + common/ (LauncherActivity, GameActivity, RomStore, RomInbox QR transfer)
externals/     gba-recomp (recompiler), mgba 0.10.5, SDL 3.4.10 (git submodules)
patches/       mGBA patch for the single-threaded web build
res/           icons, Windows .rc, Apple Info.plist templates, Linux .desktop
cmake/         MinGW-w64 cross toolchain
.github/       CI (every platform) and the tag-triggered release workflow
```

---

## 📜 Credits & Acknowledgments

- Original game by **Realism** and **THQ** (2002). Super Monkey Ball is a trademark of SEGA. Use only your own legally owned copy.
- Android recompiler: [FFTARecomp](https://github.com/Jorge262007/FFTARecomp) by Jorge Rios (MIT), through our [Wear OS fork](https://github.com/gusdslara/FFTARecomp-wearOS), built on [gba-recomp](https://github.com/JRickey/gba-recomp) by JRickey (MIT or Apache-2.0), with [TinyCC](https://github.com/TinyCC/tinycc) (LGPL-2.1-or-later).
- Desktop, iOS and web core: [mGBA](https://github.com/mgba-emu/mgba) by endrift (MPL-2.0).
- Powered by [SDL3](https://github.com/libsdl-org/SDL) (zlib) and [ZXing](https://github.com/zxing/zxing) for the QR code (Apache-2.0).
- Trail-stick design inspired by [Gen1Recomp](https://github.com/bryanthaboi/gen1recomp).
- App icon: artwork supplied by the project owner (`android/icon-source.png`); `python android/make_icons.py` regenerates every Android, web, desktop, macOS and iOS size from it.
- Web build: [Emscripten](https://emscripten.org) (MIT/NCSA). Linux AppImage: [linuxdeploy](https://github.com/linuxdeploy/linuxdeploy).
- Approach inspired by the GBA static recompilation work of [gbarecomp](https://github.com/mstan/gbarecomp) and the wider console recompilation community (N64Recomp and friends); no code from them is used.

---

## ⚖️ Legal

- This repository and its releases contain **no ROM, BIOS or asset extracted from the game**. Every build asks the player for their own copy, validates it, and keeps it on the device only.
- You must own a legal copy of Super Monkey Ball Jr. (GBA) to use this software. Do not ask for ROMs in issues.
- Builds you make with `build-with-rom.sh` or `SMBJR_ROM` contain code statically recompiled from your copy of the game: they are for your own use and require that same legally obtained copy. Do not redistribute them.
- Not affiliated with, endorsed or sponsored by SEGA, THQ, Realism or Nintendo. Super Monkey Ball is a trademark of SEGA; Game Boy Advance is a trademark of Nintendo. All trademarks belong to their respective owners.

## 📄 License

The code in this repository is licensed under the [GNU GPL v3.0](LICENSE). Bundled third-party code keeps its own license: mGBA (MPL-2.0), the recompiler (MIT, with gba-recomp parts under MIT or Apache-2.0), TinyCC (LGPL-2.1-or-later), SDL3 (zlib), ZXing (Apache-2.0).
