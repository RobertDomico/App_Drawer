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
- **Local storage only:** Folders, hidden app keys, launch counts, and settings are stored locally in app-private `SharedPreferences` (`pixel_app_drawer_prefs.xml`).

## Reporting a Vulnerability

If you discover a security vulnerability, please **do not** open a public GitHub issue.

Instead, report it privately using GitHub's **Security Advisories** feature ("Report a vulnerability" under the repository's **Security** tab), and include:

- A description of the vulnerability and its potential impact.
- Steps to reproduce or a minimal proof of concept.
- Affected Android version(s) and app commit/version.

We will acknowledge receipt as soon as possible and work with you on a coordinated fix.
