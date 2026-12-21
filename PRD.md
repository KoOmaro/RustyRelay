# PRD.md — RustyRelay

> **Clean-room, low-latency, open-source audio streaming utility built in Rust.**
> **Author:** [Sujalx7](https://github.com/Sujalx77) · **Strategy:** PC first, then Phone.

---

## 1. Product Overview

**RustyRelay** streams live audio over a local network (Wi-Fi / Ethernet) or USB tethering with minimal latency, zero ads, zero accounts, and zero telemetry. It is a clean-room, open-source alternative to paid PC ↔ Phone audio relay utilities, built with the same engineering principles as **RustyRAR**: native Rust performance, strict safety, small footprint, and a calm desktop UI.

**Rollout order:**
1. **PC First (Windows 10/11):** Build and prove the full Rust capture/encode/decode/playback engine, desktop UI, mDNS discovery, and PC-to-PC LAN streaming.
2. **Phone Second (Android, then browser receiver / iOS evaluation):** Reuse the exact same open wire protocol and Opus framing so phones can act as wireless PC speakers and wireless PC microphones.

---

## 2. Problem Statement

Users frequently want to:
- Hear PC audio through their phone headphones (when away from their desk or when PC lacks Bluetooth).
- Use their phone as a wireless microphone for PC calls, gaming, or recording.
- Share audio between two PCs on the same Wi-Fi without cloud services or heavy software.

Existing tools often lock USB mode, higher bitrates, or longer sessions behind paid tiers, include ads, or run heavy runtimes that introduce GC pauses and audio crackles.

---

## 3. Target Users

| Persona | Primary Need |
| --- | --- |
| **Desktop / Laptop Users** | Stream PC audio to headphones/phone or another PC without buying Bluetooth dongles. |
| **Gamers & Streamers** | Low-latency audio routing and phone-as-backup-mic with stable frame pacing. |
| **Creators & Developers** | Open-source, ad-free, inspectable Rust utility with CLI + GUI support and local-only networking. |

---

## 4. Core Features

### A. PC Release Scope (Built First)
1. **System Audio Capture (WASAPI Loopback):** Capture default or selected Windows playback device audio in real time.
2. **Microphone Capture (Input):** Select any Windows input/microphone device to stream out.
3. **Opus Encoding & Decoding:** Low-latency framing (5 ms / 10 ms / 20 ms) with selectable bitrate (32–256 kbps) and uncompressed PCM fallback option for LAN debugging.
4. **Low-Latency LAN Transport:** UDP audio packets with sequence numbers, timestamps, and an adaptive jitter buffer to smooth Wi-Fi spikes without drifting latency.
5. **Local Device Discovery (mDNS):** Automatic LAN peer discovery so users click a device name instead of typing IP addresses. Manual IP:port entry remains available.
6. **PC-to-PC Receiver Playback:** Receive and play streamed audio on another Windows PC (validates the full pipeline before starting mobile work).
7. **Desktop Controls & Live Telemetry:**
   - Start / Stop streaming toggle
   - Role selector (`Send audio` / `Receive audio`)
   - Audio device dropdown (Output loopback / Microphone / Playback speaker)
   - Latency preset (`Ultra Low`, `Balanced`, `Stable`) and bitrate selector
   - Live metrics: connection state, estimated RTT/jitter latency (ms), packet loss (%), bitrate (kbps), and input/output dB level meter
   - Optional 6-digit pairing PIN (rejects unauthorized LAN listeners)
8. **Zero-Install Browser Test Receiver (Bridge to Phone):** Lightweight local HTTP + WebSocket endpoint so a phone on the same Wi-Fi can verify playback in a browser before the native mobile app ships.
9. **Packaging & Updates:** Per-user NSIS Windows installer (Start Menu shortcut, zero admin required), standalone CLI (`rustyrelay.exe`), and GitHub Releases one-click in-app updater (same pattern as RustyRAR).

### B. Phone Release Scope (Built Second — After PC Is Stable)
1. **Android Receiver (`PC → Phone`):** Phone acts as a wireless PC speaker over Wi-Fi or USB tethering (`adb reverse`).
2. **Android Sender (`Phone → PC`):** Phone acts as a wireless microphone feeding into PC (with optional virtual audio device routing instructions / integration).
3. **QR Code Pairing:** Scan a QR code shown in the PC desktop app to pair IP, port, and PIN instantly.
4. **Background Playback Service:** Foreground notification controls (Mute, Disconnect, Volume) so audio stays alive when the screen locks.

---

## 5. Non-Goals (Out of Scope)

- **No reverse engineering** of AudioRelay or any proprietary app, asset, or protocol.
- **No cloud relay servers, user accounts, or analytics/telemetry.**
- **No DRM/protected-content bypass.**
- **No built-in video streaming** or complex DAW mixer in v1.
- **No iOS native app** until Windows PC and Android are stable and verified.

---

## 6. Success Criteria

| Metric | Target |
| --- | --- |
| **LAN Audio Latency (Balanced)** | <= 45 ms end-to-end on clean 5 GHz Wi-Fi (PC-to-PC) |
| **USB / Wired Latency (Android phase)** | <= 20 ms target over `adb reverse` / USB tethering |
| **Audio Stability** | Zero crackles/dropouts across a continuous 30-minute stream |
| **CPU Usage (PC Sender)** | < 5% average on a modern multi-core desktop CPU |
| **Memory Usage (Desktop Idle)** | Low native Rust backend footprint; non-blocking UI at all times |
| **Privacy** | 100% local LAN traffic; online only for explicit GitHub Releases update checks |
