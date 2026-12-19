# S7R-d Built Different — Android Launcher

An original Android home-screen app (launcher) by **S7R-d**. It is built natively in Kotlin + Jetpack Compose, with minSdk 26 (Android 8) and targetSdk 35.

**Developer:** Saghir Ahmad · sgramdkhn@gmail.com · WhatsApp / phone 0311 9270763

---

## Install (phone)
1. Copy `S7R-d-Built-Different.apk` to the phone and open it. Allow "Install unknown apps" for the app you opened it from.
2. Open S7R-d, tap **SET** on the banner, and choose S7R-d as the Home app. You can also do this in Settings › Apps › Default apps › Home app.
3. If Play Protect asks, tap **More details › Install anyway**. It warns because this is a new app that isn't on the Play Store yet.
4. To update, install the new APK over the old one. Your settings stay.

## Features
- **Home:** HUD home with a 3D bolt, CPU / RAM / NET / BAT meters, 5 clock styles and a weather glance. It also has folders, dock styles and gestures (swipe, two-finger, pinch, double-tap).
- **Look modes:** S7R-d HUD, iPhone-style, Android-style, Windows 11-style desktop (taskbar + Start menu) and Linux terminal.
- **Terminal (Termux-style):**
  - A real phone shell with no root, plus extra-keys row, Tab completion, history, Ctrl+C, 6 colour themes, pinch zoom, aliases, one-tap shortcuts and ANSI colours.
  - **Termux link:** type `termux setup` once. After that every Termux command (pkg, python, git…) runs from S7R-d.
- **Voice and commands:** "open camera", "Ali ko call karo", "torch on", "alarm 7 am", "timer 5 min", and quick maths in search.
- **Icons:** S7R-d 3D icon pack, auto-themed icons for every app, 9 accent colours, third-party icon packs, shapes and sizes.
- **Wallpapers:** 35 original S7R-d wallpapers, an animated 3D live wallpaper, an auto wallpaper changer (timer / unlock, your gallery too) and parallax.
- **Drawer and feed:**
  - **Drawer:** categories, Most used, search with commands, hidden apps and app lock (fingerprint / PIN).
  - **Feed:** weather, calendar, to-do, device care (boost / clean), quick toggles and recent apps.
- **Sounds:** original S7R-d ringtones, call tones, message, alert and alarm tones, set in one tap.
- **Extras:** dialer pad, message pad, QR scanner and QR maker, PC link (QR pairing over Wi-Fi), saved setups with backup / restore, screensaver, and Lite mode for low-RAM phones.
- **Chats:** paused in sideload builds, because Play Protect blocks apps that read notifications. It returns in a Play Store build.
- **Privacy:** no ads, analytics or trackers. It goes online only for weather (location rounded) and the PC link on your own Wi-Fi. It has no accessibility service and no device admin.

## What Android does not allow (no root)
- Re-skinning the system status bar, notification shade or the Settings app.
- Replacing the default voice assistant.
- Changing the navigation-bar mode from an app. S7R-d opens the system page for it.
- Root commands in the terminal.

## Build from source
Requirements: JDK 17 and Android SDK 35. Put `sdk.dir=/path/to/sdk` in `local.properties`.

```bash
./gradlew assembleDebug        # debug APK  → app/build/outputs/apk/debug/
./gradlew assembleRelease      # release APK (signed if keystore.properties exists)
./gradlew testDebugUnitTest -Proborazzi.test.record=true   # screenshots → app/build/shots/
```

### Release signing
Release builds read `keystore.properties` in the project root:
```
storeFile=/absolute/path/s7rd-release.jks
storePassword=…
keyAlias=s7rd
keyPassword=…
```
The keystore and this file are **never** committed (see `.gitignore`). Keep the `.jks` backed up somewhere safe. Every future update must be signed with the same key, or phones will refuse to update over the old version.

## Project layout
| Path | What |
|---|---|
| `app/src/main/java/com/s7rd/launcher/` | Core: settings, view model, app repository, commands, shell, Termux bridge, wallpaper changer, weather, PC link, sounds |
| `…/ui/HomePage.kt`, `ui/Hud.kt` | S7R-d home, clock styles, HUD |
| `…/ui/Skins.kt` | iPhone-, Android- and Windows-style homes |
| `…/ui/Terminal.kt`, `Shell.kt`, `TermuxBridge.kt` | Terminal look, phone shell, Termux RUN_COMMAND link |
| `…/ui/Drawer.kt`, `ui/Feed.kt`, `ui/SettingsScreen.kt` | Drawer, feed, settings |
| `…/ui/Pads.kt`, `ui/Qr.kt`, `ui/LinkScreen.kt` | Dialer / messages, QR, PC link |
| `app/src/main/res/raw/` | Original ringtones and the live-wallpaper video |
| `app/src/main/assets/wallpapers/` | Bundled wallpapers |
| `app/src/test/…/ScreenshotTest.kt` | Screenshot tests (Roborazzi + Robolectric) |

## S7R-d Link add-on
`link/` builds a second, small app (`com.s7rd.link`). It holds the sensitive permissions (notification access, SMS, calls) so the launcher never needs them and stays installable with Play Protect on. Every feature is off until the user switches it on. It talks only to the S7R-d launcher on the same phone, through broadcasts protected by a signature permission (`com.s7rd.permission.HUB`), so both apps must be signed with the same key. Build it with `./gradlew :link:assembleNotifsRelease` (notifications + music only, no SMS/call permissions) or `:link:assembleFullRelease` (everything).

