# App Drawer

A Pixel Launcher–inspired Android app drawer built with **Jetpack Compose** and **Material 3**, adding full folder organization, customizable Pixel icon shapes, hidden apps, and swipe-down-to-close navigation.

[![Latest Release](https://img.shields.io/github/v/release/RobertDomico/App_Drawer?label=Download%20APK&color=3DDC84)](https://github.com/RobertDomico/App_Drawer/releases/latest)
![Android](https://img.shields.io/badge/Android-API%2036%2B-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)
![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)

---

## Download

Requires **Android 16 (API 36) or higher**.

- **Latest release (recommended):** [Download from GitHub Releases](https://github.com/RobertDomico/App_Drawer/releases/latest)
- **Direct APK (v1.1.0):** [AppDrawer-v1.1.0.apk](https://github.com/RobertDomico/App_Drawer/releases/download/v1.1.0/AppDrawer-v1.1.0.apk)

### How to install
1. Download `AppDrawer-v1.1.0.apk` on your Android device.
2. Tap the downloaded APK file to open Android's installer.
3. If prompted, allow installing unknown apps from your browser or file manager, then tap **Install**.

---

## Features

- **Pixel Launcher Aesthetic & Dynamic Color** — Edge-to-edge Material 3 UI with Material You dynamic color theming on Android 12+ and an adaptive monochrome launcher icon.
- **Swipe Down at Top to Close & Auto-Close on Launch** — Pulling down when already at the top of the app list interactively slides and fades the drawer down to reveal the home screen underneath and removes it from Recents, and launching any app automatically closes the drawer and removes it from Recents too (while keeping app icons cached in memory for instant reopening).
- **Folder Organization & Full Drag-and-Drop** — Create, rename, edit, and delete folders with 2×2 preview badges and adaptive square open-folder grids (`1×1`, `2×1`, `2×2`, `3×3`, expanding to 4–5 columns for larger folders). Long-press and drag any app onto another app to create a new folder (opening it immediately ready to name), onto an existing folder to add or move it in (with edge auto-scrolling and drop-target highlighting), or outside an open folder to remove it back to the main drawer. Each app belongs to at most one folder, and you can pin folders to the top or sort them alphabetically alongside your apps, with an option to hide foldered apps from the main list.
- **Alphabetical Main Screen & Drag-and-Drop Inside Folders** — Both apps and folders on the main screen stay strictly alphabetical (with folders either pinned at the top or mixed A–Z with apps), while apps inside open folders support long-press drag-and-drop reordering as well as one-tap A–Z alphabetical sorting from the folder header.
- **Uniform Pixel Icon Shapes, Fine-Tuned Icon Size & Themed (Monochrome) Icons** — Enforces a consistent mask across both adaptive and legacy non-adaptive icons (`Circle`, `Square`, `Squircle`, `4-sided cookie`, `7-sided cookie`, and `Arch`), defaults to Pixel Launcher icon sizing with an **Icon size** slider (`80%–120%`) in Settings for fine-tuning, and offers an optional Material You **Themed icons** toggle using each app's native monochrome layer with a contrast-aware monochrome fallback.
- **Fast Search, Acronym / Initials Matching, Auto-Keyboard & Suggestions** — Real-time search bar supporting display-name and acronym/initials queries (e.g., `gm` for Google Maps, `ytm` for YouTube Music, `wa` for WhatsApp, `ps` for Play Store) with relevance ranking and instant top-match launch from the keyboard action button, an optional **Always open keyboard** setting that focuses search on launch (and hides the keyboard when scrolling the grid), plus a suggested apps row based on launch frequency and recency.
- **A–Z Fast Scroller** — Touch-and-drag side index bar for jumping straight to any letter in the drawer.
- **"New" Indicator for Recently Installed Apps** — Highlights newly installed user apps (installed within the last 7 days, using zero extra permissions) with a subtle Material 3 `NEW` badge that clears automatically the first time you launch the app (can be toggled in Settings).
- **Notification Dots, Unread Counts & Custom Dot Colors** — Displays Pixel-style notification dots or unread count badges (`1`–`99+`, including aggregated counts on folders) with selectable dot colors (`Theme`, `Red`, `Orange`, `Yellow`, `Green`, `Blue`, `Purple`, `Pink`) via an opt-in local-only `NotificationListenerService`.
- **Optional Real-Time Stock App Drawer Overlay (No Root)** — Opt-in **Replace stock app drawer** `AccessibilityService` (`TYPE_ACCESSIBILITY_OVERLAY`) in Settings (scoped strictly to your default home launcher) that renders a pre-warmed Compose App Drawer overlay directly over Pixel Launcher's stock app drawer as you swipe up on your home screen, tracks the swipe-up in real time via a lightweight `FLAG_WATCH_OUTSIDE_TOUCH` home-screen touch sensor + `Choreographer` frame loop, and silently resets the stock drawer underneath so pulling down reveals your live home screen cleanly.
- **Hide Specific Apps** — Hide unwanted apps from the drawer and manage or unhide them anytime from Settings.
- **Configurable Grid, Foldable Adaptive Layout & JSON Backup / Restore** — Choose 4 or 5 base columns on folded phones, automatically expanding to 6–8 columns on unfolded foldables, tablets, and landscape displays (with centered search bar, wider 5-column open folders, 2-column app picker sheets, and full state preservation across fold/unfold changes). Export and import your folders, hidden apps, settings, and suggested app history as a portable `.json` file via Android's Storage Access Framework (zero storage permissions), in addition to Android Auto Backup / device-to-device transfer rules.
- **Privacy-First Permissions** — No `INTERNET` permission, no storage permissions, and no `QUERY_ALL_PACKAGES`; uses only a scoped `<queries>` declaration for launcher/home activities, Android's system file picker for optional JSON backups, an optional local-only `NotificationListenerService` for notification dots, and an optional home-launcher-only `AccessibilityService` for the stock drawer overlay.

---

## Requirements

| Tool / SDK | Version |
| --- | --- |
| Android Studio | Latest stable (supporting AGP 9.5+) |
| Android Gradle Plugin | `9.5.3` |
| Kotlin | `2.4.21` |
| Jetpack Compose BOM | `2026.11.01` |
| `compileSdk` | `37.1` (Android 17, minor API 1) |
| `targetSdk` | `37` |
| `minSdk` | `36` |
| JDK | `11` or newer |

---

## Getting Started

### 1. Clone the repository

```bash
git clone https://github.com/RobertDomico/App_Drawer.git
cd App_Drawer
```

### 2. Build and run

**Android Studio (recommended):**
1. Open the `App_Drawer` directory in Android Studio.
2. Wait for Gradle Sync to finish.
3. Select a physical device or emulator running Android 16 (API 36) or higher and click **Run**.

**Command line:**
```bash
# Build debug APK
./gradlew :app:assembleDebug

# Build signed release APK (requires local keystore.properties)
./gradlew :app:assembleRelease

# Install on a connected device
./gradlew :app:installDebug

# Run unit tests and Android Lint
./gradlew :app:testDebugUnitTest :app:lintDebug
```

> On Windows PowerShell / Command Prompt, use `.\gradlew.bat` instead of `./gradlew`.

---

## Usage & Gestures

- **Open an app or folder:** Tap any app icon to launch it (the drawer automatically closes behind it, just like the system app drawer), or tap a folder tile to expand it.
- **Close the drawer:** When scrolled to the top of the list, swipe down anywhere on the app grid or search bar.
- **Drag an app onto an app or folder:** Long-press an app in the drawer grid and drag it onto another app to create a new folder (opened immediately for naming), or onto an existing folder tile to add it (drag near the top or bottom edge to auto-scroll). To remove an app, open the folder and drag the app outside the folder card.
- **App / Folder options:** Long-press and release an app to add/move it to a folder, hide it, open system App Info, or uninstall it. Long-press a folder to rename, edit apps, or delete it.
- **Reorder or sort apps in a folder:** Open a folder, then long-press and drag apps within the folder to arrange them in your preferred order, drag an app outside the folder card to remove it, or tap the **A–Z** sort button in the folder header to alphabetize them.
- **Drawer settings:** Tap the tune/settings icon in the search bar to adjust grid columns, icon shape, icon size, themed icons, always-open keyboard, folder placement, suggestions row, notification dots, hidden apps, the optional stock app drawer overlay, and JSON backup export/import.

---

## Project Structure

```text
app/src/main/java/com/example/appdrawer/
├── MainActivity.kt                  # Single-task edge-to-edge host activity & package receiver
├── data/
│   ├── AppRepository.kt                        # Launcher app discovery & uniform-shape icon rendering/caching
│   ├── DrawerBackup.kt                         # Versioned JSON backup serialization, validation & sanitization
│   ├── DrawerNotificationListenerService.kt    # Optional local NotificationListenerService for badge dots
│   ├── DrawerStorage.kt                        # Local JSON persistence in SharedPreferences
│   └── StockDrawerInterceptorService.kt        # Optional home-launcher AccessibilityService real-time Compose overlay
├── model/
│   ├── DrawerModels.kt              # Immutable UI & storage models (AppEntry, AppFolder, DrawerSettings)
│   └── IconShape.kt                 # Pixel icon shape geometry & Compose/Android Path builders
└── ui/
    ├── AdaptiveLayout.kt            # Foldable/tablet window-size layout spec (columns, spacing, sizing)
    ├── AppDrawerScreen.kt           # Main drawer screen, pull-to-close gesture, grid & sheets
    ├── DrawerViewModel.kt           # StateFlow UI state, search, sorting, folder & settings actions
    ├── components/
    │   ├── AlphabetFastScroller.kt  # A–Z touch scroller
    │   ├── AppIcon.kt               # App tile & 2×2 folder preview tile
    │   ├── DragDropGrid.kt          # Long-press drag-and-drop state & overlay for LazyVerticalGrid
    │   ├── DrawerDialogs.kt         # Settings, hidden apps, folder picker, and option bottom sheets
    │   ├── FolderOverlay.kt         # Pixel-style expanded folder overlay with inline rename & reorder
    │   └── SearchBar.kt             # Pill search bar with create-folder and settings actions
    └── theme/
        ├── Color.kt
        ├── Theme.kt                 # Material 3 dynamic light/dark theme
        └── Type.kt
```

---

## Contributing

Contributions are welcome! Please read [CONTRIBUTING.md](CONTRIBUTING.md) before opening an issue or pull request.

## Security

To report a security issue or learn more about the app's permission model, see [SECURITY.md](SECURITY.md).

## License

Copyright (c) 2026 Robert Domico.

This project is licensed under the **GNU General Public License v3.0 (GPLv3)** — see [LICENSE](LICENSE) for details.
