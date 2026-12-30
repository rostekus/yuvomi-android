# Yuvomi Android

Native Android client (Kotlin + Jetpack Compose) for Yuvomi, supporting Shopping, Tasks, Cloudflare Access custom headers, device token authentication, and offline read caching.

## Requirements

- JDK 21
- Android SDK (API 36)

## Build & Test

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

## Release Signing

Release builds look for `keystore.properties` (excluded from git) or environment variables (`YUVOMI_KEYSTORE_PATH`, `YUVOMI_KEYSTORE_PASSWORD`, `YUVOMI_KEY_ALIAS`, `YUVOMI_KEY_PASSWORD`).
