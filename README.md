# Antigravity Meter

A lightweight **IntelliJ IDEA / Android Studio** plugin for macOS that tracks your **Antigravity (Gemini & Claude / OpenAI)** 5-hour and weekly usage quotas directly from the IDE status bar, with reset times displayed in **IST**.

<p align="center">
  <img src="docs/screenshot.png" alt="Antigravity Meter Popup and Status Bar Icon" width="380" />
</p>

---

## Features

- **4 Real-Time Quota Bars:**
    - **Gemini** — 5-Hour & Weekly remaining quota
    - **Claude / OpenAI** — 5-Hour & Weekly remaining quota
- **IST Reset Times & Countdowns:** Displays exact reset timestamps in `Asia/Kolkata` (e.g., `Resets 25 Dec, 04:25 AM IST (in 4h 43m)`).
- **Minimal Status Bar Indicator:** Uses the monochrome Antigravity icon (auto-adapts to Light & Dark themes) with a subtle corner badge when any bucket drops to **≤ 20%** (orange) or **≤ 10%** / error (red).
- **Click-to-Refresh Popup:** Clicking the status bar icon immediately opens the 4-bar breakdown and triggers a debounced background refresh so you always see up-to-date numbers without aggressive polling.
- **Smart Threshold Notifications:** Fires native IDE notifications once per reset cycle when any quota drops to **20%** (Warning), **10%** (Warning), or **5%** (Critical).
- **Balanced Background Polling:** Configurable polling interval (`5`, `15`, `30`, or `60` minutes), automatic refresh on IDE focus if stale, and a one-shot refresh right after the earliest upcoming reset boundary.

---

## Prerequisites

- **OS:** macOS
- **IDE:** IntelliJ IDEA **2025.3+** or Android Studio **2025.3+** (IntelliJ Platform `253+`, tested across `253`, `261`, `262`)
- **Antigravity CLI (`agy`):** Installed and authenticated on your Mac. Verify by running:
  ```bash
  agy usage --json
  ```

---

## Installation

### Option 1: Install from Release ZIP (Recommended)

1. Download the latest `antigravity-meter-1.0.0.zip` from the **Releases** page.
2. Open **IntelliJ IDEA** or **Android Studio** and go to **Settings → Plugins**.
3. Click the **⚙️ (gear icon)** → **Install Plugin from Disk...**
4. Select the downloaded `.zip` file and restart the IDE.

### Option 2: Build from Source

1. Clone the repository:
   ```bash
   git clone https://github.com/rajkiran20/antigravity-meter.git
   cd antigravity-meter
   ```
2. Build the plugin distribution ZIP (requires JDK 21 and Gradle 9.x):
   ```bash
   gradle buildPlugin
   ```
3. Verify compatibility against recommended IntelliJ Platform IDEs:
   ```bash
   gradle verifyPlugin
   ```
4. Install the generated archive from `build/distributions/antigravity-meter-1.0.0.zip` via **Settings → Plugins → ⚙️ → Install Plugin from Disk...**.

---

## Usage

1. **Check Quotas:** Look for the **Antigravity icon** in the bottom-right status bar of IntelliJ IDEA or Android Studio.
    - **Hover** over the icon for a quick text summary of all 4 quotas and IST reset times.
    - **Click** the icon to open the quota popup and automatically fetch fresh usage data.
2. **Manual Refresh:** Click the **↻ (Refresh)** icon in the top-right corner of the popup (or run **Find Action `⌘⇧A` → Refresh Antigravity Quota**).
3. **Open Settings:** Click the **⚙️ (Settings)** icon inside the popup, or navigate to **Settings → Tools → Antigravity Meter**.

---

## Configuration

Open **Settings → Tools → Antigravity Meter** to customize:

| Setting | Description | Default |
|---|---|---|
| **Polling Interval** | Background refresh cadence (`5`, `15`, `30`, or `60` minutes) | `15 min` |
| **Custom `agy` Path** | Override the auto-detected `agy` binary path (includes a **Detect `agy`** helper) | Auto-detect |
| **Low Quota Notifications** | Toggle IDE balloon alerts at **20%**, **10%**, and **5%** remaining | Enabled |
| **Diagnostics** | **Copy Last Raw CLI JSON** button to inspect the exact output returned by `agy` | — |

---

## Troubleshooting

- **`agy` binary not found:** GUI apps on macOS may not inherit your full shell `$PATH`. Click **Detect `agy`** in **Settings → Tools → Antigravity Meter**, or paste the full path from `which agy` (e.g., `/opt/homebrew/bin/agy` or `~/.local/bin/agy`).
- **Session expired / auth error:** Run `agy login` in your terminal, then click the status bar icon to refresh.
- **Unexpected quota values:** Use **Copy Last Raw CLI JSON** in plugin settings and attach a sanitized snippet when opening an issue.

---

## License

This project is open source and available under the [MIT License](LICENSE).