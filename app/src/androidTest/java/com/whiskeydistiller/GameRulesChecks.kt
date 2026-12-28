package com.whiskeydistiller

import kotlin.math.pow

object GameRulesChecks {
    @JvmStatic
    fun main(args: Array<String>) {
        run()
        println("Quality, maturation, proof, and demand checks passed.")
    }

    fun run() {
        val fresh = spiritQuality(55, 0, "BOURBON", Cask.FRESH_OAK)
        val mature = spiritQuality(55, 72, "BOURBON", Cask.FRESH_OAK)
        val overAged = spiritQuality(55, 120, "BOURBON", Cask.FRESH_OAK)
        check(mature > fresh && overAged < mature)
        check(spiritQuality(55, 96, "BOURBON", Cask.REFILL) > mature)
        check(spiritQuality(55, 60, "BOURBON", Cask.FRESH_OAK) == 80)
        check(spiritQuality(55, 72, "SCOTCH", Cask.FRESH_OAK) < mature)
        check(spiritQuality(75, 72, "BOURBON", Cask.FRESH_OAK) == 100)
        check(spiritQuality(35, 300, "BOURBON", Cask.FRESH_OAK) == 1)
        check(qualityBreakdown(55, 78, "BOURBON", Cask.FRESH_OAK) == QualityBreakdown(55, 30, 2))
        check(spiritQuality(55, 75, "BOURBON", Cask.FRESH_OAK) == mature - 1)
        check(bottledQuality(mature, 12, 120) == mature)
        check(bottledQuality(fresh, 0, 120) == fresh - 12)
        check(bottleYield(2, 80) == 40)
        check(bottleYield(2, 100) == 32)
        check(bottleYield(2, 120) == 26)
        check(runCatching { bottleYield(2, 0) }.isFailure)
        val price = suggestedPrice(mature, 100)
        val valueDemand = quarterlyDemand(mature, 100, price * 0.75, 1.0)
        val premiumDemand = quarterlyDemand(mature, 100, price * 1.25, 1.0)
        check(valueDemand > premiumDemand)
        check(quarterlyDemand(mature, 100, price, 1.25) > quarterlyDemand(mature, 100, price, 0.85))
        check(quarterlyDemand(90, 100, 2_000.0, 1.0) > quarterlyDemand(40, 100, 2_000.0, 1.0))
        check(runCatching { quarterlyDemand(mature, 100, Double.NaN, 1.0) }.isFailure)
        check(runCatching { quarterlyDemand(mature, 100, -1.0, 1.0) }.isFailure)
        check(quarterlyDemand(1, 80, 10_000.0, 0.85) == 0)
        check(quarterlyDemand(1, 80, suggestedPrice(1, 80), 0.85) > 0)
        check(quarterlyDemand(1, 80, tierPrice(suggestedPrice(1, 80), PriceTier.VALUE), 0.85) > 0)
        check(!specialReleaseEligible(59, 70) && !specialReleaseEligible(60, 69))
        check(specialReleaseEligible(60, 70))
        val specialPrice = suggestedPrice(80, 100, special = true)
        val regularPrice = suggestedPrice(80, 100)
        check(specialPrice == regularPrice * 1.25)
        val regularDemand = quarterlyDemand(80, 100, regularPrice, 1.0)
        val specialDemand = quarterlyDemand(80, 100, specialPrice, 1.0, special = true)
        val promotedDemand = quarterlyDemand(80, 100, regularPrice, 1.0, campaign = true)
        check(specialDemand > regularDemand && promotedDemand > regularDemand)
        check(quarterlyDemand(80, 100, specialPrice * 1.25, 1.0, special = true) < specialDemand)
        check(marketCapacity("RYE", 2, campaign = true) == 108)
        check(marketCapacity("RYE", 3, campaign = true) == 72)
        check(competitionChance(1) == 20 && competitionChance(100) == 80)
        check(competitionChance(80) > competitionChance(40))
        check(runCatching { competitionChance(0) }.isFailure)
        check(competitionTurn(2020, 4) + 1 == competitionTurn(2021, 1))
        val awardDemand = quarterlyDemand(80, 100, regularPrice, 1.0, award = true)
        check(awardDemand > regularDemand)
        check(quarterlyDemand(80, 100, regularPrice, 1.0, campaign = true, award = true) > awardDemand)
        // Maturation can pay for storage, but indefinite aging cannot be a money printer.
        fun netValue(months: Int): Double {
            val quality = spiritQuality(55, months, "BOURBON", Cask.FRESH_OAK)
            val cases = maturedYield(1, 100, months, "BOURBON", 1.0)
            return cases * (suggestedPrice(quality, 100) - DISTRIBUTION_COST_PER_CASE) - ProductionGrade.SELECT.cost - months / 3 * 100
        }
        check(netValue(72) > netValue(0))
        check(netValue(96) < netValue(72))
        check(netValue(72) > 0)
        check(maturedYield(1, 100, 60, "BOURBON", 1.0) < bottleYield(1, 100))
        check(maturedYield(1, 100, 60, "SCOTCH", 1.0) > maturedYield(1, 100, 60, "BOURBON", 1.0))
        check(maturedYield(1, 100, 60, "BOURBON", 0.5) < maturedYield(1, 100, 60, "BOURBON", 1.0))
        BusinessRisk.entries.forEach { risk ->
            check(kotlin.math.abs(1 - (1 - quarterlyChance(risk.annualChance)).pow(4.0) - risk.annualChance) < 0.00001)
        }
    }
}
