# Stash

An Android app that keeps a history of your notifications and copied items, stored only on your phone. It has no internet permission.

## Features

- **Notifications:** logs title, text, pictures and other details, including updates and removals
- **Clipboard:** saves copied text and images, with the app they were likely copied from
- **Browse:** search, filters, pinned items, and notifications grouped by app
- **Pictures:** view full screen and download
- **Privacy:** optional PIN lock with fingerprint or face unlock, screenshot blocking, ignored apps, retention period
- **Export:** JSON or CSV (not encrypted)

## Requirements

Android 12 or later.

## Permissions

- **Notification access**, to log notifications
- **Accessibility service**, to notice when you copy something
- **Unrestricted battery** (recommended), so the phone doesn't stop the app

If Android greys these out, open App info, tap the three dots and choose **Allow restricted settings**.

## Build

Needs JDK 17 and the Android SDK (set its path in `local.properties`).

```powershell
.\build.ps1 -Online
```

Use `-Online` for the first build; later builds can run without it. `build.ps1` expects a particular JDK folder and an installed Gradle 8.13, so edit those lines to match your machine.

The APK is written to `app/build/outputs/apk/release/` and is signed with a local debug key.
