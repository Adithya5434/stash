# Stash

A private history of your notifications and everything you copy, kept only on your phone. It has **no internet permission**, so it cannot send anything anywhere.

Android 12 or later · Kotlin, Jetpack Compose and Room

## Features

- **Notifications:** keeps them after they are swiped away, with search, filters and a view grouped by app
- **Clipboard:** keeps copied text and pictures, with pin, copy again and share
- **Privacy:** PIN, pattern or biometric lock, screenshot blocking and app blacklists
- **Your data:** auto-delete, export (JSON, CSV, XML, text) and import, light and dark themes

## Install

1. Get the APK from the **Releases** page, or build it yourself.
2. Open Stash and allow what it asks for:
   - **Notification access** to save notifications
   - **Accessibility service** to notice copies
   - **Unrestricted battery** (recommended) so the phone does not stop it

If a switch says "restricted", open **Settings → Apps → Stash**, tap the three dots and choose **Allow restricted settings**.

## How it works

### Notifications

A `NotificationListenerService` receives every notification as it is posted and removed.

- The title, text, pictures and other details go into a local Room (SQLite) database.
- When an app updates a notification, Stash updates the same entry and keeps up to 50 earlier versions of its title and text.
- When one is removed, Stash records why, such as swiped away, tapped or removed by the app.
- Group summaries that only repeat a message are hidden from the lists.
- When the service reconnects, it saves what is still showing. Anything that came and went in between is lost.

### Clipboard

Since Android 10, `ClipboardManager` only returns the clipboard to the app with input focus (or the default keyboard). Stash works around this with an `AccessibilityService`.

1. **Detect:** the service listens for `AccessibilityEvent`s: `TYPE_VIEW_CLICKED`, `TYPE_VIEW_LONG_CLICKED`, `TYPE_VIEW_TEXT_SELECTION_CHANGED`, `TYPE_ANNOUNCEMENT`, `TYPE_NOTIFICATION_STATE_CHANGED` and `TYPE_WINDOW_STATE_CHANGED`. It looks for a tap on **Copy** or **Cut**, a tap just after selecting text, or a "copied" message. It does not request window content (`canRetrieveWindowContent="false"`).
2. **Take focus:** 350 ms later, `WindowManager.addView()` adds a 1×1 `TYPE_ACCESSIBILITY_OVERLAY` window. `FLAG_NOT_TOUCHABLE` and `FLAG_NOT_TOUCH_MODAL` let touches pass through, and `FLAG_ALT_FOCUSABLE_IM` leaves the keyboard where it is.
3. **Read:** `onWindowFocusChanged()` fires, Stash reads `ClipboardManager.primaryClip` and removes the window. If focus never arrives, the window is removed after 800 ms.
4. **Save:**
   - `ClipDescription.getTimestamp()` stops the same clip being saved twice.
   - `ClipDescription.EXTRA_IS_SENSITIVE` marks sensitive items, such as passwords, when the copying app sets it.
   - Pictures arrive as `content://` URIs. They are read through `ContentResolver`, copied into private storage (up to 30 MB) and named by their SHA-256 hash, so duplicates share one file.
   - Text is sorted into link, email, number or text with regular expressions.

Some copies give no sign and are missed. You can save the current clipboard with the **Save to Stash** quick settings tile (`TileService`), or send text from the **Share** menu (`ACTION_SEND`). The source app shown is a best guess, so do not rely on the blacklist alone to keep passwords out.

## Note

- The database and exported files are **not encrypted**. The app lock only controls who can open Stash.
- If you forget your PIN or pattern, you have to clear the app's data, which deletes your history.
- Exports do not include pictures.
- Only use Stash on your own phone, or with the owner's consent.

## To do

- [ ] Include screenshots and other pictures in exports and imports
- [ ] Detect OTPs, mark them and hide them in the lists
- [ ] Encrypt the database and exported files

## Build

You need JDK 17 and the Android SDK (platform 36, build tools 36.0.0). The included Gradle wrapper downloads Gradle 8.13 for you.

```
git clone https://github.com/Adithya5434/stash.git
cd stash
.\gradlew assembleRelease
```

The APK appears in `app/build/outputs/apk/release/`. It is signed with your Android debug key, usually `~/.android/debug.keystore`. Keep that file: an APK signed with a different key cannot update an installed copy without uninstalling it, which deletes your history.

## Credits

Several icons follow shapes from [Lucide](https://lucide.dev) (ISC licence).