## Versions
- **2.4:** navigation options (My Feed left / right / off), place icons anywhere with empty spaces, 12 S7RD ringtones in top-phone styles (all sounds now named "S7RD …"), S7RD unlock animation, 12 more colours, 6 more HD wallpapers.
- **2.5:** tap empty home opens all apps, app-list opening styles (Bubbles, Spin, Float, From bottom), PC screen live on the phone with mouse and keyboard control, four new looks (Glass Cards, Orbit, Minimal Text, HUD Cockpit), Device Care rocket / vortex / frost animations and live RAM-CPU graph, Network page (speed test, devices on your Wi-Fi), My activity page (apps opened, kept only on the phone).
- **2.6:** seven new clock styles (luxury gold, ceramic, racing chronograph, diver, pilot, flip and LCD digital; original designs, themes pick their own), S7R-d Player for the phone's music and videos, phone pad favourites / recent numbers / A–Z contacts, PC screen scroll direction fix.
- **2.7 (+ S7R-d Link 1.2):** SIM cards from the PC: SIM / signal / network / Wi-Fi / airplane status, calls and SMS on a chosen SIM, USSD codes (*123#) with the answer shown on the PC, Settings shortcuts (hotspot, mobile data, SIM, Bluetooth), silent live clipboard. Per-SIM details, SIM choice and USSD answers need S7R-d Link (full) with Calls on; without it USSD codes open in the phone's dialer.
- **2.8:** personal photo wallpapers (bundled in the APK only, not in this repo), "My Photos Live" animated wallpaper (slow 3D zoom, light sweep, particles, 3D clock, or any photo you pick), 3D analog and 3D digital clocks, side panel handle, two-finger swipe left / right / up gestures, swipe between app categories in the drawer, S7R-d Phone (Recents, Keypad, Contacts, SIM choice) and Messages (conversations and replies) using S7R-d Link data, offline caller ID with your own tags.
- **2.9:** 11 more personal wallpapers with new S7R-d backgrounds (cut-outs, APK only), safer margins (clock on top, dock below) and exact screen-size fitting when setting wallpapers, live wallpapers follow home-page swipes (parallax) and ripple on tap, live wallpaper battery modes (Auto / Smooth / Balanced / Saver, idle slow-down), drawer designs (Glass cards, Honeycomb, Bubbles, Compact).
- **3.0:** 8 one-tap theme packs with picture previews, 5 new icon shapes (Hexagon, Diamond, Shield, Leaf, Pebble), 3D icon depth, animated icons (Shine, Float, Pulse glow). Direct APK download: https://github.com/S7R-d-Mobile/S7R-d-Launcher/raw/apk/S7R-d-Launcher.apk
- **2.3:** 10 animated live wallpaper scenes (same designs as the PC app, tinted by the accent colour, synced with the PC), 10 new pictures and 10 new sounds from the PC 3.1 set.
- **2.2:** page swipe effects (Cube, Depth, Zoom, Fade, Flip), apps open with an animation from their icon (Zoom or Circle reveal), breathing glow behind icons; all off in Lite mode.
- **2.1:** Phone on PC (status, photos, files both ways, dial, Do Not Disturb), optional **S7R-d Link** add-on app (`link/` module) for notifications with reply, music controls, SMS and calls on the PC; animated Device Care screen (health score, gauges, Full care / Speed up / Clean / Cool down, more tools).
- **2.0.1:** app lock never locks you out: falls back to the phone screen lock when no fingerprint is set up, "Forgot PIN" recovery, lock-again timer, choose apps to lock from settings.
- **2.0:** widgets (add any app's widgets or S7R-d widgets to home and feed, resize, reorder), move icons by dragging up/down/left/right, animated search results, 8 new S7R-d brand wallpapers, 6 premium ringtones (Trance Rush, Tears, Rage Core, Soul Bloom, Night Drive, Royal Call).
- **1.9:** App lock with fingerprint, face, number PIN or letters password (S7R-d lock screen, optional settings lock); icon size 32–96 with presets and name size; hide top or navigation bar, dark bar icons, shortcuts to phone bar settings.
- **1.8:** Chats hub (read and reply to WhatsApp / Telegram / SMS from S7R-d), unread badges, compact one-line search bars, terminal dev and cloud toolkit (git, gh, rclone, ssh, python, node), 10 new wallpapers, 6 new melodic ringtones.
- **1.7:** simple settings sections and search, terminal stays above the keyboard.
- **1.6:** terminal themes, ANSI colours, pinch zoom, aliases, shortcuts, saved history.
- **1.5.x:** Termux-style terminal, real shell, Termux link.
- **1.4.x:** look modes (iPhone / Android / Windows / Linux), voice and commands, Lite mode, 20 new wallpapers, faster navigation.
- **1.3:** wallpaper changer, premium ringtones, icon packs, weather.
- **1.2:** app lock, QR, dialer / messages, auto-themed icons, saved setups.
- **1.0–1.1:** first release, S7R-d icons, HUD home, PC link.

© S7R-d · Built Different. All artwork, sounds and code in this repository are original.
