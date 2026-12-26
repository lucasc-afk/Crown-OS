<p align="center">
  <img src="docs/crown-os-poster.png" alt="CROWN OS — The Complete Android TV System" width="100%" />
</p>

<h1 align="center">CROWN OS</h1>

<p align="center">
  <strong>A custom, lightweight Android TV OS hub combining Nuvio VOD & native Media3 IPTV — built for effortless TV remote control.</strong>
</p>

<p align="center">
  <a href="https://github.com/lucasc-afk/Crown-OS/releases/latest">
    <img src="https://img.shields.io/github/v/release/lucasc-afk/Crown-OS?style=for-the-badge&color=38BDF8&labelColor=0D1524" alt="Latest Release" />
  </a>
  <img src="https://img.shields.io/badge/Android%20TV-API%2024%2B-34D399?style=for-the-badge&logo=android&logoColor=white&labelColor=0D1524" alt="Android TV API 24+" />
  <img src="https://img.shields.io/badge/Jetpack%20Compose-TV%20Material%203-63C7FF?style=for-the-badge&logo=jetpackcompose&logoColor=white&labelColor=0D1524" alt="Jetpack Compose" />
  <img src="https://img.shields.io/badge/Media3-ExoPlayer-3B82F6?style=for-the-badge&labelColor=0D1524" alt="Media3 ExoPlayer" />
</p>

---

## Overview

