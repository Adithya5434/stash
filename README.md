# Stash

A private history of your notifications and everything you copy, kept only on your phone.

Android forgets a notification once it is swiped away, and the clipboard holds one thing at a time. Stash saves both so you can find them later. It has **no internet permission**, so it cannot send anything anywhere.

**Requires Android 12 or later.**

## Features

### Notifications
- Saves the title, text and pictures, including updates and removals
- **Simple** view (default): app, time, title and text, like Android's notification history, with one row per chat message
- **Advanced** view: pictures, status labels and extra filters (updated, ongoing, removed, removed by app). Switch under **Filters**
- Search and grouping by app

### Clipboard
- Saves copied text and pictures, with the app they were likely copied from
- Sorted into links, numbers, email addresses, text and images
- Pin, copy again, share or delete
- Add items yourself from the **Share** menu or the **Save to Stash** quick settings tile

### Privacy and security
- App lock with a PIN or pattern, plus biometric unlock
- Lock button to lock the app at once
- Option to block screenshots
- Separate app blacklists for notifications and clipboard
- Keep history forever, or delete it after 7 days to 1 year

### The rest
- View pictures full screen and save them to a folder of your choice
- Export everything, or one kind, for a chosen date and time range as JSON, CSV, XML or plain text
- Import JSON, CSV or XML exports again, skipping what is already saved (pictures are not part of exports)
- Delete all saved data, after the app lock if one is set
- Light and dark themes

## Setup

1. Install the APK and open Stash.
2. Allow the permissions it asks for:

| Permission | Why |
| --- | --- |
| Notification access | To save notifications |
| Accessibility service (**Stash clipboard capture**) | To notice when you copy something |
| Unrestricted battery (recommended) | So the phone does not stop Stash in the background |

If a switch is greyed out or says "restricted", open Stash's **App info**, tap the three dots and choose **Allow restricted settings**.

## How clipboard capture works

Android only lets the app you are using read the clipboard. Stash's accessibility service watches for signs of a copy, such as a tap on **Copy** or a "copied" message. It then takes focus for a moment with a one-pixel window, reads the clipboard and gives focus back, without opening a screen or closing your keyboard.

Because it relies on those signs:

- Some copies are not noticed at the time. Whatever is still on the clipboard is picked up the next time you open Stash, with the source shown as **Unknown app**.
- The source app is a best guess: it is the app on screen when the copy was noticed.
- A blacklist can only apply when the source is known, so do not rely on it alone to keep passwords out.

## Your data

- Everything is stored in the app's private storage, with Android's app backup turned off.
- The database is **not encrypted**. The app lock controls who can open Stash; it does not encrypt what is saved.
- Exported files are not encrypted either.
- The debug log (**Settings → Developer options**, off by default) can contain notification and clipboard contents. Check it before you share it.
- If you forget your PIN or pattern, the only way back in is to clear the app's data, which deletes your history.

## Building

You need JDK 17, the Android SDK (platform 36, build tools 36.0.0) and Gradle 8.13.

1. Create `local.properties` with the path to your SDK:

   ```properties
   sdk.dir=C\:\\path\\to\\Android\\Sdk
   ```

2. `build.ps1` is written for Windows and one particular machine. Change the `JAVA_HOME` line to your JDK. It looks for Gradle in your user folder's `.gradle\wrapper\dists`; change that line if yours is elsewhere.

3. Build. The first time, let Gradle download the libraries:

   ```powershell
   .\build.ps1 -Online
   ```

   Later builds can run offline with `.\build.ps1`.

The APK is written to `app/build/outputs/apk/release/`. It is signed with a debug key kept in `.build-env/`, so keep that folder: an APK signed with a different key cannot update an installed copy without uninstalling it, which deletes your history.

To install over USB:

```powershell
adb install -r app/build/outputs/apk/release/app-release.apk
```

## Built with

Kotlin, Jetpack Compose (Material 3) and Room. Several icons follow shapes from [Lucide](https://lucide.dev) (ISC licence).

## Project layout

```
app/src/main/java/com/stash/logger/
  capture/   notification listener, accessibility service, clipboard reading
  data/      Room database
  ui/        screens, themes and icons
```
