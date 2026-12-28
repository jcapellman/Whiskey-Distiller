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

New games start with $250,000. Create a warehouse, then start a batch from **Batch Management**. Construction costs $200 per barrel of capacity; a 50-barrel warehouse costs $10,000. Standard, Select, and Reserve production cost $2,000, $3,000, and $4,500 per barrel and start with different quality ranges. Each batch's initial quality varies by up to five points and is saved permanently. Fresh oak adds up to 30 quality points; refill oak takes 24 months longer but adds up to 45. Bourbon in fresh oak peaks at 72 months; rye, whiskey, and scotch take longer. Past the peak, quality loses one point per quarter, and is always limited to 1–100.

Storage costs $100 per occupied barrel each quarter, plus $3 per barrel of warehouse capacity in overhead. Wholesale pricing rewards high quality: a 40-quality, 100-proof case has a suggested price of $180, versus $637.50 at quality 85. Distribution costs $35 per case sold. Remaining volume falls by 4% annually for American styles and 2% for scotch, compounded; damaged casks lose additional volume. Bottling rounds down to full cases. A depleted batch can be retired when even 80 proof yields no full cases.

**Bottle a release** to freeze its quality and free warehouse space. Choose 80, 100, or 120 proof and Value, Standard, or Premium wholesale pricing. Higher proof yields fewer cases; 120-proof spirit bottled before 12 months also loses quality. Bottling does **not** pay cash immediately: subsequent quarters sell a limited number of cases according to quality, price, and seasonal demand. Releases of the same spirit share a market limit of 72 cases in their strongest quarter and 48 otherwise, filled oldest-first. Adjust prices on unsold releases to trade margin for faster sales; inventory, earned revenue, and sales transactions are saved locally.

When bottling a batch aged at least 60 months with bottled quality of at least 70, choose a **special release** for $500 per barrel. It receives a 25% higher suggested case price and 25% more demand at an equivalent price tier; it still shares the spirit's market limit. The fee is paid immediately, and the designation and pricing persist.

From **Marketing**, spend $5,000 to schedule a campaign for the next quarter. It increases demand and each spirit's shared market limit by 50% for that quarter only, then expires. A campaign requires bottled inventory and enough cash; it is saved until the turn advances and cannot be purchased twice for the same quarter. It does not guarantee sales or a profit. Forecasts in Batch Management include any scheduled campaign.

In **Competitions**, enter each bottled release with remaining inventory once per quarter for a non-refundable $2,000 fee. The immediate chance of winning is 20% plus 60% of its quality score (rounded down), from 20% to 80%. A winner earns 50% more demand for that release next quarter; the boost combines with marketing but does not increase shared market limits or guarantee sales. Results appear in Events, and the fee appears in Financials. Entry status and pending award boosts persist across saves.

**Advance to Next Quarter** acts immediately, without a confirmation popup. Upcoming operating costs and a debt warning appear inline. Batches age three months and bottled releases generate sales. In **Financials**, borrow $50,000, $100,000, or $250,000, up to $250,000 in total outstanding debt. Emergency funding remains available when no batches or unsold releases remain and cash is below $2,000; it restores cash to $100,000 as a loan. Outstanding debt costs 1% interest per quarter, reduces net worth, and can be repaid in full in **Financials**.

If cash is negative at the end of three consecutive quarters, the game ends in insolvency. Returning to zero or above at a quarter's end resets the count. At $25,000 cash or less, a sufficiently funded rival may offer to buy your operating assets. Accepting is optional and ends the game with a sale result; the offer is not an additional loan or a promise to clear personal debt.

## Risks and protection

Management screens use compact summaries with **(i)** help buttons. Tap a help button to read the detailed rule in a scrollable dialog, then dismiss it with **Got it**, Back, or an outside tap. Cash warnings, low warehouse condition, fees, eligibility, and irreversible-action confirmations remain visible. Illustrated navigation tiles and distinct industry/lineage banners identify each screen.

Events are occasional, not guaranteed each quarter. The starting annual chances are game tuning values: defective casks 15%, severe weather 10%, changing tastes 12%, supply shocks 10%, structural damage 1%, and fire 0.5%. Annual chances are converted using `1 - (1 - p)^(1/4)`. Eligibility, protection, and two quiet quarters after an incident reduce realized frequency; at most one risk is selected per company on a turn. Market and supply shocks are rolled once per player world and affect its rivals too.

Defective casks lose 6% of one batch's remaining volume. Weather raises barrel storage costs 20% for two quarters. Changing tastes lowers one spirit's demand 20% for three quarters while other styles gain 5%. Supply shocks raise production costs 20% for two quarters. Structural damage loses 15% of one warehouse's aging volume; fire loses 60%, or 25% with safety upgrades. Both require emergency work and leave the building needing repair. Events and financial consequences are saved.

