package com.whiskeydistiller

import kotlin.math.pow
import kotlin.math.round

internal val spiritTypes = listOf("WHISKEY", "RYE", "SCOTCH", "BOURBON")

enum class ProductionGrade(val label: String, val cost: Double, val quality: Int) {
    STANDARD("Standard", 20.0, 40),
    SELECT("Select grain / careful cuts", 30.0, 55),
    RESERVE("Reserve grain / narrow cuts", 45.0, 70),
}

enum class Cask(val label: String) {
    FRESH_OAK("Fresh oak: faster maturation, earlier oak risk"),
    REFILL("Refill oak: slower maturation, higher quality ceiling"),
}

enum class PriceTier(val label: String, val multiplier: Double) {
    VALUE("Value", 0.75),
    STANDARD("Standard", 1.0),
    PREMIUM("Premium", 1.25),
}

data class BottledRelease(
    val id: Long,
    val name: String,
    val type: String,
    val quality: Int,
    val proof: Int,
    val inventory: Int,
    val price: Double,
    val revenue: Double,
)

fun peakMonths(type: String, cask: Cask): Int {
    val months = when (type) {
        "BOURBON" -> 12
        "RYE" -> 15
        "WHISKEY" -> 18
        "SCOTCH" -> 24
        else -> error("Unknown spirit type: $type")
    }
    return months + if (cask == Cask.REFILL) 12 else 0
}

fun spiritQuality(base: Int, ageMonths: Int, type: String, cask: Cask): Int {
    val peak = peakMonths(type, cask)
    val maturation = (if (cask == Cask.REFILL) 45 else 30) * ageMonths.coerceAtMost(peak) / peak
    val oakPenalty = (ageMonths - peak).coerceAtLeast(0) * 2
    return (base + maturation - oakPenalty).coerceIn(1, 100)
}

fun bottledQuality(quality: Int, ageMonths: Int, proof: Int): Int =
    (quality - if (proof == 120 && ageMonths < 12) 12 else 0).coerceIn(1, 100)

fun bottleYield(barrels: Int, proof: Int): Int {
    require(barrels > 0 && proof in listOf(80, 100, 120)) { "Choose 80, 100, or 120 proof." }
    return Math.toIntExact(barrels.toLong() * 16 * 100 / proof)
}

fun suggestedPrice(quality: Int, proof: Int): Double =
    roundedPrice((6.0 + quality * 0.22) * proof / 100)

fun roundedPrice(amount: Double): Double = round(amount * 100) / 100

fun marketFactor(type: String, quarter: Int): Double {
    require(type in spiritTypes && quarter in 1..4)
    return if (spiritTypes[quarter - 1] == type) 1.25 else 0.85
}

fun quarterlyDemand(quality: Int, proof: Int, price: Double, market: Double): Int {
    require(price.isFinite() && price in 1.0..100.0) { "Case price must be between $1 and $100." }
    val priceRatio = suggestedPrice(quality, proof) / price
    return ((4 + quality / 8.0) * market * priceRatio.pow(2)).toInt().coerceIn(0, 100)
}
