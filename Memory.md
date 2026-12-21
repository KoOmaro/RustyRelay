# Memory.md — RustyRelay Project State

> Persistent context for future sessions and tools. Updated at the end of each verified phase.

- **Project:** RustyRelay (clean-room, low-latency audio streaming utility in Rust — **PC first, Phone second**)
- **Author:** `Sujalx7` — https://github.com/Sujalx77
- **Root:** `D:\New folder\rustyrelay` (copied from scratch; `Recordly` untouched)
- **Current Phase:** **v0.2.0 Ready Locally (Phases 1–5 complete except GitHub publish & optional iOS)**
- **Next Phase:** Waiting for user approval to initialize git, push `Sujalx77/RustyRelay`, and publish `v0.2.0` release assets.

---

## Architecture & Decisions Log

1. **Clean-room strict:** No reverse engineering of AudioRelay binaries, traffic, or assets. Uses only open standards (`WASAPI loopback`, `PCM16` / future `Opus`, `UDP`/`TCP`, `mDNS`, `WebAudio`).
2. **Workspace layout:**
   - `crates/rustyrelay-proto` — 16-byte big-endian UDP packet header (`RR`, v1, codec `0=Opus` / `1=PCM16`, `seq`, `timestamp`, `payload_len`, `flags`), strict bounds checks, JSON-line TCP control messages (`Hello`, `Pair`, `PairOk`, `PairRejected`, `StatsPing`, `StatsPong`, `Stop`).
   - `crates/rustyrelay-core` — `error`, `meter` (`AtomicMeter`), `codec` (`AudioCodec` trait + `Pcm16Codec`), `jitter` (`JitterBuffer`), `audio_io` (`cpal` 0.15 WASAPI loopback/mic/playback with lock-free `ringbuf` 0.4), `transport` (UDP + TCP pairing with optional PIN), `session` (`run_sender_session` / `run_receiver_session`).
   - `crates/rustyrelay-cli` — `rustyrelay.exe` with `devices`, `send`, `receive`, and `discover` (Phase 2 stub).
3. **Codec choice for Phase 1:** Shipped `Pcm16Codec` (`f32` ↔ little-endian `i16`, clamped, MTU-safe `<= 1400` bytes) behind the `AudioCodec` trait for zero C/CMake build risk on `x86_64-pc-windows-gnu`. Opus (`CodecKind::Opus = 0`) can be added behind a feature flag without changing the wire header or session API.
4. **Windows GNU build workaround:** Local gitignored `.cargo/config.toml` sets 8.3 short `target-dir`, `-C link-self-contained=yes`, and `-L C:/Users/RAJESH~1/AppData/Local/Programs/rust-gnu-win32-libs`.
5. **Key crates pinned:** `serde 1.0`, `serde_json 1.0`, `thiserror 2.0`, `cpal 0.15`, `ringbuf 0.4`, `clap 4.5`, `mdns-sd 0.11`, `tungstenite 0.24` (no default features, `handshake` only) — Rust edition `2024`.

---

## Verified State (Phase 2 — 2026-12-21)

- **`cargo test --workspace`:** **14 / 14 passed** (zero warnings, zero errors)
  - `rustyrelay-proto`: 4 passed
  - `rustyrelay-core` unit tests: 8 passed (adds `discovery::tests::{parses_roles_with_sender_default, sanitizes_instance_name_safely}` and `browser_bridge::tests::browser_bridge_serves_webaudio_page`)
  - `rustyrelay-core` integration tests (`loopback_transport.rs`): 2 passed