Warehouse condition falls two points per quarter. Below 40 doubles structural and fire risk, with an advance warning; at 20 or below new batches cannot be added. Repairs cost $20 per capacity barrel. Safety upgrades cost $100 per capacity barrel and reduce structural/fire risk by 60%. Optional insurance costs $2 per capacity barrel per quarter and pays 75% of combined emergency-work costs and conservatively valued inventory loss. Splitting stock across buildings limits the amount exposed to a single incident.

These are deliberately playable probabilities, not actuarial estimates. Industry inspiration includes [Heaven Hill's 1996 fire](https://heavenhilldistillery.com/our-distilleries.php), the 2020 export decline reported by the [Scotch Whisky Association](https://www.scotch-whisky.org.uk/), and recent American whiskey market pressure reported by [DISCUS](https://www.distilledspirits.org/).

## Rivals, acquisitions, and lineages

**Industry standings** compares your distillery with eight persistent fictional rivals, including startups and major spirits groups with larger inventories, capital, and market reach. Rivals produce, age, bottle, sell, pay operating costs, and face risks using the same rules. All companies share a limited seasonal market; turn order rotates, and releases within a company sell oldest-first. Awards and advertising cannot bypass the world's market limit.

New worlds use original fictional businesses and release names, not misspellings of real brands. These names are not trademark-cleared, and no affiliation with a real producer is implied.

| Business | Strategy | Flagship portfolio |
| --- | --- | --- |
| Alder Vale Distilling | Regional bourbon independent | Valley Table, Orchard Cask |
| Stone Lantern House | Long-aged premium scotch | Lantern Twelve, Quiet Ember |
| Meridian Cooperage Spirits | Value-priced contract-style rye producer | Foundry Rye, Merchant Cut |
| Cairn Hollow Distillery | Regional whiskey independent | Hollow House, Cairn Reserve |
| Sparrow Kiln Spirits | Small experimental rye startup | First Flight, Kiln Experiment |
| Juniper Forge Distilling | Small premium bourbon startup | Forge Nocturne, Small Hours |
| Prairie Crown Spirits Group | Mass-market bourbon group | Prairie Gold, Crownhouse Blend |
| Northstar Cellars Group | Large premium heritage group | Constellation Reserve, Winter Archive |

Each business has its own production grade, batch size, cask, target age, proof, pricing tier, and cash reserve policy. Rivals reproduce their flagship lineages, including acquired recipes, rather than continually creating anonymous quarterly releases. Heritage houses can bottle mature stock as special releases. Contract-style production currently means volume rye and value pricing; supplier contracts are not implemented.

Major groups occasionally acquire successful brands or distressed smaller rivals, provided they can pay the full asset price and retain eight quarters of combined operating costs. The consolidation opportunity has an 8% annual game-tuning baseline, converted to quarters; eligibility makes actual acquisitions less frequent. Player takeovers remain optional. Acquired stock, recipes, and market reach move to the actual buyer, including when that buyer is acquired later. Events announce rival deals, and standings expose strategy and portfolio. Existing saves retain company names, inventory, and financial history; legacy rivals receive matching strategies without replacing their stock.

Rank is based on cash plus conservatively valued buildings, inventory, and established brands, less maintenance liability and funding debt. The screen also shows trailing four-quarter operating cash flow (not accounting profit), sales share, and average bottled quality as reputation. Years tracked begin at game creation, or at this update for older saves.

Inspect a rival's price, stock ages and quality, warehouse condition, maintenance liability, and operating costs before acquiring its operating assets. The price includes a premium over conservatively valued assets, positive operating cash flow, and established lineage demand. Warehouses, batches, bottled releases, and recipes transfer without resetting ages, quality, condition, earned revenue, or lineage popularity. Seller cash, debt, and financial history do not transfer. Each acquisition retains its market allotment, but the combined world market remains limited.

Every newly bottled batch establishes a **release lineage**, recording production grade, cask, target age, and proof. Produce its next edition from **Release lineages**, choosing a warehouse and batch size. Each edition starts at age zero with fresh quality variation and normal production costs. A quarter selling at least 20 cases builds a popularity benchmark, normalized for price, season, market shocks, and temporary promotions, with a 25% brand premium and a cap. The next bottled edition inherits that demand floor if its quality matches or exceeds its predecessor; greater quality increases it further. Price, market conditions, competition, and inventory still limit actual sales. Awards do not transfer. Older bottled saves have no inferred recipe, and historical sales before this update do not create a popularity benchmark.

Starting or loading a game makes its dashboard the navigation root: its Back link is disabled, but management screens can return to the dashboard. Existing Android saves are migrated without deleting games, batches, or financial history; legacy batches receive Standard production and fresh-oak defaults. The earlier economy migration multiplies cash, ledger amounts, and release prices and revenue by 100; older event descriptions retain their original amounts. This business update preserves cash, earned revenue, assets, and awards, and adjusts unsold release prices to the new wholesale scale while preserving their relative price tier (within supported bounds). Aging batches use the new volume and maturation rules, while already bottled quality remains unchanged. Existing games do not receive the new-game starting balance.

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
