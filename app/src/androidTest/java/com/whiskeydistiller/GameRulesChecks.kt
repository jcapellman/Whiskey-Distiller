package com.whiskeydistiller

object GameRulesChecks {
    @JvmStatic
    fun main(args: Array<String>) {
        run()
        println("Quality, maturation, proof, and demand checks passed.")
    }

    fun run() {
        val fresh = spiritQuality(55, 0, "BOURBON", Cask.FRESH_OAK)
        val mature = spiritQuality(55, 12, "BOURBON", Cask.FRESH_OAK)
        val overAged = spiritQuality(55, 24, "BOURBON", Cask.FRESH_OAK)
        check(mature > fresh && overAged < mature)
        check(spiritQuality(55, 24, "BOURBON", Cask.REFILL) > overAged)
        check(spiritQuality(55, 24, "BOURBON", Cask.REFILL) > mature)
        check(spiritQuality(55, 12, "SCOTCH", Cask.FRESH_OAK) < mature)
        check(spiritQuality(75, 12, "BOURBON", Cask.FRESH_OAK) == 100)
        check(spiritQuality(35, 120, "BOURBON", Cask.FRESH_OAK) == 1)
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
        check(quarterlyDemand(90, 100, 20.0, 1.0) > quarterlyDemand(40, 100, 20.0, 1.0))
        check(runCatching { quarterlyDemand(mature, 100, Double.NaN, 1.0) }.isFailure)
        check(runCatching { quarterlyDemand(mature, 100, -1.0, 1.0) }.isFailure)
        check(quarterlyDemand(1, 80, 100.0, 0.85) == 0)
        // Maturation can pay for storage, but indefinite aging cannot be a money printer.
        fun netValue(months: Int): Double {
            val quality = spiritQuality(55, months, "BOURBON", Cask.FRESH_OAK)
            return bottleYield(1, 100) * suggestedPrice(quality, 100) - 30 - months / 3 * 10
        }
        check(netValue(12) > netValue(0))
        check(netValue(24) < netValue(12))
    }
}
