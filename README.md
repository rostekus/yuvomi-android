# Yuvomi Android

Native Android client (Kotlin + Jetpack Compose) for Yuvomi. It includes a warm, violet-accented interface with Home, Calendar, Shopping, Tasks, Meals, Recipes, Notes and Settings; Cloudflare Access headers; device-token authentication; offline read caching; and local reminder notifications.

## Requirements

- JDK 21
- Android SDK (API 37)

## Build & Test

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Release outputs:

```bash
./gradlew assembleRelease bundleRelease
```

`app/build/outputs/apk/release/app-release.apk` is suitable for sideloading when release signing is configured. The debug build allows HTTP for local development; release requires HTTPS.

## Modules and offline behavior

- Home summarizes today's events, urgent tasks, meals, shopping, and pinned notes.
- Calendar displays an agenda by month and supports event create/edit/remove, including recurrence scope where supplied by the server.
- Shopping supports list management, item suggestions, check-off, and edits.
- Tasks support filters, recurrence rules (RRULE), subtasks, and comments.
- Meals and Recipes offer weekly planning, recipe management, and meal handover APIs.
- Notes support colored notes, categories, pins, and Markdown checklist lines.
- Settings configures the server and Cloudflare Access headers, account, and reminder notifications.

Successful GET responses are cached locally and shown before refresh. Edits are disabled when cached data is being shown offline. Reminder sync runs periodically with WorkManager and uses Android notifications; delivery timing depends on Android background scheduling and notification permission.

## Release Signing

Release builds look for `keystore.properties` (excluded from git) or environment variables (`YUVOMI_KEYSTORE_PATH`, `YUVOMI_KEYSTORE_PASSWORD`, `YUVOMI_KEY_ALIAS`, `YUVOMI_KEY_PASSWORD`).
