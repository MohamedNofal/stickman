# Stickman

<img src="art/icon-512.png" width="96" align="right" alt="icon">

[![Total Downloads](https://img.shields.io/github/downloads/MohamedNofal/stickman/total?style=flat-square&color=f5a623&label=downloads)](https://github.com/MohamedNofal/stickman/releases)
[![Latest Release](https://img.shields.io/github/v/release/MohamedNofal/stickman?style=flat-square&color=43a047)](https://github.com/MohamedNofal/stickman/releases/latest)
[![Platforms](https://img.shields.io/badge/platforms-Android%20TV%20%C2%B7%20Google%20TV%20%C2%B7%20Fire%20TV-2b2219?style=flat-square)](https://github.com/MohamedNofal/stickman/releases/latest)
[![Google Play Beta](https://img.shields.io/badge/Google%20Play-Closed%20Beta-414141?style=flat-square&logo=google-play&logoColor=white)](https://mohamednofal.github.io/stickman/)

A no-root power remote and TV manager for **Android TV, Google TV, and Amazon Fire TV** (dual-ABI `arm64-v8a` + `armeabi-v7a`: NVIDIA SHIELD TV, Chromecast with Google TV, Google TV Streamer, Walmart onn. 4K / 4K Pro, Xiaomi Mi Box / TV Box S, Sony / TCL / Hisense Google TV, and all Fire TV Sticks & Cubes).

> If Stickman helps on your TV, please drop a ⭐ on GitHub! *(Stars were recently reset after an accidental visibility toggle — release download counts remain intact at 2.8k+.)*

- **Remap any remote button** to any app or action: press, double press and hold, and per-app button sets. Built-in layouts for **Fire TV, Google TV, NVIDIA SHIELD TV, Walmart onn., and generic Android TV** remotes, plus Listen mode for learning any extra key. The original action never fires and the new one is instant, with no 5-second delay and no home screen flash.
- **No root, no computer.** On Android TV, NVIDIA SHIELD, Google TV, and rooted devices Stickman connects directly via local ADB (or `su`) with zero VPN needed; on unrooted Fire TV it automatically falls back to a tiny local self-ADB bridge.
- **Makes your TV faster & lighter:** live RAM treemap, one-tap Boost, Lean memory limits, buffering diagnostics, and reversible debloat for both Fire OS and Android TV / Google TV — everything can be undone.
- **Exclusive features:** built-in **Xbox Cloud Gaming 10-foot TV mode** (with direct **Jump to GTA VI** shortcut) and **official YouTube TV Adblock + SponsorBlock** (no root; optional [$4 one-time unlock](https://stickman-pay.m7md-7amdi.workers.dev/)).

Tested on Fire TV Stick 4K Max (Fire OS 8) and engineered for both 64-bit (`arm64-v8a`) and 32-bit (`armeabi-v7a`) Android TV / Google TV devices.

**Fire OS 5, 6 and 7 (older sticks): compatibility mode, work in progress.** These versions do not let an app create a virtual remote, so Stickman replays the buttons itself instead (the Status page shows "compatibility mode"). Fire OS 5 also lacks the basic command-line tools Stickman's setup needs, so from 1.9.5 the app brings its own (toybox). Tested on plain Android 5.1, 7.1 and 9 emulators, not on real Fire OS 5/6/7 hardware, so Amazon-specific behaviour is unverified; on Fire OS 5 the connection to the stick itself is untested. Several Speed, Debloat and Privacy features need newer Fire OS versions and do nothing on older ones. If you have one of these sticks, reports are very welcome.

**Using a VPN app too?** On Android TV, NVIDIA SHIELD, Google TV, and rooted devices Stickman runs ADB commands directly without touching your VPN at all. On unrooted Fire TV sticks, your remapped buttons keep working with another VPN connected — Stickman only needs its own bridge for a few seconds when starting after boot or applying a change, and asks before disconnecting yours.

## Screenshots

| Remote | Tasks |
|---|---|
| ![Remote](docs/screenshots/remote.png) | ![Tasks](docs/screenshots/tasks.png) |
| **Speed** | **Debloat** |
| ![Speed](docs/screenshots/speed.png) | ![Debloat](docs/screenshots/debloat.png) |

## Features

- **Remote**: press, double press and hold, different buttons inside one app, presets for Fire TV, Google TV, NVIDIA SHIELD TV, Walmart onn., and generic Android TV remotes, and learning for unknown buttons. Any button can open an app, act as another key, or run an action: Boost, sleep timer, screen off, screenshot, media controls, close the current app.
- **Mouse pointer**: arrows move a pointer, OK clicks, Rewind / Fast-forward scroll, Back leaves. Switch it on from the Remote page or put it on a button. On Android 7+ / Fire OS 7 & 8 it is Android's own pointer; on Fire OS 5 & 6 Stickman draws it and taps for it.
- **Tasks**: a live map of running apps sized by RAM, with End, Always kill and Protect.
- **Exclusive Features**:
  - **Xbox Cloud Gaming 10-foot TV mode**: full-screen in-app WebView with a one-tap reversible Samsung Tizen TV compatibility toggle so Xbox Cloud Gaming serves its television layout on your TV, plus a direct **Jump to GTA VI** shortcut.
  - **Official YouTube TV Adblock + SponsorBlock** *(optional [$4 one-time unlock](https://stickman-pay.m7md-7amdi.workers.dev/), works offline forever)*: removes ads and auto-skips SponsorBlock segments inside the official YouTube for TV app (`com.google.android.youtube.tv`) on-device, with no root required.
- **Apps**: install, update and uninstall apps without the usual prompts. Pick from a hand-picked catalogue of 55 apps (Kodi, VLC, SmartTube, Stremio, Jellyfin, launchers, emulators, IPTV players, VPNs and more; store-only apps open Amazon Appstore on Fire TV or Google Play on Android TV), or type a Downloader code, a link or a GitHub project; Stickman shows what the file really is before it installs it. Apps installed this way update themselves while the TV is asleep.
- **Speed**:
  - Boost and auto-close.
  - Use recommended settings: one press applies the sensible defaults (Lean memory Balanced, background CPU limit, deep sleep, fewer wake-ups, trim when the TV sleeps).
  - **Trim**: every app that isn't in front gives back the memory it doesn't need, nothing is closed; also automatically when the TV sleeps or on a timer.
  - **Lean memory**: Android keeps fewer idle apps in memory and compresses the rest.
  - **Background CPU limit**: a background app that keeps hogging the CPU is closed by Android within a minute.
  - **Fewer wake-ups**: repeating alarms at most every 15 minutes, two background jobs at a time.
  - **Deep sleep** while the TV is off.
  - **Keep asleep / Starve** any app, picked from your apps, system services, apps that **start at boot**, or apps that actually **ran in the background** over the last 3 hours.
- **Debloat**:
  - Curated, safe, reversible extras lists for **Fire TV** (~37 Amazon extras) and **Android TV / Google TV** (strictly protecting Home launchers, Play Store/Services, Cast, Settings, and Shield pairing), with one-press Disable all and instant undo.
  - **Free up space**: removes downloaded updates from disabled apps.
  - **Clear app caches** and trim storage.
  - **Check after an update**: switches off again anything an update turned back on.
  - **Uninstall Amazon apps** & **Freeze updates (OTA)** on Fire TV: suspends Fire OS's protected updater until you unfreeze (re-applied at boot; Appstore updates unaffected).
- **Sleep**: sleep timer with fade, screen off with audio on, stay awake while media plays, HDMI-CEC switch.
- **Privacy**: ad-blocking private DNS that switches itself off if the internet breaks, limit ads and tracking, a location switch, and **Quiet telemetry** on Fire OS.
- **Shortcuts** to stock Android TV (`android.settings.*`) or hidden Amazon settings, and a **Status** page with RAM, CPU temperature, storage, Ethernet/Wi-Fi, buffering checks, and live daemon logs.
- **Updates itself** (from 1.9): checks GitHub for new releases and can update automatically while the TV is asleep. Only this repository's releases are used, and Android refuses any APK not signed like the installed one.

## Install

### Google Play Closed Beta (Android TV & Google TV)
Want to test the **Google Play Edition** (`com.clean.stickman.play` — lightweight remote remapper, live Task Manager, Speed optimizer, Sleep timer, Shortcuts & Health diagnostics) and help unlock public Play Store launch?

1. **Join the open testers Google Group** (using the same Google account as your TV):
   👉 **[Join Stickman Android TV Testers](https://groups.google.com/g/stickman-tv-testers)**
2. **Opt in to the Google Play test** (click *Become a tester*):
   👉 **[Opt in on Google Play (Web)](https://play.google.com/apps/testing/com.clean.stickman.play)**
3. **Install on your TV / Android device:**
   👉 **[Open in Google Play Store](https://play.google.com/store/apps/details?id=com.clean.stickman.play)**

Or share the standalone testing page: **[mohamednofal.github.io/stickman](https://mohamednofal.github.io/stickman/)** · Feedback & bug reports: **[GitHub Issues](https://github.com/MohamedNofal/stickman/issues)**.

### Download APK (Fire TV, Android TV & Google TV)
Direct link (for **Downloader** code **`6684947`** or any TV browser):
`https://github.com/MohamedNofal/stickman/releases/latest/download/stickman.apk`

### On Amazon Fire TV
1. **Settings → My Fire TV → About**: press OK on the device name 7 times to unlock Developer options.
2. **Developer options**: turn on **ADB debugging**, and allow **Downloader** to install unknown apps.
3. Install `stickman.apk`, open Stickman, and tick **Always allow** on "Allow USB debugging?" (no VPN permission needed when local ADB is allowed).

### On Android TV & Google TV (SHIELD, Chromecast, Google TV Streamer, onn., Xiaomi, Sony/TCL/Hisense)
1. **Settings → System → About**: press OK on **Android TV OS build** 7 times to unlock Developer options.
2. **Developer options**: turn on **USB debugging** (and **Network debugging** on NVIDIA SHIELD TV).
   - *Android TV 12–14 boxes that randomize Wireless debugging ports:* enable **Wireless debugging** and run `adb tcpip 5555` once from a PC/phone after pairing (or set a custom port under **Settings → Fixes → ADB port** inside Stickman).
3. Install `stickman.apk`, open Stickman, and tick **Always allow** on "Allow USB debugging?" (no VPN permission needed when local ADB is allowed).

Keep ADB debugging on: Stickman talks to the TV's own debugging service. From 1.9 on, Stickman updates itself; you only install by hand once.

## Safety

- **Emergency release:** hold **Back for 10 s**.
- Stickman never touches the launcher, Settings, Play Services, Cast, remote services, or whatever is playing. On Fire TV, the system updater is only touched by the opt-in **Freeze updates (OTA)**.
- Every change is recorded. **Settings → Undo everything** turns Stickman off and puts your TV back the way it was; **Restore defaults** puts your TV back while keeping Stickman on. The record survives an uninstall, so a reinstall can still restore.

## Support

Get the [Stickman Supporter Pass](https://stickman-pay.m7md-7amdi.workers.dev/) for a one-time payment of $4 to unlock Adblock and SponsorBlock in the official YouTube TV app.

You can also support Stickman on Ko-fi.

<a href="https://ko-fi.com/stickmantv"><img src="https://storage.ko-fi.com/cdn/kofi2.png?v=3" alt="Support Stickman on Ko-fi" height="44"></a>

## More

- How it works (VPN self-ADB, remapd, stickd) and how to build it: [docs/how-it-works.md](docs/how-it-works.md)
- MIT licence. Icon credits: [art/SOURCE.md](art/SOURCE.md)
