# Hearth — House Heat Twin

A custom Android home-heating controller for a **Genius Hub** (Danfoss wireless radiator
valves), built to run as a first-class app on a wall-mounted tablet. The UI is an
interactive **3D "digital twin"** of the house — rooms rise as glass storeys coloured by
temperature, with a timber front door and staircase — and a native Kotlin layer talks to the
hub's local API to actually drive the valves.

Originally a repurposed Amazon Fire HD 8 flashed with LineageOS.

## How it's built

A thin **WebView shell** hosts the twin (`app/src/main/assets/index.html` — a single,
dependency-free HTML/SVG file), and a native bridge does everything a web page can't:

```
 WebView (SVG twin)  ──window.Hub──►  HubBridge (@JavascriptInterface)
        ▲                                   │
        └──── window.Hearth.onStatus ◄──── HubClient (OkHttp → hub v3 API)
```

- **`HubClient.kt`** — the Genius Hub v3 client. HTTP Basic auth with
  `password = sha256_hex(user + pass)`; reads `/v3/zones`, writes `/v3/zone/{id}`.
- **`HubBridge.kt`** — exposed to the page as `window.Hub`; routes control taps to the hub
  off the main thread and pushes live status back into the UI.
- **`Prefs.kt`** — hub credentials live in **EncryptedSharedPreferences** (key sealed in the
  Android Keystore). They never touch the WebView or JS.

### First-class touches
- Fullscreen immersive WebView, dark splash, adaptive launcher icon.
- **Dashboard mode** (keep-awake), **launch on boot**, opt-in **kiosk / screen-pinning** —
  all toggles, all off by default.
- **Quick Settings tile** — one tap boosts the Lounge.
- **Home-screen widget** — live room temperatures.
- **Notifications** — frost risk and low valve battery (WorkManager, every 30 min).
- Haptic tick on control taps.

### It's still a normal tablet
Home and Recents always leave the app. Kiosk mode is opt-in and the standard unpin gesture
still exits. There's an in-app **Settings → Exit to launcher**. Long-press anywhere on the
dashboard to open Settings.

## Build

Requires Android Studio (Giraffe+) or a local JDK 17 + Android SDK.

```bash
# in Android Studio: Open the project and Run, or from the CLI:
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

> The project ships without the Gradle wrapper jar. Opening it in Android Studio generates
> it automatically, or run `gradle wrapper --gradle-version 8.2` once.

Min SDK 26, target 34. The hub is reached over plain HTTP on the LAN, so
`usesCleartextTraffic` is enabled.

## First run
1. Launch Hearth → enter your hub's **IP, port (1223), username, password** → **Test
   connection** → **Save**.
2. The twin loads and starts polling the hub every 30s.

## ⚠️ Verify the write payloads
Reads are confirmed against a live hub. The **write** payloads (`iMode` / `fBoostSP` /
`iBoostTimeRemaining` / `objTimer`) are reverse-engineered and centralised in `HubClient.kt`.
Immediate control (setpoint/mode/boost/plug) and **weekly schedule writes** are all live.
Because the `objTimer` schedule format hasn't been round-tripped against a hub yet, **test it
on one room first** (e.g. the Spare Room) — a wrong shape could overwrite that room's
programme — then trust it house-wide.

## Roadmap
- Confirm/adjust the hub write payloads and the mode→label mapping.
- Drag-based schedule editing (currently prompt-based).
- Richer history view (the hub keeps logs).

## Licence
MIT — see [LICENSE](LICENSE).

Not affiliated with Genius Hub / Heat Genius, Danfoss, or Amazon.
