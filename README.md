# scrcpy Manager companion

Android companion app for scrcpy Manager. It uses a Shizuku user service to
watch the USB or Ethernet interface selected by the desktop manager and restore
the physical display if that connection disappears while scrcpy has turned the
screen off.

The companion does not use a permanent notification or a standalone heartbeat.
The desktop manager arms cable-loss protection only for the active session.

## Managed display policy (1.4.3)

Manager 1.4.0 enables the policy after wired-session startup protection has been
verified. Normal content keeps the physical panel off with scrcpy mirroring
active. Visible `FLAG_SECURE` windows, secure compositor layers, and protected
buffers temporarily restore physical panel power to NORMAL. Two consecutive
clear samples return it to OFF. Secure pixels remain protected by Android;
the companion reads window/layer metadata, not screenshots.

The policy uses the existing `SurfaceControl.setDisplayPowerMode` port, and
checks the actual SurfaceFlinger panel mode after writes. Android call/proximity
transitions that turn the panel back on are repaired when the logical display
is ON. Real sleep and proximity blanking are respected; the policy does not
override the proximity sensor. Probes run locally with bounded output/timeouts.

A physical POWER/WAKEUP event suspends automatic control for the session.
Scrcpy's explicit screen-on command does the same; its screen-off command
re-enables management. The physical input reader discards other events and
does not store input. Unknown secure state or unavailable physical-input
monitoring leaves/restores the panel on while Android is logically awake.
Audio WATCH updates do not reset display intent. Intent persists across daemon
replacement and is bound to the validated video PID/start time and wired WATCH;
video exit/cable loss retains the existing display and vibration restoration.

The shell/root-only socket adds `DISPLAY <session-uuid> managed|user` and
`DISPLAY_STATUS`. Status exposes intent, secure/logical/physical state, input
monitor availability, last sample time, and a bounded diagnostic error.

`probe/` is a separate synthetic test APK, never bundled with the companion.
`tools/test_display_policy_live.py` verifies normal/secure windows, a secure
SurfaceView, recovery after an automatic panel wake, and continuing video frames.
It checks physical panel power and unchanged video PID without inspecting
secure content. Build with `:probe:assembleDebug`, install the probe, then run:

```powershell
python tools/test_display_policy_live.py --serial 192.0.2.10:5555 --report validation.json
```

The compositor parser follows AOSP's `surfaceflinger_layers.proto` wire fields
(also maintained in the Google Perfetto repository). Unsupported/malformed
foreground metadata is treated as unknown. Detached and secondary-display
layers are excluded from the default-display decision.
The active composition list supplies visibility because physical-display
visible regions may be absent or stale while the panel is off. Version 1.4.1
includes this correction, found by the live surface-only secure test.
Version 1.4.2 preserves unknown metadata without unboxing null and waits for the
previous daemon's socket to close during in-place upgrades before starting guards.
Version 1.4.3 immediately retries up to two ambiguous metadata reads before
changing physical power. This avoids briefly waking the panel when launch
animations create layers between the compositor's separate metadata snapshots.
Confirmed secure content is handled immediately; persistent unknown state still
restores the panel. Logical sleep/proximity is rechecked after the reads.

## Vibration and haptics

While a companion-managed scrcpy session is active, the companion checks the
physical panel power once per second. If Android is awake but scrcpy has turned
the internal panel off through its hidden display APIs, the companion turns off
the **Use vibration and haptics** master switch (`system vibrate_on`). Turning
the panel back on restores the prior setting, including its platform default.
Ordinary sleep/doze and sessions with the panel on do not suppress vibration.

Recovery also runs on session exit, cable loss, and companion shutdown. The
original setting and Android user ID are saved before suppression, so a daemon
restart can resume or restore the change. An already-disabled setting stays off;
individual vibration intensities are unchanged. Unrecognized physical-display
state never starts suppression. Existing `WATCH` and legacy `ARM` clients work
without a protocol change; the companion must be authorized and managing the
session (normally through the manager's cable-loss protection).

## Manager provisioning contract

Version 1.2.0 adds two exported broadcasts protected by
`android.permission.DUMP`, so only ADB shell/root can use them:

- `com.diogobatista.scrcpymanager.companion.action.STATUS`
- `com.diogobatista.scrcpymanager.companion.action.START`

Both return protocol-versioned JSON as ordered-broadcast result data. `START`
binds the daemon when Shizuku is running and already authorized; it never opens
the setup activity or prompts the user.

## Dock ADB recovery (1.4.4)

On Android 11 or later, the companion can request phone-side recovery of the
legacy ADB listener on port 5555. The feature starts off. It uses Shizuku-Next’s
authenticated START action and waits for Ethernet after the first unlock
following a reboot. Android can schedule the check when the dock appears later.

1. In Shizuku-Next, pair Wireless debugging on your trusted Wi-Fi. Select
   **Wireless** as the default start method, enable **TCP mode**, and set the
   **TCP port** to `5555`.
2. Keep authentication enabled for Shizuku-Next Intents and copy its token.
3. Open **Dock ADB recovery** in the companion, enter the token, and select
   **Save and check**. Use **Disable** to cancel recovery and clear the token.

The companion checks the loopback listener on the phone and sends at most one
start request per check. It verifies the installed Shizuku-Next signing
certificate before sending the token. Shizuku-Next needs trusted Wi-Fi to
bootstrap the listener when Android clears it. If Shizuku-Next is already
running with the listener closed, restart it from its own app after checking its
TCP settings. The companion displays whether the port opened during its check.

## Requirements

- Android 8.0 (API 26) or newer
- Shizuku 11 or newer, running and authorized for the companion
- The matching desktop scrcpy Manager integration

## Install

1. Download the APK from the latest GitHub release and install it.
2. Start Shizuku on the phone.
3. Open **scrcpy Manager companion** and select **Authorize with Shizuku**.
4. Enable cable-loss protection for the phone in the desktop manager.

## Build

The project requires JDK 17 and Android SDK API 37. Set `ANDROID_HOME` to the
installed Android SDK before running Gradle.

On Windows:

```powershell
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug
```

On Linux or macOS:

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

Release signing is optional and is configured through these environment
variables:

- `COMPANION_STORE_FILE`
- `COMPANION_STORE_PASSWORD`
- `COMPANION_KEY_PASSWORD`

The expected signing-key alias is `scrcpy-manager-companion`.

GitHub Actions runs the unit tests, release lint, and unsigned release build.
Download the unsigned APK from the successful workflow for the release commit,
sign it with the existing release key using `apksigner`, and verify that its
signing certificate matches the previous release before publishing the APK and
its SHA-256 checksum. The signing key is kept outside the repository and CI.

## Third-party notice

`DisplayPower.java` contains a maintained Java port of display-power logic from
[Genymobile/scrcpy](https://github.com/Genymobile/scrcpy), licensed under the
Apache License 2.0. See [NOTICE](NOTICE) for details.
