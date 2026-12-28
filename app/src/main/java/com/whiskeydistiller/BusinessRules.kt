package com.whiskeydistiller

import kotlin.math.pow

const val DISTRIBUTION_COST_PER_CASE = 35.0
const val WAREHOUSE_OVERHEAD_PER_BARREL = 3.0
const val INSURANCE_PER_CAPACITY = 2.0
const val SAFETY_COST_PER_CAPACITY = 100.0
const val LOAN_LIMIT = 250_000.0
const val BUYOUT_CASH_LIMIT = 25_000.0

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
)
