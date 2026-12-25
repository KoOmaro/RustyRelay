<p align="center"><img src="docs/assets/logo.png" width="96" alt="RustyRelay logo"></p>

<h1 align="center">RustyRelay</h1>

<p align="center"><b>Stream live PC audio to your phone or browser — without the bloat.</b><br>
Pure Rust native desktop app (Windows, Linux, macOS), ~58 MB RAM, zero WebView2, zero ads, works offline over Wi-Fi &amp; USB.</p>

<p align="center">
  <a href="https://sujalx77.github.io/RustyRelay/"><b>🌐 Live site: sujalx77.github.io/RustyRelay</b></a>
</p>

<p align="center">
  <a href="https://github.com/Sujalx77/RustyRelay/releases"><img src="https://img.shields.io/github/v/release/Sujalx77/RustyRelay?label=version&color=ea7128" alt="Latest release"></a>
  <a href="https://github.com/Sujalx77/RustyRelay/releases"><img src="https://img.shields.io/github/downloads/Sujalx77/RustyRelay/total?label=downloads&color=ea7128" alt="Total downloads"></a>
  <a href="https://github.com/Sujalx77/RustyRelay/stargazers"><img src="https://img.shields.io/github/stars/Sujalx77/RustyRelay?style=flat&label=stars&color=ea7128" alt="GitHub stars"></a>
  <img src="https://img.shields.io/badge/Windows-10%20%7C%2011-ea7128" alt="Windows 10 and 11">
  <img src="https://img.shields.io/badge/Linux-x86__64-ea7128" alt="Linux x86_64">
  
  <img src="https://img.shields.io/badge/macOS-Apple%20Silicon%20%7C%20Intel-ea7128" alt="macOS Apple Silicon and Intel">
  <a href="https://rustyard.store/apps/rustyrelay/"><img src="https://rustyard.store/badge.svg" alt="Listed on Rustyard"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-ea7128" alt="Android 8.0+">
  <a href="https://github.com/Sujalx77"><img src="https://img.shields.io/badge/license-MIT-ea7128" alt="MIT license"></a>
</p>

<p align="center">
  <img src="docs/assets/screenshot-pc.png" width="880" alt="RustyRelay native Windows app showing Connected Devices, Browser Listen QR code, and live stats">
</p>

<div align="center">

### Download

