# Whiskey Distiller

An Android-only whiskey distillery management game. Build warehouses, produce and age whiskey batches, manage storage costs, and grow your distillery over time.

## Technology

- Kotlin
- Native Android with Jetpack Compose
- Local SQLite storage; games are saved automatically on the device
- Android 8.0 (API 26) or later

## Graphics and interface

The interface uses a bundled, AI-generated photorealistic copper-still and oak-barrel scene, with dark overlays for readable headings. This is generated artwork, not a photograph of an actual distillery, and works offline. The cartoon scenery and repeating illustrated motifs have been removed. The app follows Android system light and dark themes.

## Playing

Create a warehouse, then start a batch from **Batch Management**. Standard, Select, and Reserve production cost $20, $30, and $45 per barrel and start with different quality ranges. Each batch's initial quality varies by up to five points and is saved permanently. Fresh oak matures faster and adds up to 30 quality points; refill oak takes 12 months longer but adds up to 45 (quality is capped at 100). Spirit types have different maturation peaks, and aging beyond the peak reduces quality. Storage costs $10 per barrel each quarter.

**Bottle a release** to freeze its quality and free warehouse space. Choose 80, 100, or 120 proof and Value, Standard, or Premium wholesale pricing. Higher proof yields fewer cases; 120-proof spirit bottled before 12 months also loses quality. Bottling does **not** pay cash immediately: subsequent quarters sell a limited number of cases according to quality, price, and seasonal demand. Releases of the same spirit share a market limit, filled oldest-first. Adjust prices on unsold releases to trade margin for faster sales; inventory, earned revenue, and sales transactions are saved locally.

**Advance to Next Quarter** acts immediately, without a confirmation popup. Upcoming storage costs and a debt warning appear inline. Batches age three months and bottled releases generate sales. Emergency funding is available only when no batches or unsold releases remain and cash is below $20.

Starting or loading a game makes its dashboard the navigation root: its Back link is disabled, but management screens can return to the dashboard. Existing Android saves are migrated without deleting games, batches, or financial history; legacy batches receive Standard production and fresh-oak defaults.

The C# models included quality, proof, and release inventory/revenue, but did not implement their economics. These rules bring those concepts into playable form rather than claim exact C# parity. Prices, yields, and maturation times are compressed game values, not real-world production guidance. Advertising, competitions, special-release campaigns, and a victory condition are not implemented yet.

## Build

Use Android Studio compatible with Android Gradle Plugin 9.5.0, JDK 17, and Android SDK 37.2 (Android 17 QPR2). The project pins Gradle 9.6.0 with a distribution checksum and Kotlin/Compose compiler 2.5.0, using AGP's built-in Kotlin support. The target API is 37; the minimum supported API remains 26.

Install SDK platform `platforms;android-37.2` and build tools `36.0.0`, set `JAVA_HOME` to JDK 17 and `ANDROID_HOME` to your SDK directory, then run:

```sh
./gradlew :app:assembleDebug :app:assembleDebugAndroidTest :app:lintDebug
```

The installable, automatically debug-signed APK is at `app/build/outputs/apk/debug/app-debug.apk`. No release signing credentials are required.

With an Android device or emulator connected, run the gameplay database checks with `./gradlew :app:installDebug :app:installDebugAndroidTest` followed by `adb shell am instrument -w com.whiskeydistiller.test/com.whiskeydistiller.GameplayTestRunner`. The runner checks quality and aging tradeoffs, proof/yield, pricing and seasonal demand, deferred sales, game isolation, shared market limits, persistence, and migration of older saves.

## Test on your Android device

The **Build Android APK** GitHub Actions workflow builds and lints on pushes and pull requests. After merging the workflow onto the default branch, you can also start it manually from **Actions → Build Android APK → Run workflow**.

Open a successful run and download the `whiskey-distiller-debug-<run number>` artifact. Unzip it, transfer `app-debug.apk` to your phone, and open it to install. Allow installation from that browser or file manager when Android prompts you. With USB debugging enabled, you can instead run:

```sh
adb install -r app-debug.apk
```

Artifacts are retained for 14 days. Each hosted runner may generate a different debug signing key, so Android may reject updating an earlier build. In that case, uninstall the earlier app before installing the new APK; uninstalling deletes its locally saved games. These APKs are for testing, not Play Store distribution.