- **`rustyrelay.exe discover --timeout 1`:** Scans `_rustyrelay._udp.local.` cleanly and prints manual IP fallback (`rustyrelay receive --connect <IP:59101>`).
- **Real hardware test:** User confirmed PC → Phone browser playback works on local Wi-Fi at `http://192.168.1.4:8080/` (`serve-web --port 8080`).
- **Security audit & hardening (`security_checks.rs`):** **19 / 19** workspace tests pass — added CSWSH `Origin` vs `Host` check (`403`), security headers (`CSP`, `X-Frame-Options`, `nosniff`, `Referrer-Policy`, `Permissions-Policy`, `CORP`/`COOP`), `MAX_BROWSER_CLIENTS = 8`, `405` on non-GET, `constant_time_eq`, `PinRateLimiter` (5 tries / 30 s lockout), `MAX_CONTROL_LINE_BYTES = 4096`, and `validate_device_name()`.
- **New modules / commands:**
  - `crates/rustyrelay-core/src/discovery.rs` — `ServiceAdvertiser`, `discover_peers`, `local_ipv4_address`.
  - `crates/rustyrelay-core/src/browser_bridge.rs` — `AudioBroadcaster`, `start_browser_bridge`, `bridge_html` (dark-mode WebAudio receiver using `Design.md` palette).
  - `rustyrelay-cli`: `discover`, `send --web-port <PORT>`, `send --no-mdns`, and `serve-web --port <PORT>`.
  - `docs/FIREWALL.md` — private-network Windows Firewall guide (UDP `59100`, TCP `59101`, mDNS `5353`, optional HTTP/WS `8080`).
- **Bugs caught & fixed:**
  - Phase 1: `JitterBuffer::push()` dropped pre-prime out-of-order packets; fixed to lower `next_seq` when `!self.primed`.
  - Phase 2: `browser_bridge::handle_client` closed HTTP sockets without draining request bytes, causing Windows Winsock RST `10054`; fixed by reading request bytes and shutting down cleanly.

---

## Verified State (Phase 3 — 2026-12-21)

- **Project location:** All project files live in `D:\New folder\rustyrelay` (`bin\rustyrelay-desktop.exe`, `bin\rustyrelay.exe`, `Start-RustyRelay.bat`).
- **Frontend:** `desktop/dist` built with Vite (`164.45 kB` JS / `7.71 kB` CSS) in `4.97s`. 3-column studio UI (`Send` / `Receive` / `Settings`), Dark / Light / Soft Gray themes, **Browser Listen** card & toggle (zero-install phone browser receiver), `LAN Peers` mDNS scan, live peak/RMS dB meter, and `tabular-nums` stats.
- **Tauri v2 Release Binary:** `D:\New folder\rustyrelay\bin\rustyrelay-desktop.exe` (`24,342,845` bytes) built with zero errors/warnings (`default = ["custom-protocol"]`, `tauri::async_runtime::spawn_blocking`, panic hook → `%LOCALAPPDATA%\RustyRelay\crash.log`, custom multi-res `icon.ico`).
- **Startup check:** Launched cleanly with portable WebView2 runtime, alive after 3s (PID `6508`), zero `crash.log`.

---

## Verified State (Phase 4 — 2026-12-21)

- **PC Desktop App + QR Code + NSIS Installer:**
  - Added offline QR code button & card (`qrcode` npm package) inside **Browser Listen** in `desktop/src/App.tsx`.
  - Rebuilt `D:\New folder\rustyrelay\bin\rustyrelay-desktop.exe` and `D:\New folder\rustyrelay\bin\RustyRelay-v0.1.0-windows-x64-setup.exe` (`13,091,498` bytes).
- **Android App (Kotlin + Jetpack Compose):**
  - Installed portable Temurin JDK 17 (`%LOCALAPPDATA%\Programs\jdk-17`, `javac 17.0.21.1`) and portable Gradle 8.7 (`%LOCALAPPDATA%\Programs\gradle-8.7`), zero admin.
  - Built `D:\New folder\rustyrelay\bin\RustyRelay-v0.2.0-android-debug.apk` (`14,883,566` bytes) — `BUILD SUCCESSFUL` on first attempt (only 2 harmless `NsdManager` deprecation warnings).

---

## Reminders for Upcoming Phases

- **Phase 2:** Add `mdns-sd` discovery (`_rustyrelay._udp.local.`) and optional HTTP+WS WebAudio browser receiver page.
- **Phase 3 (Tauri v2):** Always set `default = ["custom-protocol"]` in `src-tauri/Cargo.toml`, use `tauri::async_runtime::spawn_blocking` (never `tokio::task::spawn_blocking` in sync commands), and add a panic hook writing to `%LOCALAPPDATA%\RustyRelay\crash.log`. Follow `Design.md` (`#121214` / `#161719` / `#1a1b1e` / `#ea7128` 60/30/10 palette).
- **Phase 4:** Do not create `mobile/` Android/iOS files until PC Phases 1–3 are complete.
