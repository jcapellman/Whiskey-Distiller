# Whiskey Distiller

An Android-only whiskey distillery management game. Build warehouses, produce and age whiskey batches, manage storage costs, and grow your distillery over time.

## Technology

- Kotlin
- Native Android with Jetpack Compose
- Local SQLite storage; games are saved automatically on the device
- Android 8.0 (API 26) or later

## Graphics and interface

The interface uses a bundled, AI-generated copper-still and oak-barrel scene, with dark overlays and screen-specific line illustrations. This is generated artwork, not a photograph of an actual distillery, and works offline. Batch cards show quality, its components, and time to peak. The app follows Android system light and dark themes.

## Playing

New games start with $100,000. Create a warehouse, then start a batch from **Batch Management**. Standard, Select, and Reserve production cost $2,000, $3,000, and $4,500 per barrel and start with different quality ranges. Each batch's initial quality varies by up to five points and is saved permanently. Fresh oak adds up to 30 quality points; refill oak takes 24 months longer but adds up to 45. Bourbon in fresh oak peaks at 72 months; rye, whiskey, and scotch take longer. Past the peak, quality loses one point per quarter, and is always limited to 1–100. Storage costs $100 per barrel each quarter.

**Bottle a release** to freeze its quality and free warehouse space. Choose 80, 100, or 120 proof and Value, Standard, or Premium wholesale pricing. Higher proof yields fewer cases; 120-proof spirit bottled before 12 months also loses quality. Bottling does **not** pay cash immediately: subsequent quarters sell a limited number of cases according to quality, price, and seasonal demand. Releases of the same spirit share a market limit of 72 cases in their strongest quarter and 48 otherwise, filled oldest-first. Adjust prices on unsold releases to trade margin for faster sales; inventory, earned revenue, and sales transactions are saved locally.

When bottling a batch aged at least 60 months with bottled quality of at least 70, choose a **special release** for $500 per barrel. It receives a 25% higher suggested case price and 25% more demand at an equivalent price tier; it still shares the spirit's market limit. The fee is paid immediately, and the designation and pricing persist.

From **Marketing**, spend $5,000 to schedule a campaign for the next quarter. It increases demand and each spirit's shared market limit by 50% for that quarter only, then expires. A campaign requires bottled inventory and enough cash; it is saved until the turn advances and cannot be purchased twice for the same quarter. It does not guarantee sales or a profit. Forecasts in Batch Management include any scheduled campaign.

In **Competitions**, enter each bottled release with remaining inventory once per quarter for a non-refundable $2,000 fee. The immediate chance of winning is 20% plus 60% of its quality score (rounded down), from 20% to 80%. A winner earns 50% more demand for that release next quarter; the boost combines with marketing but does not increase shared market limits or guarantee sales. Results appear in Events, and the fee appears in Financials. Entry status and pending award boosts persist across saves.

**Advance to Next Quarter** acts immediately, without a confirmation popup. Upcoming storage costs and a debt warning appear inline. Batches age three months and bottled releases generate sales. Emergency funding restores cash to $100,000 and is available only when no batches or unsold releases remain and cash is below $2,000.

Starting or loading a game makes its dashboard the navigation root: its Back link is disabled, but management screens can return to the dashboard. Existing Android saves are migrated without deleting games, batches, or financial history; legacy batches receive Standard production and fresh-oak defaults. Cash, ledger amounts, and bottled-release prices and revenue are multiplied by 100 to preserve their scale relative to production and sales; older event descriptions retain their original amounts. Aging batches use the new maturation rules, while already bottled quality remains unchanged. Existing games do not receive the new-game starting balance.

The C# models included quality, proof, and release inventory/revenue, but did not implement their economics. These rules bring those concepts into playable form rather than claim exact C# parity. Prices, yields, and maturation times are game values, not real-world production guidance. A victory condition is not implemented yet.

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
