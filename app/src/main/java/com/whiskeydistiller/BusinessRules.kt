package com.whiskeydistiller

import kotlin.math.pow

const val DISTRIBUTION_COST_PER_CASE = 35.0
const val WAREHOUSE_OVERHEAD_PER_BARREL = 3.0
const val INSURANCE_PER_CAPACITY = 2.0
const val SAFETY_COST_PER_CAPACITY = 100.0
const val LOAN_LIMIT = 250_000.0
const val BUYOUT_CASH_LIMIT = 25_000.0

enum class RivalStrategy(val label: String, val description: String) {
    MASS_MARKET("Mass-market group", "Affordable flagships, large inventories and broad distribution."),
    HERITAGE("Premium heritage house", "Long-aged reserve releases, premium pricing and established brands."),
    CONTRACT("Contract producer", "Rye-focused volume production and value pricing."),
    REGIONAL("Regional independent", "Balanced pricing and a consistent local flagship."),
    CRAFT("Craft startup", "Small experimental batches, limited capital and premium positioning."),
}

data class RivalProfile(
    val key: String,
    val name: String,
    val legacyName: String,
    val strategy: RivalStrategy,
    val capital: Double,
    val reach: Int,
    val capacity: Int,
    val barrels: Int,
    val type: String,
    val grade: ProductionGrade,
    val cask: Cask,
    val age: Int,
    val proof: Int,
    val tier: PriceTier,
    val flagships: List<String>,
)

internal val rivalProfiles = listOf(
    RivalProfile("regional", "Alder Vale Distilling", "Copper Creek", RivalStrategy.REGIONAL, 350_000.0, 1, 100, 3,
        "BOURBON", ProductionGrade.SELECT, Cask.FRESH_OAK, 72, 100, PriceTier.STANDARD, listOf("Valley Table", "Orchard Cask")),
    RivalProfile("heritage", "Stone Lantern House", "Highland Oak", RivalStrategy.HERITAGE, 1_500_000.0, 2, 100, 5,
        "SCOTCH", ProductionGrade.RESERVE, Cask.REFILL, 144, 100, PriceTier.PREMIUM, listOf("Lantern Twelve", "Quiet Ember")),
    RivalProfile("contract", "Meridian Cooperage Spirits", "Riverbend Spirits", RivalStrategy.CONTRACT, 1_200_000.0, 2, 100, 8,
        "RYE", ProductionGrade.SELECT, Cask.FRESH_OAK, 48, 100, PriceTier.VALUE, listOf("Foundry Rye", "Merchant Cut")),
    RivalProfile("regional-west", "Cairn Hollow Distillery", "Old Granite", RivalStrategy.REGIONAL, 600_000.0, 1, 100, 4,
        "WHISKEY", ProductionGrade.SELECT, Cask.FRESH_OAK, 96, 100, PriceTier.STANDARD, listOf("Hollow House", "Cairn Reserve")),
    RivalProfile("craft", "Sparrow Kiln Spirits", "Little Fork", RivalStrategy.CRAFT, 250_000.0, 1, 50, 1,
        "RYE", ProductionGrade.RESERVE, Cask.REFILL, 36, 120, PriceTier.PREMIUM, listOf("First Flight", "Kiln Experiment")),
    RivalProfile("craft-east", "Juniper Forge Distilling", "New Hearth", RivalStrategy.CRAFT, 300_000.0, 1, 50, 2,
        "BOURBON", ProductionGrade.SELECT, Cask.FRESH_OAK, 48, 100, PriceTier.PREMIUM, listOf("Forge Nocturne", "Small Hours")),
    RivalProfile("mass-market", "Prairie Crown Spirits Group", "Continental Spirits", RivalStrategy.MASS_MARKET, 8_000_000.0, 4, 1_000, 24,
        "BOURBON", ProductionGrade.STANDARD, Cask.FRESH_OAK, 48, 80, PriceTier.VALUE, listOf("Prairie Gold", "Crownhouse Blend")),
    RivalProfile("heritage-group", "Northstar Cellars Group", "Heritage Brands", RivalStrategy.HERITAGE, 12_000_000.0, 6, 1_000, 36,
        "BOURBON", ProductionGrade.RESERVE, Cask.REFILL, 96, 120, PriceTier.PREMIUM, listOf("Constellation Reserve", "Winter Archive")),
)

enum class BusinessRisk(val label: String, val annualChance: Double) {
    CASK("Defective casks", 0.15),
    WEATHER("Severe weather", 0.10),
    DEMAND("Changing tastes", 0.12),
    COST("Supply cost shock", 0.10),
    STRUCTURE("Structural damage", 0.01),
    FIRE("Rickhouse fire", 0.005),
}

fun quarterlyChance(annualChance: Double): Double {
    require(annualChance in 0.0..1.0)
    return 1.0 - (1.0 - annualChance).pow(0.25)
}

fun remainingSpirit(ageMonths: Int, type: String, yieldFactor: Double): Double {
    require(ageMonths >= 0 && yieldFactor in 0.0..1.0)
    return yieldFactor * (if (type == "SCOTCH") 0.98 else 0.96).pow(ageMonths / 12.0)
}

fun maturedYield(barrels: Int, proof: Int, ageMonths: Int, type: String, yieldFactor: Double): Int =
    (bottleYield(barrels, proof) * remainingSpirit(ageMonths, type, yieldFactor)).toInt()

fun warehouseCost(capacity: Int): Double = capacity * 200.0
fun maintenanceCost(capacity: Int): Double = capacity * 20.0

data class BusinessState(
    val cooldown: Int,
    val demandQuarters: Int,
    val demandType: String,
    val costQuarters: Int,
    val weatherQuarters: Int,
    val debt: Double,
    val negativeQuarters: Int = 0,
    val outcome: String = "",
) {
    fun demandFactor(type: String): Double = when {
        demandQuarters == 0 -> 1.0
        type == demandType -> 0.8
        else -> 1.05
    }
    val productionFactor: Double get() = if (costQuarters > 0) 1.2 else 1.0
    val storageFactor: Double get() = if (weatherQuarters > 0) 1.2 else 1.0
}

data class ReleaseRecipe(
    val id: Long,
    val name: String,
    val type: String,
    val grade: ProductionGrade,
    val cask: Cask,
    val targetAge: Int,
    val proof: Int,
    val nextEdition: Int,
    val revenue: Double,
    val popularity: Double = 0.0,
)

data class Standing(
    val game: Game,
    val netWorth: Double,
    val profit: Double,
    val sales: Double,
    val reputation: Int,
    val assetValue: Double,
    val acquisitionPrice: Double,
    val barrels: Int,
    val cases: Long,
    val storageCost: Double,
    val maintenanceLiability: Double,
    val debt: Double,
    val brandValue: Double = 0.0,
    val portfolio: List<ReleaseRecipe> = emptyList(),
    val marketReach: Int = 1,
)
