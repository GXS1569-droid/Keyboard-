# MacroFlow — Android Automation Keyboard

MacroFlow is a native Android application (Kotlin, Jetpack Compose, Material 3, DataStore, `AccessibilityService`, and `InputMethodService`) built for scheduled text automation and custom macro typing.

## Overview & Features

- **Timed Automation Manager & Scheduler**
  - Create, duplicate, edit, enable/disable, and delete automation profiles persisted in Jetpack DataStore.
  - Configure exact multiline text, initial delay, repeat interval (`SECONDS`, `MINUTES`, `HOURS`), max repetitions or unlimited mode, optional 24-hour active time windows, and behavior flags.
  - Monotonic `SystemClock.elapsedRealtime()` scheduling backed by an ongoing `ForegroundService` with notification `Pause`, `Resume`, and `Stop` actions, plus prominent in-app `Emergency Stop`.
- **Android Accessibility Text Entry**
  - Explicit accessibility consent disclosure and manual System Settings setup.
  - Package-verified foreground monitoring (defaulting to ChatGPT `com.openai.chatgpt` or another installed app) without blind screen-coordinate taps or hardcoded private resource IDs.
  - Semantic input field detection & focusing, `ACTION_SET_TEXT` insertion with transient clipboard fallback, configurable `SubmissionMethod` (`Send Button or Enter`, `Send Button Only`, `Enter Key Only`, `Paste Only`), and safe halt on missing/disabled/ambiguous UI elements.
- **Native Custom Android Keyboard (`MacroFlowInputMethodService`)**
  - Alphabet, Number, and Symbol layers plus `Space`, `Backspace`, `Shift`/`Caps`, `Enter`, `Tab`, `Esc`, `Ctrl`, `Alt`, and Arrow keys (`◀ ▼ ▲ ▶`).
  - Scrollable macro toolbar with customizable macro collections (create, rename, delete, reorder, icons, optional Enter-after-insert) and manual insertion from saved Automation Profiles.
  - Strict password-field detection (`TYPE_*_VARIATION_PASSWORD`) with zero keystroke logging or uploads.
- **Execution History, Duplicate Prevention & Error Recovery**
  - Records execution ID, scheduled/actual timestamps, duration, insertion result, submission result, failure reason, and recovery hints.
  - Filter by category (`All`, `Successful`, `Failed`, `Uncertain`, `Cancelled`), search text, profile, or target app; configurable retention (`50`–`500` entries) and CSV/TXT export.
  - Never auto-retries after an uncertain interruption or uncertain submission without explicit user confirmation.
- **Customization Center**
  - Dark, Light, and System themes; 5 accent colors; card corner radius; interface density; reduced-motion/animation toggles; keyboard height, key font scale, key spacing, corner radius, haptic, and sound feedback.

## Installation & Build Instructions

1. Build the Debug APK from the repository root:
   ```bash
   ./gradlew :app:assembleDebug
   ```
   Output APK path:
   `app/build/outputs/apk/debug/app-debug.apk`
2. For Release APKs, supply signing credentials via `keystore.properties` (excluded from VCS) or environment variables (`MACROFLOW_KEYSTORE_PATH`, `MACROFLOW_KEYSTORE_PASSWORD`, `MACROFLOW_KEY_ALIAS`, `MACROFLOW_KEY_PASSWORD`) and run:
   ```bash
   ./gradlew :app:assembleRelease
   ```
3. Install on a connected Android 8.0+ (API 26+) device via ADB:
   ```bash
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

## Keyboard Activation Instructions

1. Open MacroFlow and go to the **Keyboard** tab (or Android **Settings → System → Keyboard → On-screen keyboard**).
2. Tap **Enable in Settings** and toggle **MacroFlow Keyboard** on.
3. Tap **Switch Keyboard** (or the globe/IME icon in your navigation bar) and choose **MacroFlow Keyboard**.

## Accessibility Setup Instructions

1. Open MacroFlow's **Dashboard** or **Settings** tab and accept the Accessibility disclosure.
2. Tap **Open Android Accessibility Settings**.
3. Select **MacroFlow** under Installed Services and turn it on.
   - *Note:* On Android 13+, sideloaded APKs may require tapping **App Info → ⋮ (top right) → Allow restricted settings** before Android lets you enable Accessibility.

## Automation Configuration Guide

1. Open **Automations** and tap **New Profile** (or edit **ChatGPT Continue Loop**).
2. Enter your exact command/text (e.g., `Continue`).
3. Choose the target app (ChatGPT is selected by default) and configure Initial Delay, Repeat Interval, and Repetitions.
4. Choose your Submission Method (`Send Button or Enter`, `Send Button Only`, `Enter Key Only`, or `Paste Only`).
5. Return to **Dashboard**, review readiness indicators, and tap **Start** to arm the schedule.

## Battery Optimization Notes

- Android OEMs (Samsung, Xiaomi, OnePlus, Pixel Doze) can delay or suspend background timers if an app is battery-restricted.
- Open **Settings → Open App Info & Battery Settings** and set MacroFlow's battery usage to **Unrestricted** if you rely on multi-minute or multi-hour intervals.

## Known Limitations

- **Target App UI Variations**: ChatGPT Android and third-party apps change their Compose/View accessibility hierarchies across updates. MacroFlow uses semantic matching and refuses to guess or tap fixed screen coordinates; if an app's composer or Send button does not expose semantic accessibility nodes or is locked behind a background screen/lockscreen, execution halts safely.
- **Android 10 and Below (`ACTION_IME_ENTER`)**: `AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER` requires Android 11 (API 30+); on Android 8–10, use `Send Button Only` or `Send Button or Enter` where a semantic Send button exists.
- **Lockscreen / Screen-Off Execution**: Android prohibits background apps from interacting with locked screens or injecting accessibility events into hidden windows.

## Troubleshooting

- **Accessibility shows Disabled after enabling**: Check whether the process was killed or Restricted Settings blocked the service on Android 13+.
- **Target app not in foreground**: Enable *Activate Target App Automatically* in the profile editor, and keep the device unlocked when scheduled runs fire.
- **Uncertain Submission Halt**: Verify inside the target app whether your last message was already sent before tapping **Confirm & Resume**.
