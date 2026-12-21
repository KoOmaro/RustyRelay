# Rules.md — RustyRelay AI & Engineering Rules

> Boundaries, approved libraries, error handling standards, and safety rules for all AI sessions working on **RustyRelay**.

---

## 1. Clean-Room & Legal Rules (Strict)

- **DO NOT** reverse engineer, decompile, disassemble, or inspect AudioRelay binaries, APKs, or network traffic.
- **DO NOT** copy AudioRelay code, UI assets, icons, wording, or trademarked branding.
- **DO** implement only open, documented standards: WASAPI loopback, Opus, UDP/TCP, mDNS, WebSocket/WebAudio.
- **DO** keep all third-party crate licenses compatible with open-source distribution (MIT / Apache-2.0 / BSD).
- Credit author as **Sujalx7** (`https://github.com/Sujalx77`).

---

## 2. Scope Rules (PC First, Phone Second)

- **DO NOT** create Android/iOS code, Gradle files, or `mobile/` scaffolding until Phases 1–3 (PC core, PC GUI, PC-to-PC streaming) are implemented and verified.
- Keep `rustyrelay-proto` platform-agnostic (zero Windows/UI dependencies) so Phase 4 (Android) can reuse it cleanly.
- Do not add cloud servers, user accounts, telemetry, or analytics.

---

## 3. Libraries: Use vs. Avoid

### Approved / Preferred
- **Audio:** `cpal` (WASAPI on Windows), `ringbuf` (lock-free SPSC)
- **Codec:** `opus` / `audiopus` (verify clean build on the active Windows Rust toolchain before committing to the crate)
- **Discovery & Net:** `mdns-sd`, `tokio` (control plane / WS only), `std::net::UdpSocket` (dedicated audio thread)
- **Serialization & Errors:** `serde`, `serde_json`, `thiserror`
- **CLI:** `clap`
- **Desktop GUI:** Tauri v2 (`tauri`, `default = ["custom-protocol"]` in `src-tauri/Cargo.toml`), React, TypeScript, Tailwind CSS, `lucide-react`
- **Installer:** Per-user NSIS (`RequestExecutionLevel user`, zero UAC required)

### Avoid
- Heavy audio frameworks or full DAW engines (e.g., JUCE, PortAudio wrappers when `cpal` suffices).
- `reqwest` / heavy TLS stacks for simple GitHub release checks when Windows native HTTPS/PowerShell works cleanly without bloating compile time.
- Global mutable `static mut` state.
- Any `unsafe` code outside audited FFI boundaries (and every `unsafe` block must include a `// SAFETY:` comment).
- Unmaintained or abandoned crates.

---

## 4. Real-Time Audio Rules

- **NEVER** allocate (`Vec::push` growing, `String::from`, `Box::new`), lock a `Mutex`, sleep, log, or do network I/O inside a `cpal` audio callback.
- Use pre-allocated `ringbuf` buffers and atomics for passing samples and meter values out of the audio callback.
- Handle sample-rate mismatches explicitly (prefer 48 kHz; resample cleanly if a device only supports 44.1 kHz).
- Handle audio device disconnects (e.g., unplugging headphones) gracefully without crashing.

---

## 5. Error Handling & Crash Prevention

- **NO `.unwrap()` or `.expect()`** in production code (`crates/*/src/**`, `desktop/src-tauri/src/**`). Use `?`, `thiserror`, and explicit error variants (`tests/` may use `.unwrap()`).
- **NO `tokio::task::spawn_blocking`** inside synchronous `#[tauri::command]` functions (it panics without a Tokio reactor and aborts WebView2). Use `tauri::async_runtime::spawn_blocking` or `std::thread::spawn`.
- Validate every incoming UDP packet strictly: check `magic`, `version`, `payload_len <= 1400`, and exact buffer bounds before slicing or passing to the decoder.
- Install a panic hook on Windows (`%LOCALAPPDATA%\RustyRelay\crash.log` + `MessageBoxW`) so unexpected failures produce actionable logs instead of silent exits.
- Return structured, plain-English error messages to the UI with a small actionable fix (e.g., *"Selected playback device is unavailable. Choose another device and try again."*).

---

## 6. Security & Privacy Rules

- Bind network listeners to LAN/local interfaces only; never request UPnP or router port forwarding.
- Support optional pairing PIN validation before accepting audio control commands or forwarding packets.
- Do not hardcode personal file paths, usernames, tokens, or secrets in committed files (gitignore `.cargo/config.toml` if it contains machine-local paths).
- Restrict any in-app update download URL strictly to `https://github.com/Sujalx77/<repo>/`.

---

## 7. Build, UI & Verification Rules

- Always set `default = ["custom-protocol"]` in `desktop/src-tauri/Cargo.toml` so `cargo build --release` embeds `desktop/dist` instead of pointing at `localhost:1420`.
- Always check real behavior before claiming success:
  - Run `cargo test --workspace` after Rust changes.
  - Run `npm run build` (`tsc && vite build`) after frontend changes.
  - Visually verify the built desktop executable window (not just Vite dev server).
- Never invent benchmarks, latency numbers, star counts, or claims in docs or UI.
- Once coding starts, create and maintain `Memory.md` at the repo root at the end of every meaningful milestone.