| Platform | File | Notes |
| --- | --- | --- |
| **Windows Installer (Recommended)** | [RustyRelay-Setup-v0.2.1-win64.exe](https://github.com/Sujalx77/RustyRelay/releases/download/v0.2.1/RustyRelay-Setup-v0.2.1-win64.exe) | Per-user installer, no admin |
| **Windows Portable** | [RustyRelay-Portable-v0.2.1-win64.exe](https://github.com/Sujalx77/RustyRelay/releases/download/v0.2.1/RustyRelay-Portable-v0.2.1-win64.exe) | Single `.exe`, zero WebView2 |
| **Linux (x86_64)** | [RustyRelay-linux-x86_64.tar.gz](https://github.com/Sujalx77/RustyRelay/releases/download/v0.2.1/RustyRelay-linux-x86_64.tar.gz) | GUI + CLI (`tar -xzf` &amp; `./rustyrelay`) |
| **macOS (Apple Silicon)** | [RustyRelay-macos-arm64.tar.gz](https://github.com/Sujalx77/RustyRelay/releases/download/v0.2.1/RustyRelay-macos-arm64.tar.gz) | M1 / M2 / M3 / M4 |
| **macOS (Intel)** | [RustyRelay-macos-x86_64.tar.gz](https://github.com/Sujalx77/RustyRelay/releases/download/v0.2.1/RustyRelay-macos-x86_64.tar.gz) | Intel Macs |
| **Android App** | [RustyRelay-v0.2.1-android.apk](https://github.com/Sujalx77/RustyRelay/releases/download/v0.2.1/RustyRelay-v0.2.1-android.apk) | Android 8.0+ |
| **Checksums** | [SHA256SUMS.txt](https://github.com/Sujalx77/RustyRelay/releases/download/v0.2.1/SHA256SUMS.txt) | SHA-256 |

[All releases](https://github.com/Sujalx77/RustyRelay/releases) · [Firewall guide](docs/FIREWALL.md) · [USB mode guide](docs/USB_MODE.md)

</div>

> [!IMPORTANT]
> RustyRelay is published **only** on [GitHub Releases](https://github.com/Sujalx77/RustyRelay/releases) by **[Sujalx7](https://github.com/Sujalx77)**. Every release includes `SHA256SUMS.txt` checksums to verify your download, requires **zero administrator rights** to install, and never sends your audio through any cloud server.

---

### Mobile &amp; Browser Screenshots

<table align="center">
  <tr>
    <td align="center"><b>Connected (Wi-Fi / USB)</b></td>
    <td align="center"><b>Latency Graph &amp; Controls</b></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/screenshot-android-connect.png" width="265" alt="Android app connected over Wi-Fi with one-tap discovery and live buffer presets"></td>
    <td align="center"><img src="docs/assets/screenshot-android-graph.png" width="265" alt="Android app live latency graph, bitrate, packet loss, USB tethering, and wireless mic"></td>
  </tr>
  <tr>
    <td align="center"><b>Settings &amp; Updates</b></td>
    <td align="center"><b>Browser Listen (No Install)</b></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/assets/screenshot-android-settings.png" width="265" alt="Android app settings showing audio quality, network ports, update check, and about info"></td>
    <td align="center"><img src="docs/assets/screenshot-browser.png" width="265" alt="RustyRelay Browser Listen WebAudio receiver running with zero app install"></td>
  </tr>
</table>

---

### Why RustyRelay?

| Feature | Details |
| --- | --- |
| **Pure-Rust Native UI** | Built with `eframe`/`egui` — ~**58 MB RAM** (**6× lighter** than WebView2/Electron), zero WebView2 runtime needed |
| **Browser Listen (No Install)** | Scan the built-in offline **QR code** to listen on any phone, tablet, or laptop browser — with **auto-reconnect** |
| **Simultaneous Mode** | **Browser Listen** and **native Android** run at the exact same time |
| **USB + Wi-Fi Discovery** | Multi-IP mDNS clearly separates **`· USB`** and **`· Wi-Fi`** connections; USB needs **zero internet** |
| **Phone → PC Wireless Mic** | Use your Android phone's microphone as a live wireless PC mic (UDP `59100`) |
| **Hidden System Tray Mode** | Click **Background** to hide completely off the taskbar (**0% GPU**); restore anytime from the hidden tray (`^`) |
| **Eco Idle Mode** | Automatically drops UI to **1 FPS** after **5 seconds** without interaction while audio keeps streaming |
| **Bandwidth Presets** | `Studio` (`48 kHz stereo · ~1.5 Mbps`), `Balanced` (`~768 kbps`), `Data Saver` (`~384 kbps`), `Ultra Saver` (`~256 kbps`) |
| **Updates &amp; Polish** | Silent startup update check with a **red dot** on **Settings**, **Start with Windows**, **Dark / Light / Soft Gray** themes, and `1.5s` glowing splash animation |

---

### How It Works

```mermaid
flowchart LR
    A["Windows Audio (WASAPI)"] --> B["rustyrelay-core (Rust)"]
    B --> C["UDP 59100 + TCP 59101"]
    B --> D["HTTP/WS Bridge :8080"]
    C --> E["Android App (Wi-Fi / USB)"]
    C --> F["Another PC"]
    D --> G["Any Browser (QR Code)"]
```

---

### Security

RustyRelay streams strictly on your **local private network** (no cloud servers, no accounts, no ads):
- **Cross-Site WebSocket Hijacking (CSWSH) protection** (`Origin` vs `Host` enforcement on `/ws`)
- **Security headers:** `CSP`, `X-Frame-Options: DENY`, `nosniff`, `Referrer-Policy`, `Permissions-Policy`, `CORP` / `COOP`
- **PIN protection:** `constant_time_eq` + `PinRateLimiter` (5 failed attempts → 30 s lockout) + `4096`-byte control line cap
- **AEAD encryption module:** Tested `ChaCha20-Poly1305` cipher (`SessionCipher` in `crates/rustyrelay-core/src/crypto.rs`)
- **20 / 20** Rust unit, loopback, and security tests passing

---

### Build from Source

```powershell
# Rust core tests
cargo test --workspace

# Pure-Rust native Windows app (zero WebView2)
cd crates/rustyrelay-native
cargo build --release

# Android APK (requires JDK 17 + Android SDK 34)
cd mobile/android
gradle assembleDebug
```

---

## Star History

<a href="https://www.star-history.com/?repos=Sujalx77%2FRustyRelay&type=date&legend=top-left">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/chart?repos=Sujalx77/RustyRelay&type=date&theme=dark&legend=top-left" />
   <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/chart?repos=Sujalx77/RustyRelay&type=date&legend=top-left" />
   <img alt="Star History Chart" src="https://api.star-history.com/chart?repos=Sujalx77/RustyRelay&type=date&legend=top-left" />
 </picture>
</a>
---

<p align="center">
  Made by <b>Sujal🌸</b> · <a href="https://github.com/Sujalx77">github.com/Sujalx77</a><br>
  <sub>Clean-room implementation built strictly on open standards (WASAPI loopback, PCM16, UDP/TCP, mDNS, WebAudio, ChaCha20-Poly1305).</sub>
</p>
