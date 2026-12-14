# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

### Added
- **"New" indicator for recently installed apps**: displays a subtle Material 3 `NEW` pill badge on user-installed apps from the last 7 days (using `PackageInfo.firstInstallTime` with zero extra permissions), automatically clearing once launched from App Drawer, with a **New app indicator** toggle in Drawer Settings (persisted locally and in JSON backups).
- **Drag-and-drop folder creation, adding & removal**: long-press and drag any app onto another app to create a new folder (with a Pixel-style folder-ring preview that opens immediately with the title selected for naming), onto an existing folder tile to add it (with edge auto-scrolling and drop-target highlighting), or drag any app outside an open folder card to remove it back to the main drawer.
- **Icon size** fine-tuning slider (`80%–120%` with live `%` and `dp` readout plus one-tap **Reset** to Pixel default) in Drawer Settings, persisted locally and included in JSON backups.
- **Notification Count & Dot Color** options in Drawer Settings: toggle **Show notification count** to display unread counts (`1`–`99+`, including summed counts on folders) inside notification badges, and choose from 8 badge colors (`Theme`, `Red`, `Orange`, `Yellow`, `Green`, `Blue`, `Purple`, `Pink`) with a live badge preview (also persisted in JSON backups).
- **Export / Import Backup (JSON)** in Drawer Settings using Android's Storage Access Framework (no storage permissions required), allowing users to save and restore folders, hidden apps, drawer settings, and suggested app history with schema validation, single-folder deduplication, and a pre-import preview confirmation dialog.
- **Always open keyboard** setting in Drawer Settings that automatically focuses the search bar and raises the keyboard whenever the drawer opens (while dismissing the keyboard cleanly when scrolling the app grid).
- Unfolded / foldable adaptive layout (`AdaptiveLayout.kt`) that automatically expands the app grid and suggested apps row to 6–8 columns on unfolded foldables, tablets, and landscape windows, centers the search bar and grid with balanced margins, scales open folders up to 5 columns, switches folder picker and hidden-app sheets to 2-column grids, and preserves dialog/rename state across fold/unfold configuration changes.
- Material You **Themed icons** (monochrome) toggle in Settings, rendering native `AdaptiveIconDrawable.monochrome` icons with your dynamic theme colors and generating a contrast-aware monochrome fallback for apps without a monochrome layer.
- One-tap alphabetical (**A–Z**) sort button in the open folder header (next to the add and delete icons) to sort apps inside a folder alphabetically.
- Pixel-style notification dots on app icons (main grid, suggested row, search results, and inside folders) and folder icons via an opt-in `NotificationListenerService`, with a Notification dots toggle and direct Notification access link in Settings.
- Pixel Launcher–style swipe-down-at-top-to-close gesture with translucent window reveal, rounded top corners, and spring-back cancellation.
- Uniform Pixel icon shape enforcement across adaptive and legacy icons (`Circle`, `Square`, `Squircle`, `4-sided cookie`, `7-sided cookie`, and `Arch`) configurable in Settings.
- Drag-and-drop app reordering inside open folders while keeping apps and folders on the main page strictly alphabetical.
- Hide/unhide specific apps from the drawer with a dedicated Hidden Apps management sheet in Settings.
- GitHub repository documentation (`README.md`, `CONTRIBUTING.md`, `CHANGELOG.md`, `SECURITY.md`, `LICENSE`, and issue/PR templates).

### Changed
- Matched Pixel Launcher icon sizes (`56dp` for 5-column phones and `60dp` for 4-column phones, unfolded foldables, and tablets) and enlarged closed-folder 2×2 preview icons with tighter spacing and a clean borderless tonal container.
- Updated app search (main drawer, folder app picker, and hidden apps list) to match display names only instead of internal package names, ranking prefix and word-start matches first.
- Automatically close App Drawer and remove it from Recents (`finishAndRemoveTask()`) both when swiping down at the top to dismiss (with zero exit-transition flicker via `overrideActivityTransition`) and whenever an app is launched from the main grid, suggested row, search results, or a folder, while caching the installed app list and shaped icons across activity instances for instant reopening.
- Adapted open folder grid sizing to stay compact and square (`1×1`, `2×1`, `2×2`, `3×3`) before expanding to 4 columns with scrolling for folders with 10+ apps.
- Enforced single-folder membership so each app can belong to at most one folder, hiding apps already in other folders from the folder app picker and automatically deduplicating saved folders on startup.
- Sorted folders on the main page (and in the folder picker sheet) strictly alphabetically, whether pinned at the top or mixed with apps.

### Fixed
- Fixed app uninstallation from the app options sheet by declaring `REQUEST_DELETE_PACKAGES` (required by Android's package installer for `ACTION_DELETE`), showing **Uninstall updates** for updated system apps, and hiding the uninstall option for non-removable system apps.
- Fixed long-press gesture conflict inside folders where releasing a long-pressed app icon launched the app instead of opening the app actions sheet (and fixed horizontal hit-testing offset on folder grids).

## [1.0.0] - 2026-11-30

### Added
- Initial Pixel Launcher–inspired Jetpack Compose & Material 3 app drawer.
- Folder creation, renaming, app editing, deletion, 2×2 folder preview icons, and expanded folder overlay.
- Top or alphabetical folder placement and option to hide apps already placed in folders.
- Real-time app search bar with keyboard top-match launch and suggested apps row.
- A–Z side fast scroller and customizable 4 or 5 column grid.
- Custom Material 3 adaptive and monochrome launcher icon.
- Local persistence in `SharedPreferences` with Android Auto Backup and device-transfer rules.
