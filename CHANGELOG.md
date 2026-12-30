# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [1.1.0] - 2026-12-30

### Added
- **Real-time stock app drawer overlay (no root, opt-in)** in Drawer Settings: an optional `AccessibilityService` (`StockDrawerInterceptorService`) scoped strictly to your default home launcher that hosts a pre-warmed Jetpack Compose App Drawer directly inside an edge-to-edge `TYPE_ACCESSIBILITY_OVERLAY` window (with in-window Material 3 sheets/dialogs and live `DrawerStorage` sync). Uses a `1×1` `FLAG_WATCH_OUTSIDE_TOUCH` home-screen touch sensor + `Choreographer` frame loop to track Pixel Launcher's rising stock drawer in real time during your normal swipe-up gesture, silently resets the stock drawer underneath once open, and includes a guided setup dialog with Android's "Allow restricted settings" instructions for sideloaded APKs.

### Changed
- Relicensed the project from MIT to **GNU General Public License v3.0 (GPLv3)**.

## [1.0.0] - 2026-12-15

### Added
- Initial Pixel Launcher–inspired Jetpack Compose & Material 3 app drawer with Material You dynamic color theming and an adaptive monochrome launcher icon.
- **Folder organization & full drag-and-drop**: create, rename, edit, and delete folders with 2×2 preview icons and adaptive square open-folder grids (`1×1`, `2×1`, `2×2`, `3×3`, expanding to 4–5 columns for larger folders). Long-press and drag any app onto another app to create a new folder (opening immediately for naming), onto an existing folder tile to add it (with edge auto-scrolling and drop-target highlighting), reorder apps inside open folders, sort folder apps A–Z with one tap, or drag an app outside an open folder card to remove it.
- **Top or alphabetical folder placement** and **Hide foldered apps from main list** setting, enforcing single-folder membership across all folders.
- **Uniform Pixel icon shapes, fine-tuned icon size & themed icons**: consistent icon masks (`Circle`, `Square`, `Squircle`, `4-sided cookie`, `7-sided cookie`, `Arch`), Pixel Launcher–matched icon sizes with an **Icon size** fine-tuning slider (`80%–120%`), and Material You **Themed icons** (monochrome).
- **Fast search, acronym / initials matching, auto-keyboard & suggestions**: real-time display-name and acronym/initials search (e.g., `gm` → Google Maps, `ytm` → YouTube Music, `wa` → WhatsApp) with relevance ranking, keyboard top-match launch, optional **Always open keyboard** toggle, and a suggested apps row based on launch frequency and recency.
- **A–Z side fast scroller** for instant letter jumping.
- **"New" indicator for recently installed apps**: subtle Material 3 `NEW` badge on user-installed apps from the last 7 days (zero extra permissions), auto-clearing on first launch, with a Settings toggle.
- **Notification dots, unread counts & custom dot colors**: opt-in local-only `NotificationListenerService` supporting Pixel notification dots or unread counts (`1`–`99+`, including summed counts on folders) in 8 selectable colors (`Theme`, `Red`, `Orange`, `Yellow`, `Green`, `Blue`, `Purple`, `Pink`).
- **Swipe-down-at-top-to-close & auto-close on launch**: interactive pull-down dismissal revealing the home screen underneath and removing App Drawer from Recents, plus instant reopening via in-memory icon caching.
- **Hide specific apps** with a dedicated Hidden Apps management sheet in Settings, plus system App Info and working **Uninstall** / **Uninstall updates** actions.
- **Foldable & tablet adaptive layout**: automatically expands to 6–8 columns on unfolded foldables, tablets, and landscape windows while preserving dialog and rename state across fold/unfold changes.
- **Export / Import Backup (JSON)** via Android's Storage Access Framework (zero storage permissions), alongside local `SharedPreferences` persistence and Android Auto Backup / device-transfer rules.
- Release APK signing configuration (`keystore.properties`) and GitHub Releases download links in `README.md`.
