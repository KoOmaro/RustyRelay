# Architecture.md — RustyRelay

> **Clean-room technical architecture for PC first, then Phone.**
> **Author:** [Sujalx7](https://github.com/Sujalx77)

---

## 1. High-Level Data Flow

### PC → PC (and later PC → Phone)
```text
[Windows Audio Device]
  WASAPI Loopback / Mic (48 kHz stereo f32)
          │
          ▼  (lock-free ring buffer: ringbuf)
  [Encoder Worker Thread]
  Opus (5/10/20 ms frames, 32–256 kbps)
          │
          ▼  (UDP datagrams: custom clean-room header + Opus payload)
  [Local Network: Wi-Fi / Ethernet / USB]
          │
          ▼
  [Receiver UDP Thread]
  Sequence check · Packet loss stats · Pairing PIN check
          │
          ▼  (adaptive jitter buffer)
  [Decoder Worker Thread]
  Opus decode (PLC on lost packets) -> 48 kHz stereo f32
          │
          ▼  (lock-free ring buffer)
  [Playback Device: cpal / WASAPI (PC) or Oboe/AudioTrack (Android)]
```

### Control & Discovery Plane (Separate from Audio Plane)
- **mDNS (`_rustyrelay._udp.local.`):** Broadcasts device name, role (`sender` / `receiver`), protocol version, control port, and PIN-required flag.
- **TCP/JSON Control Channel:** Lightweight handshake (`hello`, `pair`, `stream_config`, `stats_ping`, `stats_pong`, `stop`). Keeps audio UDP datagrams tiny and avoids blocking audio on pairing/UI events.
- **Optional Local WebSocket Bridge (Phase 3):** Serves a tiny static WebAudio test page over `http://<lan-ip>:<port>` so any phone browser can audition audio before the native Android client is built.

---

## 2. Clean-Room Wire Protocol (v1)

Every UDP audio packet uses a fixed **16-byte header** (big-endian) followed by the Opus payload (or raw PCM in debug mode):

| Offset | Size | Field | Description |
| --- | --- | --- | --- |
| `0` | `2` | `magic` | `0x52 0x52` (`"RR"`) |
| `2` | `1` | `version` | Protocol version (`1`) |
| `3` | `1` | `codec` | `0` = Opus, `1` = PCM16 (debug/LAN raw) |
| `4` | `4` | `seq` | Monotonic packet sequence number (`u32`) |
| `8` | `4` | `timestamp` | Sample timestamp at 48 kHz (`u32`) |
| `12` | `2` | `payload_len` | Payload length in bytes (`u16`) |
| `14` | `2` | `flags` | Bit `0`: keyframe/reset, Bit `1`: muted |
| `16` | `N` | `payload` | Encoded Opus frame (typically 40–400 bytes) |

**Packet safety rules:**
- Drop any packet whose `magic`, `version`, or `payload_len` does not match actual datagram length.
- Maximum accepted UDP payload: `1400` bytes (avoids IP fragmentation over standard Ethernet/Wi-Fi MTU).
- Control handshake negotiates an ephemeral session ID; packets from unpaired endpoints are ignored when PIN protection is enabled.

---

## 3. Repository & Folder Structure

```text
rustyrelay/
├── Cargo.toml                     # Rust workspace root (PC + core)
├── PRD.md
├── Architecture.md
├── Rules.md
├── Phases.md
├── Design.md
├── Memory.md                      # Created only once coding begins
├── crates/
│   ├── rustyrelay-proto/          # Packet header encode/decode, protocol constants, control messages
│   │   └── src/
│   │       ├── lib.rs
│   │       ├── packet.rs
│   │       └── control.rs
│   ├── rustyrelay-core/           # Audio capture, playback, Opus codec, jitter buffer, mDNS, transport
│   │   └── src/
│   │       ├── lib.rs
│   │       ├── error.rs
│   │       ├── audio_io.rs        # cpal / WASAPI loopback + mic + output
│   │       ├── codec.rs           # Opus encoder/decoder wrapper + PLC
│   │       ├── jitter.rs          # Adaptive jitter buffer + loss stats
│   │       ├── discovery.rs       # mDNS advertise & browse
│   │       ├── transport.rs       # UDP sender/receiver + TCP control + optional WS bridge
│   │       ├── session.rs         # High-level Sender/Receiver orchestrator + live metrics
│   │       └── meter.rs           # Peak/RMS dB level calculator
│   └── rustyrelay-cli/            # Headless CLI (send, receive, devices, discover)
│       └── src/
│           └── main.rs
├── desktop/                       # Tauri v2 + React + TypeScript + Tailwind UI (PC app)
│   ├── package.json
│   ├── vite.config.ts
│   ├── src/
│   │   ├── App.tsx
│   │   ├── main.tsx
│   │   ├── styles/globals.css
│   │   ├── types/relay.ts
│   │   ├── lib/tauri.ts
│   │   └── components/
│   │       ├── TitleBar.tsx
│   │       ├── RoleSwitch.tsx
│   │       ├── DevicePicker.tsx
│   │       ├── PeerList.tsx
│   │       ├── LevelMeter.tsx
│   │       ├── StatsStrip.tsx
│   │       ├── SettingsDialog.tsx
│   │       └── QrPairDialog.tsx   # Used in Phone phase
│   └── src-tauri/
│       ├── Cargo.toml
│       ├── tauri.conf.json
│       ├── capabilities/default.json
│       └── src/
│           ├── main.rs
│           ├── lib.rs
│           └── updater.rs         # GitHub Releases check + one-click update
├── mobile/                        # Added in Phone Phase (Phase 4) — NOT built yet
│   └── android/                   # Kotlin + Jetpack Compose + Oboe/AudioTrack + Opus JNI
├── scripts/
│   └── installer.nsi              # Per-user Windows NSIS installer (Start Menu, no UAC)
└── .github/
    └── workflows/
        └── ci.yml                 # Build & test workflow
```

---

## 4. Technical Stack

### PC (Phases 1–3)
| Layer | Technology | Why |
| --- | --- | --- |
| **Language** | Rust (stable, edition 2024) | Zero GC pauses, memory safety, small native binary |
| **Audio I/O** | `cpal` (Windows WASAPI backend) | Cross-platform base with native WASAPI loopback & input |
| **Codec** | `opus` / `audiopus` (or pure-Rust fallback if GNU build lacks cmake/libopus) | Standard low-latency 2.5–20 ms real-time audio |
| **Lock-Free Buffering** | `ringbuf` | Zero-allocation SPSC ring buffer between audio callback and worker threads |
| **Networking** | `std::net` / `tokio` (control & WS) | Dedicated non-blocking OS thread for UDP audio; Tokio for control plane |
| **Discovery** | `mdns-sd` | Pure-Rust mDNS device advertising and discovery |
| **CLI** | `clap` | Fast testing and scripting without opening the GUI |
| **Desktop GUI** | Tauri v2 + React + TypeScript + Tailwind CSS | Matches RustyRAR stack; small binary, embedded frontend |
| **Installer** | NSIS (`scripts/installer.nsi`) | Per-user Windows installer with Start Menu shortcut and silent updates |

### Phone (Phase 4 — After PC Is Stable)
| Layer | Technology |
| --- | --- |
| **Android UI** | Kotlin + Jetpack Compose (Material You / dark theme matching `Design.md`) |
| **Android Audio** | `Oboe` (C++/NDK) or `AudioTrack` / `AudioRecord` low-latency mode |
| **Shared Protocol** | Reuse `rustyrelay-proto` via Rust JNI (`cargo-ndk`) or matching clean-room parser |
| **USB Low Latency** | `adb reverse` / USB tethering forwarding same UDP/TCP ports |

---

## 5. Threading & Real-Time Safety Model

1. **Audio callback thread (highest priority):** Never allocate heap memory, never lock a `Mutex`, never perform disk/network I/O, never log. Only read/write the `ringbuf` SPSC buffer and update atomics.
2. **Codec & UDP thread:** Owns encoder/decoder state and socket I/O. Communicates metrics to the session via lock-free atomics (`AtomicU64`, `AtomicU32`, `AtomicBool`).
3. **Tauri / UI thread:** Polls/receives throttled snapshots (~15–20 Hz for dB meter, ~2 Hz for latency/loss stats). Never touches audio sockets directly.
4. **Sync Tauri commands:** Never call `tokio::task::spawn_blocking` inside sync `#[tauri::command]` handlers — always use `tauri::async_runtime::spawn_blocking` or `std::thread::spawn` (lesson carried over from RustyRAR).
