# Whiskey Distiller

An Android-only whiskey distillery management game. Build warehouses, produce and age whiskey batches, manage storage costs, and grow your distillery over time.

## Technology

- Kotlin
- Native Android with Jetpack Compose
- Local SQLite storage; games are saved automatically on the device
- Android 8.0 (API 26) or later

## Graphics and interface

The interface features original, scalable Compose illustrations, screen-specific motifs, and dashboard icons. It follows Android system light and dark themes.

## Playing

Create a warehouse, then start a batch from **Batch Management**. Production costs $20 per barrel, and storage costs $10 per barrel each quarter. Release a batch at any age for $30 per barrel plus $15 per barrel per quarter aged. Releases free warehouse space and add proceeds to your cash; production, releases, and storage appear in Financials. Advancing a quarter shows the storage cost before you confirm. If you have no batches and cannot afford production, emergency funding can restore your cash to $100.

## Build

Use Android Studio compatible with Android Gradle Plugin 9.5.0, JDK 17, and Android SDK 37.2 (Android 17 QPR2). The project pins Gradle 9.6.0 with a distribution checksum and Kotlin/Compose compiler 2.5.0, using AGP's built-in Kotlin support. The target API is 37; the minimum supported API remains 26.

Install SDK platform `platforms;android-37.2` and build tools `36.0.0`, set `JAVA_HOME` to JDK 17 and `ANDROID_HOME` to your SDK directory, then run:

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug
```

The installable, automatically debug-signed APK is at `app/build/outputs/apk/debug/app-debug.apk`. No release signing credentials are required.

With an Android device or emulator connected, run the gameplay database checks with `./gradlew :app:installDebug :app:installDebugAndroidTest` followed by `adb shell am instrument -w com.whiskeydistiller.test/com.whiskeydistiller.GameplayTestRunner`.

## Test on your Android device

The **Build Android APK** GitHub Actions workflow builds and lints on pushes and pull requests. After merging the workflow onto the default branch, you can also start it manually from **Actions → Build Android APK → Run workflow**.

Open a successful run and download the `whiskey-distiller-debug-<run number>` artifact. Unzip it, transfer `app-debug.apk` to your phone, and open it to install. Allow installation from that browser or file manager when Android prompts you. With USB debugging enabled, you can instead run:

```sh
adb install -r app-debug.apk
```

Artifacts are retained for 14 days. Each hosted runner may generate a different debug signing key, so Android may reject updating an earlier build. In that case, uninstall the earlier app before installing the new APK; uninstalling deletes its locally saved games. These APKs are for testing, not Play Store distribution.
