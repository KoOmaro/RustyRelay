# Phases.md — RustyRelay Implementation Plan

> Step-by-step build plan. Complete and verify each phase before moving to the next.
> **Order:** PC first (Phases 1–3 & 5), Phone second (Phase 4).

---

## Phase 1 — Protocol & Headless PC Core (CLI)
**Goal:** Stream live Windows PC audio to another Windows PC (or loopback localhost test) from the terminal.

- [x] Initialize Rust workspace (`Cargo.toml`, `.gitignore`, `rustyrelay-proto`, `rustyrelay-core`, `rustyrelay-cli`).
- [x] Implement `rustyrelay-proto`: 16-byte packet header encode/decode, bounds checks, unit tests, and JSON control messages.
- [x] Implement `audio_io.rs`: enumerate Windows output/input devices (`cpal` WASAPI), loopback capture, mic capture, and speaker playback via lock-free `ringbuf`.
- [x] Implement `codec.rs`: `AudioCodec` trait + MTU-safe `Pcm16Codec` (48 kHz stereo); [ ] add optional Opus encoder/decoder feature flag (PLC on packet loss).
- [x] Implement `jitter.rs` & `meter.rs`: sequence-ordered jitter buffer, packet-loss counter, peak/RMS dB meter.
- [x] Implement `transport.rs`: UDP audio sender/receiver + TCP control handshake with optional pairing PIN.
- [x] Implement `rustyrelay-cli`: `devices`, `send`, `receive`, and `discover` (Phase 2 notice) subcommands.
- [x] **Create `Memory.md`** once Phase 1 coding begins.

**Exit check:** `cargo test --workspace` passes; `rustyrelay.exe send` → `rustyrelay.exe receive` plays clean, continuous audio over localhost and LAN with no crackles or panics.

---

## Phase 2 — Device Discovery & Browser Test Bridge (PC)
**Goal:** Zero-IP device discovery on Wi-Fi and quick phone auditioning before writing Android code.

- [x] Implement `discovery.rs`: mDNS advertise/browse (`_rustyrelay._udp.local.`) with graceful fallback to manual IP:port.
- [x] Implement optional local HTTP + WebSocket audio bridge serving a minimal WebAudio receiver page on LAN.
- [x] Test PC → Phone browser playback on local Wi-Fi (validates firewall behavior, latency, and packet sizing on real Wi-Fi hardware).
- [x] Document Windows Firewall rule prompt behavior clearly (local private network only).

**Exit check:** Two PCs discover each other automatically; a phone browser on the same Wi-Fi receives live PC audio.

---

## Phase 3 — Desktop GUI (Windows, Tauri v2)
**Goal:** Ship a polished, non-freezing desktop app matching `Design.md`.

- [x] Scaffold `desktop/` (Tauri v2 + React + TypeScript + `default = ["custom-protocol"]`).
- [x] Build 3-column layout (`Send` / `Receive` / `Settings`), **Browser Listen** card & copyable URL, `Audio device` picker, `LAN Peers` (mDNS scan), live peak/RMS dB meter, and `tabular-nums` stats.
- [x] Wire live throttled session metrics and Start/Stop controls through `tauri::async_runtime::spawn_blocking`.
- [x] Add panic hook logging to `%LOCALAPPDATA%\RustyRelay\crash.log` and graceful session cleanup.
- [x] Compile and verify release `rustyrelay-desktop.exe` startup cleanly (no console window, no `crash.log`).

**Exit check:** Release `rustyrelay-desktop.exe` launches cleanly without console window, sends/receives audio over LAN, updates dB meter smoothly, and recovers cleanly if a peer disconnects.

---

## Phase 4 — Phone App (Android First)
**Goal:** Turn an Android phone into a low-latency wireless PC speaker and wireless PC microphone.

- [x] Scaffold `mobile/android/` (Kotlin + Jetpack Compose, reusing `Design.md` tokens).
- [x] Implement `PC → Phone` receiver using low-latency `AudioTrack` (`PERFORMANCE_MODE_LOW_LATENCY`) + PCM16 + `JitterBuffer` (matching `RR` v1 wire header).
- [x] Add mDNS discovery (`NsdManager` for `_rustyrelay._udp.`).
- [x] Add Android foreground service notification for screen-off playback.
- [x] Add QR code pairing inside the PC desktop app (`Browser Listen` card — offline `qrcode` data URL).
- [x] Add USB low-latency mode helper (`docs/USB_MODE.md` + Android USB ARP IP detection).
- [x] Implement `Phone → PC` wireless microphone sender (`MicSender.kt`, `AudioRecord` → UDP `59100`).
- [x] Install portable JDK 17 + Gradle 8.7 and compile `RustyRelay-v0.2.0-android-debug.apk` (zero errors).

**Exit check:** Android app pairs with PC via discovery or USB, plays PC audio smoothly, and sends microphone audio back to PC.

---

## Phase 5 — Packaging, Auto-Updater & Release
**Goal:** Public-ready distribution matching RustyRAR quality.

- [x] Create per-user NSIS Windows installer (`scripts/installer.nsi`) packaging pure-Rust `rustyrelay-native.exe` (`4.21 MB`, zero WebView2!).
- [x] Add GitHub Releases update checker (using raw UTF-8 `Invoke-WebRequest -UseBasicParsing`).
- [x] Add app icon (multi-resolution ICO 16–256 px), polished `README.md` with logo & Downloads badge, and `SHA256SUMS.txt`.
- [ ] Publish `v0.2.0` PC + Android release on GitHub (`Sujalx77/RustyRelay`) — *waiting for user approval*.
- [ ] Evaluate iOS receiver/sender only after Windows + Android are stable.
