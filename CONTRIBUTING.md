# Contributing to App Drawer

Thank you for your interest in contributing to **App Drawer**! This guide outlines how to report issues, set up your environment, and submit pull requests.

## Ways to Contribute

- **Report bugs** using the [Bug Report](.github/ISSUE_TEMPLATE/bug_report.md) template.
- **Suggest enhancements** using the [Feature Request](.github/ISSUE_TEMPLATE/feature_request.md) template.
- **Submit pull requests** for bug fixes, UI improvements, tests, or documentation.

## Development Setup

1. Fork the repository on GitHub and clone your fork:
   ```bash
   git clone https://github.com/<your-username>/App_Drawer.git
   cd App_Drawer
   ```
2. Open the project in Android Studio with an Android SDK that includes **API 37 (minor level 1)** and **JDK 11+**.
3. Verify the project builds cleanly:
   ```bash
   ./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
   ```

## Coding Guidelines

- **Kotlin & Jetpack Compose:** Write idiomatic Kotlin and follow modern Jetpack Compose & Material 3 conventions.
- **Architecture:** Keep business state and mutations in `DrawerViewModel`, data access/rendering in `data/`, immutable models in `model/`, and composable UI in `ui/` and `ui/components/`.
- **Clean builds:** Avoid introducing new compiler warnings, deprecated API usages, or Android Lint warnings.
- **Permissions:** Do not add unnecessary permissions (especially `INTERNET` or `QUERY_ALL_PACKAGES`). Keep the app local-only and privacy-friendly.
- **Formatting:** Use standard Kotlin formatting (4-space indentation, trailing commas on multiline parameter lists).

## Submitting a Pull Request

1. Create a descriptive branch from `master` (e.g. `fix/folder-scroll-offset` or `feat/grid-density`).
2. Keep commits focused and write clear commit messages explaining **what** changed and **why**.
3. Run the verification suite before pushing:
   ```bash
   ./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
   ```
4. Open a pull request against `master` and fill out the [Pull Request Template](.github/PULL_REQUEST_TEMPLATE.md). Include before/after screenshots or screen recordings for any UI changes.

## License

By contributing to **App Drawer**, you agree that your contributions will be licensed under the **GNU General Public License v3.0 (GPLv3)** — see [LICENSE](LICENSE) for details.