**CROWN OS** transforms [NuvioTV](https://github.com/NuvioMedia/NuvioTV) into a unified, living-room-ready **Android TV operating hub**. Built with clean modular isolation (`com.nuvio.tv.crownos` and `com.nuvio.tv.iptv`), it pairs full-featured Nuvio Movies, Series, and Anime streaming with a fast, native **Media3 (ExoPlayer) IPTV Live TV** engine, a real installed **TV App Drawer**, and **System Tools** — all engineered for 60 FPS responsiveness on low-RAM Android TVs such as Blaupunkt 55" Android TV displays.

---

## Key Features

- **Seamless Nuvio VOD Integration**
  - Launch directly into the full NuvioTV Movies, Series & Anime experience from the home hero card, and press **Back** to return cleanly to CROWN OS Home.
  - **Lazy Background Startup:** Heavy Nuvio background services (`PluginRuntime`, `AndroidTvChannelSync`, `ServerUserStateProjection`) are never initialized while staying on the CROWN OS Home screen.

- **Built-in Native IPTV with M3U & Smart Categories**
  - Powered directly by the project's native **Media3 (ExoPlayer)** & **OkHttp** stack (supports HLS `.m3u8`, custom `#EXTVLCOPT:http-user-agent`, and `Referer` headers).
  - **Out-of-the-Box Australian Live TV:** Bundles `assets/au.m3u`, automatically parsed in the background (`Dispatchers.IO`) into local **SQLite (WAL)** storage under the dedicated **`澳洲`** category on first launch.
  - **Full M3U Source Manager:** Add remote M3U URLs or import local `.m3u` / `.m3u8` files, organize categories, search channels, manage **Favorites** & **Recently Watched**, and refresh/delete multiple playlists.
  - **Hardware Decoder Safety:** Strictly calls `player.release()` whenever exiting playback to prevent codec/memory leaks on Android TV.

- **100% D-Pad Remote Navigation**
  - Every card, tab, category, channel row, modal, and player control is designed for standard TV remotes (**Up / Down / Left / Right / OK / Back**) with crisp ice-blue focus rings and tactile scale feedback.
  - Fullscreen Live TV supports **Up / Down** instant channel zapping and **OK / Enter** quick channel switcher drawer.

- **Lightweight & Performance-Optimized for Low-RAM Android TVs**
  - Zero GPU-heavy live blur (`RenderEffect` / real-time glassmorphism) on the launcher; uses pure static dark gradients, size-capped Coil logo decoding, and Release-mode Compose compilation (R8-ready).

- **Native TV App Drawer & Real System Tools**
  - **TV Apps:** Queries Android `PackageManager` (`CATEGORY_LEANBACK_LAUNCHER` & `CATEGORY_LAUNCHER`) to display real installed apps and icons and launch them directly.
  - **System Tools:** Displays real internal storage (`StatFs`), real RAM (`ActivityManager`), real app cache size (`cacheDir`) with **one-click cache cleanup**, live Wi-Fi / Ethernet status (`ConnectivityManager`), and a direct shortcut to Android System Settings (`Settings.ACTION_SETTINGS`).

---

## Live IPv4 IPTV Playlist Coverage

CROWN OS automatically fetches the pure-IPv4 merged playlist maintained daily via GitHub Actions at:
`https://raw.githubusercontent.com/lucasc-afk/Crown-OS/main/playlists/crown_ipv4.m3u8`

<!-- IPTV_STATS_START -->
_Last auto-updated: **2026-12-26 09:15 UTC** · Pure IPv4 only (`1` IPv6 filtered, `981` duplicate URLs removed)_

| Region (`group-title`) | Channels |
| :--- | ---: |
| 中國大陸 | 401 |
| 台灣 | 50 |
| 澳洲 | 96 |
| 紐西蘭 | 45 |
| 美國 | 1,575 |
| 英國 | 298 |
| 加拿大 | 247 |
| 日本 | 31 |
| 韓國 | 95 |
| 以色列 | 112 |
| 體育／網球 | 428 |
| **Total** | **3,378** |
<!-- IPTV_STATS_END -->

---

## Installation Guide

### Option 1: Install via Downloader by AFTVnews (Recommended for Android TV)

1. On your Android TV (e.g., Blaupunkt Android TV), install **Downloader by AFTVnews** from the Google Play Store.
2. Enable **Install unknown apps** for **Downloader** under `Settings → Apps → Special app access → Install unknown apps`.
3. Open **Downloader** and enter the direct APK link from the [v1.0 Release](https://github.com/lucasc-afk/Crown-OS/releases/tag/v1.0) (or your short numeric code generated via [go.aftvnews.com](https://go.aftvnews.com)):
   ```text
   https://github.com/lucasc-afk/Crown-OS/releases/download/v1.0/CROWN-OS-release.apk
   ```
4. Once downloaded, click **Install** and launch **CROWN OS** directly from your Android TV Apps row.

> **Note:** If you previously installed an upstream NuvioTV APK signed with a different key (`com.nuvio.tv`), uninstall it first before installing `CROWN-OS-release.apk`.

### Option 2: Install via USB Drive

1. Download `CROWN-OS-release.apk` from the [Releases](https://github.com/lucasc-afk/Crown-OS/releases) page onto a FAT32/exFAT USB flash drive.
2. Plug the USB drive into your Android TV and open it with a TV file manager (such as **FX File Explorer** or **File Manager+**).
3. Select `CROWN-OS-release.apk` and confirm installation.

### Option 3: Install via ADB

```bash
adb connect <YOUR_TV_IP>:5555
adb install -r CROWN-OS-release.apk
```

---

## Project Architecture

```text
app/src/main/
├── assets/
│   └── au.m3u                        # Built-in Australian IPTV channels (auto-seeded into "澳洲")
└── java/com/nuvio/tv/
    ├── crownos/                      # Independent CROWN OS launcher, home UI, TV apps & system tools
    │   ├── CrownOsActivity.kt        # Main LEANBACK_LAUNCHER entry point
    │   ├── CrownOsHomeScreen.kt      # Dark slate TV hub (clock, network, hero cards, shortcuts)
    │   ├── CrownAppsScreen.kt        # Real PackageManager Leanback TV app drawer
    │   ├── CrownSystemToolsScreen.kt # Real RAM, storage, cacheDir cleaner & Settings intent
    │   ├── CrownSystemMonitors.kt    # ConnectivityManager, StatFs, ActivityManager helpers
    │   └── CrownOsTheme.kt           # Static gradients & D-pad focusable surface primitives
    └── iptv/                         # Independent native Media3 IPTV module
        ├── IptvModels.kt             # Immutable playlist, channel & group models
        ├── M3uParser.kt              # Streaming BufferedReader M3U parser (#EXTINF / #EXTVLCOPT)
        ├── IptvDatabaseHelper.kt     # Local SQLite (WAL) cache for playlists, favorites & recents
        ├── IptvRepository.kt         # Background IO seeding, OkHttp fetcher & SAF local file import
        ├── IptvBrowseScreen.kt       # D-pad category/channel browser + M3U Source Manager
        └── IptvPlayerScreen.kt       # Fullscreen Media3 ExoPlayer with Up/Down zapping & OSD
```

---

## Building from Source

1. Install **JDK 17** and **Android SDK (API 36)**.
2. Create a `local.properties` file in the project root with your `sdk.dir` and signing keystore properties (`NUVIO_RELEASE_STORE_FILE`, `NUVIO_RELEASE_KEY_ALIAS`, `NUVIO_RELEASE_STORE_PASSWORD`, `NUVIO_RELEASE_KEY_PASSWORD`).
3. Build the Release APK:
   ```bash
   ./gradlew :app:assembleFullRelease
   ```

---

## License

This project builds upon [NuvioTV](https://github.com/NuvioMedia/NuvioTV) and is distributed under the terms of the [LICENSE](LICENSE) file in this repository.
