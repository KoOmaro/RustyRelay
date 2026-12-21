<div align="center">

<img src="desktop/src-tauri/icons/icon.png" alt="RustyRelay Logo" width="112" />

# RustyRelay

**Lightweight, clean-room, low-latency audio streaming from Windows PC to Android or any browser — written in Rust.**

[![Version](https://img.shields.io/badge/version-v0.2.0-ea7128?style=flat-square)](https://github.com/Sujalx77/RustyRelay/releases)
[![Downloads](https://img.shields.io/github/downloads/Sujalx77/RustyRelay/total?style=flat-square&color=22c55e&label=downloads)](https://github.com/Sujalx77/RustyRelay/releases)
[![Platform](https://img.shields.io/badge/platform-Windows%20%7C%20Android%20%7C%20Browser-1a1b1e?style=flat-square)](#downloads)
[![License](https://img.shields.io/badge/license-MIT-blue?style=flat-square)](https://github.com/Sujalx77)

</div>

---

## Features

- **Pure-Rust Native PC App (`rustyrelay-native.exe`):** ~**58 MB RAM** (6× lighter than WebView2/Electron), **zero WebView2 dependency**, runs on Windows 10/11 out of the box.
- **Browser Listen (Zero Install):** Stream live PC audio to *any* phone, tablet, or laptop browser on your Wi-Fi — scan the built-in **offline QR code**, with **Media Session keep-alive** and **automatic reconnect**.
- **Simultaneous Mode:** **Browser Listen** and the **native Android app** run at the exact same time, with automatic **mDNS discovery** (`_rustyrelay._udp.local.`).
- **Android App (`v0.2.0`):**
  - One-tap connect from discovered PCs
  - Live adjustable buffer presets (`Ultra` / `Balanced` / `Stable`) **while connected**
  - Real-time **Latency Graph** + bitrate (`kbps`) / loss (`%`) stats
  - **USB Tethering** low-latency wired mode (auto-detects USB PC IP)
  - **Wireless Microphone (`Phone → PC`)** streaming straight to port `59100`
  - Foreground service for screen-off playback & matching **Dark / Light / Soft Gray** Settings UI
- **Audio Quality / Bandwidth Presets:**
  - `Studio` — 48 kHz stereo (`~1.5 Mbps`)
  - `Balanced` — 24 kHz stereo (`~768 kbps`)
  - `Data Saver` — 24 kHz mono (`~384 kbps`)
  - `Ultra Saver` — 16 kHz mono (`~256 kbps`)
- **Hidden System Tray Mode:** Click **Background** (bottom-right) to hide completely off the taskbar (**0% GPU**) and restore anytime from the hidden icons tray (`^`).
- **Start with Windows** toggle & built-in **GitHub Release update checker**.

---

## Downloads

- **Windows Installer (`v0.2.0`, per-user, no admin):** `RustyRelay-Setup-v0.2.0-win64.exe`
- **Windows Portable:** `RustyRelay-Portable-v0.2.0-win64.exe`
- **Android App:** `RustyRelay-v0.2.0-android.apk`
- **Checksums:** `SHA256SUMS.txt`

> Download counts above update automatically from GitHub Releases once `v0.2.0` is published.

---

## Security

RustyRelay streams strictly over your **local private network** (no cloud servers, no ads, no accounts):
- **Cross-Site WebSocket Hijacking (CSWSH) protection** (`Origin` vs `Host` enforcement on `/ws`)
- **Strict security headers** (`CSP`, `X-Frame-Options: DENY`, `nosniff`, `Referrer-Policy`, `CORP`/`COOP`)
- **PIN brute-force protection** (`constant_time_eq` + 5-attempt lockout) and `4096`-byte control line cap
- **Optional AEAD encryption module** (`ChaCha20-Poly1305` via `SessionCipher` in `rustyrelay-core`)
- See [docs/FIREWALL.md](docs/FIREWALL.md) and [docs/USB_MODE.md](docs/USB_MODE.md) for setup guides.

---

## Clean-Room & Attribution

Implemented strictly from open standards (`WASAPI loopback`, `PCM16`, `UDP`/`TCP`, `mDNS`, `WebAudio`, `ChaCha20-Poly1305`).

**Author:** **Sujalx7** — [github.com/Sujalx77](https://github.com/Sujalx77)
