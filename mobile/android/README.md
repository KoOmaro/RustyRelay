# RustyRelay Android (`mobile/android`)

Clean-room Kotlin + Jetpack Compose Android receiver for **RustyRelay**.
Matches the exact 16-byte big-endian `RR` v1 wire header and JSON control protocol from `crates/rustyrelay-proto`.

## What's Included
- `protocol/RustyRelayProtocol.kt` — `RR` v1 packet decoder & JSON control handshake (`Hello`, `Pair`, `PairOk`, `PairRejected`).
- `audio/JitterBuffer.kt` — sequence-ordered jitter buffer with pre-prime handling, loss/late counters.
- `audio/RelayClient.kt` — low-latency `AudioTrack` (`PERFORMANCE_MODE_LOW_LATENCY`, 48 kHz PCM16), volume & mute, live stats.
- `discovery/MdnsBrowser.kt` — `NsdManager` auto-discovery for `_rustyrelay._udp.` PC senders.
- `service/RelayForegroundService.kt` — keeps audio playing when the screen turns off.
- `MainActivity.kt` & `ui/theme/Theme.kt` — dark studio UI matching `Design.md` (`#121214` / `#1a1b1e` / `#ea7128`).

## Building the APK
Requirements: **JDK 17** (your PC currently has JRE 8 on `PATH`) + **Android SDK 34** (already installed at `%LOCALAPPDATA%\Android\Sdk`).

1. Open `D:\New folder\rustyrelay\mobile\android` in **Android Studio** (bundles JDK 17 automatically), **or** install portable Temurin JDK 17.
2. Let Gradle sync, then run **Build → Build Bundle(s) / APK(s) → Build APK(s)**.
3. Output APK: `app/build/outputs/apk/debug/app-debug.apk`.
