# Design.md — RustyRelay Visual Design System

> Visual direction consistent with the **Rusty\*** suite (RustyRAR) and calm utilitarian desktop software: crisp surfaces, generous spacing, live signal clarity, zero ads or AI-slop glow.

---

## 1. Visual Direction & Mood

- **Character:** Precision studio utility — calm, quiet, instant to read at a glance from across the desk.
- **Hierarchy:** One dominant focal area (the **Send / Receive control + live audio level meter**), paired with crisp tabular metrics (`ms`, `kbps`, `%`).
- **No clutter:** Flat layered surfaces with `1px` hairline borders, subtle shadows only on floating dialogs/menus, no heavy gradients, no pulsing decorative dots, no unnecessary cards inside cards.

---

## 2. Color Tokens — `charles-color-analysis` 60/30/10 APP Route

Following `LemonFace0309/charles-skills` (`charles-color-analysis`, **APP** route):
- **60% Field (Background):** ultra-low-chroma neutral (`C <= 0.01`)
- **30% Structure (Surfaces, Borders & Text):** quiet neutrals (`C <= 0.025`)
- **<= 10% Accent:** Warm Rust Signal (`#ea7128` dark / `#c2410c` light), reserved strictly for the active nav indicator bar, active toggle/radio, volume slider fill/thumb, and primary button. Never spread high chroma across chrome or backgrounds.

### Surface & Text Palette

| Token | Light | Dark (Default) | Soft Gray | Role & Share |
| --- | --- | --- | --- | --- |
| `--rr-bg` | `#f5f5f4` | `#121214` | `#1b1b1d` | 60% — Window canvas |
| `--rr-rail` | `#ececeb` | `#161719` | `#202022` | Left navigation rail |
| `--rr-surface` | `#fbfbfa` | `#1a1b1e` | `#252628` | 30% — Main cards & inspector |
| `--rr-elevated` | `#ffffff` | `#232428` | `#2f3034` | Hover states, dropdowns, dialogs |
| `--rr-line` | `#dfdedc` | `#2c2e33` | `#3a3b40` | `1px` hairline borders & dividers |
| `--rr-text` | `#18181a` | `#ecebe8` | `#eae9e6` | Primary text (APCA readable) |
| `--rr-text-muted` | `#59595e` | `#9e9ea3` | `#a4a4a8` | Secondary descriptions |
| `--rr-text-subtle` | `#76767b` | `#727277` | `#808084` | Inactive hints & captions |
| `--rr-accent` | `#c2410c` | `#ea7128` | `#f08036` | <= 10% — Active bar, toggles, slider, CTA |
| `--rr-on-accent` | `#ffffff` | `#121214` | `#121214` | Label text on solid accent |

### Semantic Status & Audio Meter Colors

| Token | Light | Dark | Meaning |
| --- | --- | --- | --- |
| `--rr-live` | `#15803d` | `#22c55e` | Connected / healthy audio (`-60` to `-12 dB`) |
| `--rr-warn` | `#b45309` | `#f59e0b` | High latency / loud audio (`-12` to `-3 dB`) |
| `--rr-danger` | `#b91c1c` | `#ef4444` | Clipping (`> -3 dB`), error, or disconnected |

---

## 3. Typography

- **UI Sans:** `"Segoe UI Variable"`, `"Inter"`, `system-ui`, sans-serif
- **Numeric / Technical Mono:** `"Cascadia Mono"`, `"Consolas"`, `ui-monospace`, monospace
- **Always use `font-variant-numeric: tabular-nums`** on latency (`ms`), bitrate (`kbps`), packet loss (`%`), and dB meter readouts so numbers never jitter horizontally while streaming.

| Element | Size | Weight | Line Height | Tracking |
| --- | --- | --- | --- | --- |
| App / Window Title | `13px` | `600` | `1.2` | `-0.01em` |
| Section Heading | `15px` | `600` | `1.3` | `-0.015em` |
| Body / Controls | `13px` | `400 / 500` | `1.45` | `0` |
| Metric Value (Big) | `22px` | `700` | `1.1` | `-0.02em` |
| Helper / Caption | `12px` | `400` | `1.4` | `0` |
| Device / IP / Port Mono | `12px` | `400` | `1.35` | `0` |

---

## 4. Layout & Spacing

- **Window default size (PC):** `960 × 620` (min `780 × 500`).
- **Spacing scale:** `4px` base unit (`4, 8, 12, 16, 20, 24, 32`).
- **Border radius:** `6px` small controls, `8px` inputs/buttons/rows, `10px` main cards.
- **3-Column Desktop Layout (Clean-Room Audio-Utility Workflow):**
  1. **Left Slim Navigation Rail (`164px`, `--rr-rail`):** RustyRelay logo mark + wordmark at top, then 3 crisp nav rows: **`Send`** (active with `3px` left `--rr-accent` bar + `#232428` highlight), **`Receive`**, **`Settings`**.
  2. **Center Workspace (flexible main column):**
     - **Send View:** Mode intro card (`Send` — *Send audio from this PC to another device* · `Send audio` / `Send mic input`), **`Connections`** list where each connected device card shows name, LAN IP, **per-device volume slider (`--rr-accent`) + mute icon**, and a clean horizontal stereo **`L / R` dB level meter**.
     - **Receive View:** `Connect by address` input (`192.168.x.x:9000` + `Connect`), discovered **`Servers`** list (`mDNS` auto-discovery).
     - **Settings View:** Low-latency toggles (`EventSync` / `Continuous capture` to avoid silence glitches), theme switcher (`Light` / `Dark` / `Soft Gray`), Logs folder button, Updates (`Check now` / `Update now`), and `About RustyRelay` (`Sujalx7`).
  3. **Right Inspector Rail (`260px`):**
     - **This PC card:** Hostname + local LAN IP (`monospace`).
     - **Audio device card:** Dropdown/picker for loopback output, mic input, or playback speaker.
     - **Mode card (Receive view):** `Playback` vs `Mic input` radio selector.
     - **Stats card:** `Capture latency` (big `tabular-nums` ms), `Jitter`, `Packet loss`, and `Bitrate`.

---

## 5. Motion & Accessibility

- Use transform/opacity only (no animating width/height/layout properties).
- Respect `prefers-reduced-motion: reduce` (disable decorative transitions; keep functional level meter readable).
- Full keyboard accessibility (`Tab`, `Enter`, `Space` to start/stop when focused, visible `2px` `--rr-accent` focus ring).
- Never rely on color alone: pair meter/status colors with text labels (`Connected`, `Reconnecting`, `Clipping`, `Stopped`).
- Minimum `4.5:1` contrast on all body text and button labels across Light, Dark, and Soft Gray themes.

---

## 6. Mobile Design Direction (Phase 4 — Android)

- Reuse the exact same surface/accent color tokens (`#101012` / `#18191b` / `#f97316` dark default; light follows OS).
- Large thumb-friendly **Connect / Disconnect** primary button (`min height 52px`).
- Keep live status (`Connected · 18 ms · 128 kbps`), mute button, and volume slider immediately visible on one screen with no nested menus.
