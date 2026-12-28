package com.whiskeydistiller

import kotlin.math.pow
import kotlin.math.round

internal val spiritTypes = listOf("WHISKEY", "RYE", "SCOTCH", "BOURBON")

const val CAMPAIGN_COST = 5_000.0
const val SPECIAL_RELEASE_COST_PER_BARREL = 500.0
const val SPECIAL_RELEASE_MIN_MONTHS = 60
const val SPECIAL_RELEASE_MIN_QUALITY = 70
const val COMPETITION_ENTRY_COST = 2_000.0

enum class ProductionGrade(val label: String, val cost: Double, val quality: Int) {
    STANDARD("Standard", 2_000.0, 40),
    SELECT("Select grain / careful cuts", 3_000.0, 55),
    RESERVE("Reserve grain / narrow cuts", 4_500.0, 70),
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
    val special: Boolean,
    val awardActive: Boolean,
    val lastCompetitionTurn: Long,
    val recipeId: Long? = null,
    val edition: Int = 1,
    val peakPopularity: Double = 0.0,
    val inheritedPopularity: Double = 0.0,
)

fun competitionChance(quality: Int): Int {
    require(quality in 1..100)
    return 20 + quality * 60 / 100
}

fun competitionTurn(year: Int, quarter: Int): Long {
    require(quarter in 1..4)
    return year.toLong() * 4 + quarter
}

fun peakMonths(type: String, cask: Cask): Int {
    val months = when (type) {
        "BOURBON" -> 72
        "RYE" -> 84
        "WHISKEY" -> 96
        "SCOTCH" -> 120
        else -> error("Unknown spirit type: $type")
    }
    return months + if (cask == Cask.REFILL) 24 else 0
}

data class QualityBreakdown(val base: Int, val maturation: Int, val oakPenalty: Int) {
    val quality: Int get() = (base + maturation - oakPenalty).coerceIn(1, 100)
}

fun qualityBreakdown(base: Int, ageMonths: Int, type: String, cask: Cask): QualityBreakdown {
    val peak = peakMonths(type, cask)
    val maturation = (if (cask == Cask.REFILL) 45 else 30) * ageMonths.coerceAtMost(peak) / peak
    val oakPenalty = (ageMonths - peak).coerceAtLeast(0) / 3
    return QualityBreakdown(base, maturation, oakPenalty)
}

fun spiritQuality(base: Int, ageMonths: Int, type: String, cask: Cask): Int =
    qualityBreakdown(base, ageMonths, type, cask).quality

fun bottledQuality(quality: Int, ageMonths: Int, proof: Int): Int =
    (quality - if (proof == 120 && ageMonths < 12) 12 else 0).coerceIn(1, 100)

fun bottleYield(barrels: Int, proof: Int): Int {
    require(barrels > 0 && proof in listOf(80, 100, 120)) { "Choose 80, 100, or 120 proof." }
    return Math.toIntExact(barrels.toLong() * 16 * 100 / proof)
}

fun specialReleaseEligible(ageMonths: Int, quality: Int): Boolean =
    ageMonths >= SPECIAL_RELEASE_MIN_MONTHS && quality >= SPECIAL_RELEASE_MIN_QUALITY

fun suggestedPrice(quality: Int, proof: Int, special: Boolean = false): Double =
    roundedPrice(((100.0 + quality * 2.0 + (quality - 50).coerceAtLeast(0).toDouble().pow(2) * 0.3) *
        proof / 100 * if (special) 1.25 else 1.0).coerceAtLeast(100.0))

fun roundedPrice(amount: Double): Double = round(amount * 100) / 100

fun tierPrice(suggested: Double, tier: PriceTier): Double =
    roundedPrice((suggested * tier.multiplier).coerceIn(100.0, 10_000.0))

fun marketFactor(type: String, quarter: Int): Double {
    require(type in spiritTypes && quarter in 1..4)
    return if (spiritTypes[quarter - 1] == type) 1.25 else 0.85
}

fun quarterlyDemand(
    quality: Int,
    proof: Int,
    price: Double,
    market: Double,
    special: Boolean = false,
    campaign: Boolean = false,
    award: Boolean = false,
    inheritedPopularity: Double = 0.0,
): Int {
    require(price.isFinite() && price in 100.0..10_000.0) { "Case price must be between $100 and $10,000." }
    val priceRatio = suggestedPrice(quality, proof, special) / price
    val specialFactor = if (special) 1.25 else 1.0
    val campaignFactor = if (campaign) 1.5 else 1.0
    val awardFactor = if (award) 1.5 else 1.0
    return (maxOf(3 * (4 + quality / 8.0), inheritedPopularity) *
        market * priceRatio.pow(2) * specialFactor * campaignFactor * awardFactor)
        .toInt().coerceIn(0, 450)
}

fun marketCapacity(type: String, quarter: Int, campaign: Boolean): Int {
    val capacity = if (marketFactor(type, quarter) > 1) 72 else 48
    return if (campaign) capacity * 3 / 2 else capacity
}
