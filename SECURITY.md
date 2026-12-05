# Security Policy

## Supported Versions

Only the latest release on the `master` branch is actively supported with security updates.

| Version | Supported |
| --- | --- |
| `1.x` (`master`) | Yes |

## Privacy & Permissions Model

App Drawer is designed to operate entirely offline on-device:

- **No network access:** The app does not request `android.permission.INTERNET` and does not collect telemetry or analytics.
- **Scoped package visibility:** Rather than requesting `QUERY_ALL_PACKAGES`, the manifest declares a minimal `<queries>` intent filter limited to launchable `MAIN` / `LAUNCHER` activities.
- **User-confirmed app uninstall:** Declares the normal `REQUEST_DELETE_PACKAGES` permission solely so the **Uninstall** action can open Android's system uninstall confirmation dialog; apps are never removed silently.
- **Optional notification access (local only):** Notification dots and unread counts use `BIND_NOTIFICATION_LISTENER_SERVICE` only if explicitly granted by the user in Android Settings. The listener tracks only package names and badge-eligible notification counts in memory to render dots or unread counts; notification text and metadata are never stored, logged, or transmitted.
- **Local storage & user-controlled backups only:** Folders, hidden app keys, launch counts, and settings are stored locally in app-private `SharedPreferences` (`pixel_app_drawer_prefs.xml`). Optional JSON backup export and import use Android's Storage Access Framework (`CreateDocument` / `OpenDocument`), so the app never requests broad filesystem or storage permissions and only accesses the specific file chosen by the user.

## Reporting a Vulnerability

If you discover a security vulnerability, please **do not** open a public GitHub issue.

Instead, report it privately using GitHub's **Security Advisories** feature ("Report a vulnerability" under the repository's **Security** tab), and include:

- A description of the vulnerability and its potential impact.
- Steps to reproduce or a minimal proof of concept.
- Affected Android version(s) and app commit/version.

We will acknowledge receipt as soon as possible and work with you on a coordinated fix.
