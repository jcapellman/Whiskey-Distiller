package com.whiskeydistiller

import android.content.ContentValues
import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Bundle
import java.util.UUID
import kotlin.math.abs
import kotlin.random.Random

private val calmBusiness = object : Random() {
    override fun nextBits(bitCount: Int): Int = 0
    override fun nextDouble(): Double = 0.999999
}

class GameplayTestRunner : Instrumentation() {
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        val name = "gameplay-test-${UUID.randomUUID()}.db"
        val db = GameDatabase(targetContext, name, businessRandom = calmBusiness)
        val result = Bundle()
        var resultCode = Activity.RESULT_OK
        try {
            GameRulesChecks.run()
            checkMigration()
            checkReleaseMigration()
            checkVersionThreeMigration()
            checkVersionFourMigration()
            checkVersionFiveMigration()
            checkCompetitions()
            checkBusinessFeatures()
            checkGrowthAndSolvency()
            checkLineagePopularity()
            checkVersionSixMigration()
            checkRivalPortfolios()
            checkVersionSevenMigration()
            val gameId = db.createGame("Test distillery", "Tester")
            val otherGameId = db.createGame("Other", "Tester")
            db.addWarehouse(gameId, "Warehouse", 100)
            val warehouseId = db.warehouses(gameId).single().id
            db.addBatch(gameId, warehouseId, "First", 2, "BOURBON")
            check(db.game(gameId)!!.cash == 226_000.0)
            check(db.warehouses(gameId).single().barrelsStored == 2)
            val batchId = db.batches(gameId).single().id
            check(runCatching { db.releaseBatch(otherGameId, batchId) }.isFailure)
            check(runCatching { db.addBatch(gameId, warehouseId, "Too expensive", 51, "RYE", ProductionGrade.RESERVE) }.isFailure)
            check(db.game(gameId)!!.cash == 226_000.0 && db.batches(gameId).size == 1)
            check(runCatching { db.emergencyFunding(gameId) }.isFailure)

            db.nextTurn(gameId)
            check(db.game(gameId)!!.cash == 225_500.0)
            check(db.batches(gameId).single().ageMonths == 3)
            val batch = db.batches(gameId).single()
            check(batch.baseQuality in 35..45 && batch.quality > batch.baseQuality)
            check(runCatching { db.releaseBatch(gameId, batchId, price = -1.0) }.isFailure)
            check(db.batches(gameId).size == 1 && db.releases(gameId).isEmpty())
            db.releaseBatch(gameId, batchId)
            check(db.game(gameId)!!.cash == 225_500.0)
            check(db.batches(gameId).isEmpty())
            check(db.warehouses(gameId).single().barrelsStored == 0)
            check(db.ledger(gameId).map { it.amount } == listOf(-500.0, -4_000.0, -20_000.0))
            check(db.events(gameId).any { it.description.startsWith("Bottled First") })
            check(runCatching { db.releaseBatch(gameId, batchId) }.isFailure)
            val release = db.releases(gameId).single()
            check(release.inventory == 31 && release.revenue == 0.0 && release.quality == batch.quality)
            check(runCatching { db.priceRelease(otherGameId, release.id, 2_000.0) }.isFailure)
            check(runCatching { db.priceRelease(gameId, release.id, Double.NaN) }.isFailure)
            db.priceRelease(gameId, release.id, release.price * 1.25)
            val repriced = db.releases(gameId).single()
            check(repriced.price == roundedPrice(release.price * 1.25))
            db.nextTurn(gameId)
            val sold = db.releases(gameId).single()
            check(sold.inventory in 1..30 && sold.revenue > 0 && sold.quality == release.quality)
            check(db.game(gameId)!!.cash == 225_200.0 + sold.revenue - (31 - sold.inventory) * DISTRIBUTION_COST_PER_CASE)
            check(db.ledger(gameId).any { it.amount == sold.revenue && it.description.startsWith("Sold ") })
            check(db.ledger(gameId).first().date.startsWith("3-"))

            db.writableDatabase.execSQL("UPDATE games SET cash = -50 WHERE id = ?", arrayOf(gameId))
            check(runCatching { db.emergencyFunding(gameId) }.isFailure)
            while (db.releases(gameId).any { it.inventory > 0 }) db.nextTurn(gameId)
            check(abs(db.releases(gameId).single().revenue - 31 * repriced.price) < 0.0001)
            db.writableDatabase.execSQL("UPDATE games SET cash = -50 WHERE id = ?", arrayOf(gameId))
            db.emergencyFunding(gameId)
            check(db.game(gameId)!!.cash == 100_000.0)
            check(db.ledger(gameId).first().amount == 100_050.0)
            check(db.businessState(gameId).debt == 100_050.0)
            checkSharedMarket(db)
            checkMarketingAndSpecial(db, name)
            db.close()
            GameDatabase(targetContext, name).use { reopened ->
                check(reopened.game(gameId)!!.cash == 100_000.0)
                check(reopened.batches(gameId).isEmpty())
                check(reopened.releases(gameId).single().inventory == 0)
                check(abs(reopened.releases(gameId).single().revenue - 31 * repriced.price) < 0.0001)
            }
            result.putString(REPORT_KEY_STREAMRESULT, "\nGameplay database checks passed.\n")
        } catch (error: Throwable) {
            resultCode = Activity.RESULT_CANCELED
            result.putString(REPORT_KEY_STREAMRESULT, "\nGameplay database checks failed:\n${error.stackTraceToString()}\n")
        } finally {
            db.close()
            targetContext.deleteDatabase(name)
        }
        finish(resultCode, result)
    }

    private fun checkSharedMarket(db: GameDatabase) {
        val gameId = db.createGame("Market test", "Tester")
        db.addWarehouse(gameId, "Warehouse", 50)
        val warehouseId = db.warehouses(gameId).single().id
        repeat(6) {
            db.addBatch(gameId, warehouseId, "Release $it", 1, "RYE")
            db.releaseBatch(gameId, db.batches(gameId).single().id, price = 100.0)
        }
        db.nextTurn(gameId)
        check(db.releases(gameId).sumOf { 16 - it.inventory } == 72)
        check(db.game(gameId)!!.cash == 232_530.0)
        db.nextTurn(gameId)
        check(db.releases(gameId).all { it.inventory == 0 })
        check(db.game(gameId)!!.cash == 233_940.0)
    }

    private fun checkRivalPortfolios() {
        val name = "rival-portfolios-${UUID.randomUUID()}.db"
        try {
            GameDatabase(targetContext, name, businessRandom = calmBusiness).use { db ->
                val id = db.createGame("Portfolio test", "Tester")
                val rivals = db.standings(id).filter { it.game.id != id }
                check(rivals.map { it.game.rivalProfile }.toSet().size == 8)
                rivals.forEach { rival ->
                    val profile = rivalProfiles.first { it.key == rival.game.rivalProfile }
                    val flagship = db.releases(rival.game.id).single()
                    check(flagship.name in profile.flagships && flagship.type == profile.type)
                    check(flagship.proof == profile.proof)
                    check(flagship.price == tierPrice(suggestedPrice(flagship.quality, flagship.proof, flagship.special), profile.tier))
                }
                val craft = rivals.first { it.game.rivalProfile == "craft" }
                val group = rivals.first { it.game.rivalProfile == "mass-market" }
                val otherGroup = rivals.first { it.game.rivalProfile == "heritage-group" }
                val flagship = db.releases(craft.game.id).single()
                val originalAge = db.batches(craft.game.id).associate { it.id to it.ageMonths }
                val playerReach = db.marketReach(id)
                val totalReach = db.standings(id).sumOf { it.marketReach }
                db.acquireRival(group.game.id, craft.game.id)
                check(db.marketReach(id) == playerReach)
                check(db.marketReach(group.game.id) == group.game.marketSize + craft.game.marketSize)
                check(db.standings(id).sumOf { it.marketReach } == totalReach)
                check(db.releases(group.game.id).any { it.id == flagship.id })
                check(db.batches(group.game.id).filter { it.id in originalAge }.all { it.ageMonths == originalAge.getValue(it.id) })
                check(db.events(id).any { it.description.contains("acquired ${craft.game.distilleryName}") })
                check(runCatching { db.acquireRival(group.game.id, id) }.isFailure)
                check(runCatching { db.acquireRival(otherGroup.game.id, craft.game.id) }.isFailure)
                db.writableDatabase.execSQL("UPDATE games SET cash = 100000000 WHERE id = ?", arrayOf(id))
                db.acquireRival(id, group.game.id)
                check(db.marketReach(id) == 1 + group.game.marketSize + craft.game.marketSize)
                check(db.standings(id).sumOf { it.marketReach } == totalReach)
                repeat(8) { db.nextTurn(id) }
                check(db.recipes(otherGroup.game.id).any { it.nextEdition > 2 })
                GameDatabase(targetContext, name).use { reopened ->
                    check(reopened.marketReach(id) == 1 + group.game.marketSize + craft.game.marketSize)
                    check(reopened.game(otherGroup.game.id)!!.rivalProfile == otherGroup.game.rivalProfile)
                }
            }
        } finally {
            targetContext.deleteDatabase(name)
        }
        val acquisitionRandom = object : Random() {
            private var draws = 0
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextDouble(): Double = if (++draws == 10) 0.0 else 0.999999
        }
        try {
            GameDatabase(targetContext, name, businessRandom = acquisitionRandom).use { db ->
                val id = db.createGame("Consolidation", "Tester")
                val totalReach = db.standings(id).sumOf { it.marketReach }
                db.nextTurn(id)
                check(db.standings(id).size == 8)
                check(db.standings(id).sumOf { it.marketReach } == totalReach)
                check(db.marketReach(id) == 1)
                check(db.events(id).any { it.description.contains("acquired") })
            }
        } finally {
            targetContext.deleteDatabase(name)
        }
    }

    private fun checkVersionSevenMigration() {
        val name = "version-seven-${UUID.randomUUID()}.db"
        try {
            VersionSevenDatabase(targetContext, name).use { old ->
                old.writableDatabase.execSQL("INSERT INTO games (id, distillery_name, player_name, year, quarter, cash, world_expanded) VALUES (1, 'Player', 'Tester', 2020, 1, 12345, 1)")
                old.writableDatabase.execSQL("INSERT INTO games (id, distillery_name, player_name, year, quarter, cash, parent_id, acquired, market_size) VALUES (2, 'Continental Spirits', 'Rival', 2020, 1, 1000000, 1, 0, 4)")
                old.writableDatabase.execSQL("INSERT INTO games (id, distillery_name, player_name, year, quarter, cash, parent_id, acquired) VALUES (3, 'Little Fork', 'Rival', 2020, 1, 30000, 1, 1)")
            }
            GameDatabase(targetContext, name).use { db ->
                check(db.game(1)!!.cash == 12_345.0)
                check(db.game(2)!!.distilleryName == "Continental Spirits" && db.game(2)!!.rivalProfile == "mass-market")
                check(db.game(3)!!.rivalProfile == "craft")
                check(db.marketReach(1) == 2 && db.marketReach(2) == 4)
                check(db.standings(1).size == 2)
            }
        } finally {
            targetContext.deleteDatabase(name)
        }
    }

    private fun checkGrowthAndSolvency() {
        val name = "growth-test-${UUID.randomUUID()}.db"
        try {
            GameDatabase(targetContext, name, businessRandom = calmBusiness).use { db ->
                val id = db.createGame("Growth", "Tester")
                check(db.game(id)!!.cash == 250_000.0)
                val competitors = db.standings(id).filter { it.game.id != id }
                check(competitors.size == 8 && competitors.count { it.game.marketSize >= 4 } == 2)
                val initialWorth = db.standings(id).first { it.game.id == id }.netWorth
                db.takeLoan(id, 100_000.0)
                check(db.businessState(id).debt == 100_000.0)
                check(db.standings(id).first { it.game.id == id }.netWorth == initialWorth)
                check(db.standings(id).first { it.game.id == id }.profit == 0.0)
                check(runCatching { db.takeLoan(id, 250_000.0) }.isFailure)
                db.nextTurn(id)
                check(db.game(id)!!.cash == 349_000.0)
                db.repayFunding(id)
                check(db.game(id)!!.cash == 249_000.0 && db.businessState(id).debt == 0.0)
                val giant = competitors.maxBy { it.game.marketSize }
                val rivalRelease = db.releases(giant.game.id).single()
                val quoteBefore = db.standings(id).first { it.game.id == giant.game.id }.acquisitionPrice
                db.writableDatabase.execSQL("UPDATE releases SET peak_popularity = 200 WHERE id = ?", arrayOf(rivalRelease.id))
                val quoteAfter = db.standings(id).first { it.game.id == giant.game.id }
                check(quoteAfter.brandValue > 0 && quoteAfter.acquisitionPrice > quoteBefore)
                db.writableDatabase.execSQL("UPDATE games SET cash = 100000000 WHERE id = ?", arrayOf(id))
                db.acquireRival(id, giant.game.id)
                check(db.marketReach(id) == 1 + giant.game.marketSize)
                check(db.recipes(id).any { it.id == rivalRelease.recipeId && it.popularity == 200.0 })

                db.writableDatabase.execSQL("UPDATE games SET cash = -1 WHERE id = ?", arrayOf(id))
                val offer = checkNotNull(db.buyoutOffer(id))
                val warehouse = run {
                    db.writableDatabase.execSQL("UPDATE games SET cash = 10000 WHERE id = ?", arrayOf(id))
                    db.addWarehouse(id, "For sale", 50)
                    db.writableDatabase.execSQL("UPDATE games SET cash = -1 WHERE id = ?", arrayOf(id))
                    db.warehouses(id).first { it.name == "For sale" }
                }
                db.acceptBuyout(id, offer.game.id)
                check(db.businessState(id).outcome.contains(offer.game.distilleryName))
                check(db.warehouses(offer.game.id).any { it.id == warehouse.id })
                check(runCatching { db.nextTurn(id) }.isFailure)
                GameDatabase(targetContext, name).use { reopened ->
                    check(reopened.businessState(id).outcome.contains(offer.game.distilleryName))
                }

                val bankrupt = db.createGame("Bankrupt", "Tester")
                db.writableDatabase.execSQL("UPDATE games SET cash = -1 WHERE id = ?", arrayOf(bankrupt))
                repeat(2) {
                    db.nextTurn(bankrupt)
                    check(db.businessState(bankrupt).negativeQuarters == it + 1)
                    check(db.businessState(bankrupt).outcome.isEmpty())
                }
                db.takeLoan(bankrupt, 50_000.0)
                db.nextTurn(bankrupt)
                check(db.businessState(bankrupt).negativeQuarters == 0)
                db.writableDatabase.execSQL("UPDATE games SET cash = -1 WHERE id = ?", arrayOf(bankrupt))
                repeat(3) { db.nextTurn(bankrupt) }
                check(db.businessState(bankrupt).outcome.contains("Insolvent"))
                check(runCatching { db.nextTurn(bankrupt) }.isFailure)
                check(runCatching { db.takeLoan(bankrupt, 50_000.0) }.isFailure)
            }
        } finally {
            targetContext.deleteDatabase(name)
        }
    }

    private fun checkLineagePopularity() {
        val name = "popularity-test-${UUID.randomUUID()}.db"
        try {
            GameDatabase(targetContext, name, businessRandom = calmBusiness).use { db ->
                val id = db.createGame("Brand", "Tester")
                db.addWarehouse(id, "Warehouse", 100)
                val warehouse = db.warehouses(id).single()
                db.addBatch(id, warehouse.id, "Flagship", 10, "RYE", ProductionGrade.SELECT)
                val batch = db.batches(id).single()
                db.writableDatabase.execSQL("UPDATE batches SET age_months = 84, base_quality = 55 WHERE id = ?", arrayOf(batch.id))
                db.releaseBatch(id, batch.id)
                db.nextTurn(id)
                val first = db.releases(id).single()
                check(first.peakPopularity > 0)
                val recipe = db.recipes(id).single()
                check(recipe.popularity == first.peakPopularity)
                check(db.standings(id).first { it.game.id == id }.brandValue > 0)
                db.repeatRecipe(id, recipe.id, warehouse.id, 2)
                val second = db.batches(id).single()
                db.writableDatabase.execSQL("UPDATE batches SET age_months = 84, base_quality = 55 WHERE id = ?", arrayOf(second.id))
                db.releaseBatch(id, second.id)
                val edition = db.releases(id).last()
                check(edition.inheritedPopularity == first.peakPopularity)
                val base = quarterlyDemand(edition.quality, edition.proof, edition.price, 1.0)
                check(quarterlyDemand(edition.quality, edition.proof, edition.price, 1.0, inheritedPopularity = edition.inheritedPopularity) > base)
                db.repeatRecipe(id, recipe.id, warehouse.id, 2)
                val third = db.batches(id).single()
                db.writableDatabase.execSQL("UPDATE batches SET age_months = 84, base_quality = 60 WHERE id = ?", arrayOf(third.id))
                db.releaseBatch(id, third.id)
                check(db.releases(id).last().inheritedPopularity > edition.inheritedPopularity)
                db.repeatRecipe(id, recipe.id, warehouse.id, 2)
                val fourth = db.batches(id).single()
                db.writableDatabase.execSQL("UPDATE batches SET age_months = 0, base_quality = 35 WHERE id = ?", arrayOf(fourth.id))
                db.releaseBatch(id, fourth.id)
                check(db.releases(id).last().inheritedPopularity == 0.0)
                GameDatabase(targetContext, name).use { reopened ->
                    check(reopened.releases(id).first { it.id == edition.id }.inheritedPopularity == first.peakPopularity)
                }
            }
        } finally {
            targetContext.deleteDatabase(name)
        }
    }

    private fun checkVersionSixMigration() {
        val name = "version-six-test-${UUID.randomUUID()}.db"
        try {
            VersionSixDatabase(targetContext, name).use { old ->
                old.writableDatabase.execSQL("INSERT INTO games (id, distillery_name, player_name, year, quarter, cash) VALUES (1, 'Old', 'Tester', 2020, 1, 12345)")
                old.writableDatabase.execSQL("INSERT INTO business (game_id, debt) VALUES (1, 500)")
                repeat(4) {
                    old.writableDatabase.execSQL("INSERT INTO games (distillery_name, player_name, year, quarter, cash, parent_id) VALUES (?, 'Rival', 2020, 1, 50000, 1)",
                        arrayOf<Any>("Existing $it"))
                }
            }
            GameDatabase(targetContext, name, businessRandom = calmBusiness).use { db ->
                check(db.game(1)!!.cash == 12_345.0 && db.businessState(1).debt == 500.0)
                check(db.businessState(1).negativeQuarters == 0 && db.businessState(1).outcome.isEmpty())
                check(db.standings(1).size == 9)
                check(db.standings(1).count { it.game.distilleryName.startsWith("Existing ") } == 4)
            }
        } finally {
            targetContext.deleteDatabase(name)
        }
    }
    private fun checkMarketingAndSpecial(db: GameDatabase, databaseName: String) {
        val gameId = db.createGame("Campaign test", "Tester")
        val otherId = db.createGame("Other campaign", "Tester")
        check(runCatching { db.startCampaign(gameId) }.isFailure)
        db.addWarehouse(gameId, "Warehouse", 50)
        val warehouseId = db.warehouses(gameId).single().id
        db.addBatch(gameId, warehouseId, "Market", 10, "RYE")
        db.releaseBatch(gameId, db.batches(gameId).single().id, price = 100.0)
        db.writableDatabase.execSQL("UPDATE games SET cash = 4999 WHERE id = ?", arrayOf(gameId))
        check(runCatching { db.startCampaign(gameId) }.isFailure)
        db.writableDatabase.execSQL("UPDATE games SET cash = 75000 WHERE id = ?", arrayOf(gameId))
        db.startCampaign(gameId)
        check(db.game(gameId)!!.campaignActive && db.game(gameId)!!.cash == 70_000.0)
        check(!db.game(otherId)!!.campaignActive)
        check(db.ledger(gameId).first().amount == -CAMPAIGN_COST)
        check(runCatching { db.startCampaign(gameId) }.isFailure)
        check(db.game(gameId)!!.cash == 70_000.0)
        GameDatabase(targetContext, databaseName).use { reopened ->
            check(reopened.game(gameId)!!.campaignActive)
        }
        db.nextTurn(gameId)
        check(!db.game(gameId)!!.campaignActive)
        check(db.releases(gameId).single().inventory == 52)
        check(db.game(gameId)!!.cash == 76_870.0)
        check(db.events(gameId).count { it.description.contains("campaign ran") } == 1)
        db.nextTurn(gameId)
        check(db.releases(gameId).single().inventory == 4)

        val specialGame = db.createGame("Special test", "Tester")
        db.addWarehouse(specialGame, "Warehouse", 50)
        db.addBatch(specialGame, db.warehouses(specialGame).single().id, "Reserve", 1, "BOURBON")
        val id = db.batches(specialGame).single().id
        check(runCatching { db.releaseBatch(specialGame, id, special = true) }.isFailure)
        db.writableDatabase.execSQL("UPDATE batches SET age_months = 60, base_quality = 40 WHERE id = ?", arrayOf(id))
        check(runCatching { db.releaseBatch(specialGame, id, special = true) }.isFailure)
        db.writableDatabase.execSQL("UPDATE batches SET age_months = 60, base_quality = 55 WHERE id = ?", arrayOf(id))
        db.writableDatabase.execSQL("UPDATE games SET cash = 499 WHERE id = ?", arrayOf(specialGame))
        check(runCatching { db.releaseBatch(specialGame, id, special = true) }.isFailure)
        check(db.batches(specialGame).size == 1 && db.releases(specialGame).isEmpty())
        db.writableDatabase.execSQL("UPDATE games SET cash = 5000 WHERE id = ?", arrayOf(specialGame))
        check(runCatching { db.releaseBatch(specialGame, id, price = Double.NaN, special = true) }.isFailure)
        check(db.game(specialGame)!!.cash == 5_000.0 && db.batches(specialGame).size == 1)
        db.releaseBatch(specialGame, id, special = true)
        val release = db.releases(specialGame).single()
        check(release.special && release.quality == 80)
        check(release.price == suggestedPrice(80, 100, special = true))
        check(db.game(specialGame)!!.cash == 4_500.0 && db.ledger(specialGame).first().amount == -500.0)
        GameDatabase(targetContext, databaseName).use { reopened ->
            check(reopened.releases(specialGame).single().special)
        }
        db.nextTurn(specialGame)
        check(db.releases(specialGame).single().inventory == 0)
        check(db.releases(specialGame).single().revenue == 13 * release.price)
    }

    private fun checkCompetitions() {
        val name = "competition-test-${UUID.randomUUID()}.db"
        val random = object : Random() {
            private var next = 0
            override fun nextBits(bitCount: Int): Int = error("Unexpected random call")
            override fun nextInt(until: Int): Int {
                check(until == 100)
                return if (next++ == 0) 0 else 99
            }
        }
        try {
            GameDatabase(targetContext, name, random, calmBusiness).use { db ->
                val gameId = db.createGame("Competition", "Tester")
                val otherId = db.createGame("Other", "Tester")
                db.addWarehouse(gameId, "Warehouse", 50)
                val warehouse = db.warehouses(gameId).single().id
                db.addBatch(gameId, warehouse, "Award contender", 10, "RYE")
                db.releaseBatch(gameId, db.batches(gameId).single().id)
                val id = db.releases(gameId).single().id
                val price = suggestedPrice(80, 100)
                db.writableDatabase.execSQL("UPDATE releases SET quality = 80, price = ? WHERE id = ?", arrayOf<Any>(price, id))
                val cash = db.game(gameId)!!.cash
                check(runCatching { db.enterCompetition(otherId, id) }.isFailure)
                db.writableDatabase.execSQL("UPDATE games SET cash = 100 WHERE id = ?", arrayOf(gameId))
                check(runCatching { db.enterCompetition(gameId, id) }.isFailure)
                db.writableDatabase.execSQL("UPDATE games SET cash = ? WHERE id = ?", arrayOf<Any>(cash, gameId))
                check(db.enterCompetition(gameId, id))
                check(db.game(gameId)!!.cash == cash - COMPETITION_ENTRY_COST)
                check(db.ledger(gameId).first().amount == -COMPETITION_ENTRY_COST)
                check(db.events(gameId).any { it.description.contains("won an award") })
                check(db.releases(gameId).single().awardActive)
                check(runCatching { db.enterCompetition(gameId, id) }.isFailure)
                check(db.game(gameId)!!.cash == cash - COMPETITION_ENTRY_COST)
                GameDatabase(targetContext, name).use { reopened ->
                    check(reopened.releases(gameId).single().awardActive)
                    check(runCatching { reopened.enterCompetition(gameId, id) }.isFailure)
                }
                val expected = quarterlyDemand(80, 100, price, marketFactor("RYE", 2), award = true)
                db.nextTurn(gameId)
                check(db.releases(gameId).single().inventory == 160 - minOf(expected, 72))
                check(!db.releases(gameId).single().awardActive)
                check(!db.enterCompetition(gameId, id))
                check(!db.releases(gameId).single().awardActive)
                check(db.events(gameId).any { it.description.contains("did not win") })
                check(runCatching { db.enterCompetition(gameId, id) }.isFailure)
                db.nextTurn(gameId)
                val expectedUnboosted = quarterlyDemand(80, 100, price, marketFactor("RYE", 3))
                check(db.releases(gameId).single().inventory == 160 - minOf(expected, 72) - expectedUnboosted)
                db.writableDatabase.execSQL("UPDATE releases SET inventory = 0 WHERE id = ?", arrayOf(id))
                check(runCatching { db.enterCompetition(gameId, id) }.isFailure)
            }
        } finally {
            targetContext.deleteDatabase(name)
        }
    }

    private fun checkBusinessFeatures() {
        val name = "business-test-${UUID.randomUUID()}.db"
        try {
            GameDatabase(targetContext, name, businessRandom = calmBusiness).use { db ->
                val gameId = db.createGame("Business", "Tester")
                val otherId = db.createGame("Isolated", "Tester")
                db.addWarehouse(gameId, "Home", 50)
                val warehouseId = db.warehouses(gameId).single().id
                check(db.game(gameId)!!.cash == 240_000.0)
                check(runCatching { db.addWarehouse(gameId, "", 50) }.isFailure)
                db.addBatch(gameId, warehouseId, "Flagship", 2, "BOURBON", ProductionGrade.SELECT, Cask.REFILL)
                val batchId = db.batches(gameId).single().id
                db.writableDatabase.execSQL("UPDATE batches SET age_months = 60 WHERE id = ?", arrayOf(batchId))
                db.releaseBatch(gameId, batchId, 80)
                val recipe = db.recipes(gameId).single()
                check(recipe.targetAge == 60 && recipe.proof == 80 && recipe.cask == Cask.REFILL)
                db.repeatRecipe(gameId, recipe.id, warehouseId, 2)
                val edition = db.batches(gameId).single()
                check(edition.ageMonths == 0 && edition.edition == 2 && edition.recipeId == recipe.id)
                check(edition.productionGrade == ProductionGrade.SELECT && edition.cask == Cask.REFILL)
                check(db.recipes(gameId).single().nextEdition == 3)
                check(runCatching { db.repeatRecipe(otherId, recipe.id, warehouseId, 1) }.isFailure)
                val standings = db.standings(gameId)
                check(standings.size == 9 && db.games().size == 2)
                check(standings.filter { it.game.id != gameId }.all { it.barrels > 0 && it.cases > 0 })
                db.nextTurn(gameId)
                check(db.standings(gameId).all { it.game.quarter == 2 })
                check(db.game(otherId)!!.quarter == 1)
                val rival = db.standings(gameId).last { it.game.id != gameId }
                val stock = db.batches(rival.game.id).associate { it.id to it.ageMonths }
                val oldRecipes = db.recipes(rival.game.id).map { it.id }
                val warehousesBefore = db.warehouses(gameId).size
                db.writableDatabase.execSQL("UPDATE games SET cash = 100000000 WHERE id = ?", arrayOf(gameId))
                check(db.standings(gameId).first().game.id == gameId)
                check(runCatching { db.acquireRival(otherId, rival.game.id) }.isFailure)
                db.acquireRival(gameId, rival.game.id)
                check(db.game(gameId)!!.cash == 100_000_000.0 - rival.acquisitionPrice)
                check(db.warehouses(gameId).size == warehousesBefore + 1)
                check(db.batches(gameId).filter { it.id in stock }.all { it.ageMonths == stock.getValue(it.id) })
                check(db.recipes(gameId).map { it.id }.containsAll(oldRecipes))
                check(db.standings(gameId).size == 8)
                check(runCatching { db.acquireRival(gameId, rival.game.id) }.isFailure)
                val expandedRelease = db.writableDatabase.insertOrThrow("releases", null, ContentValues().apply {
                    put("game_id", gameId)
                    put("name", "Expanded market")
                    put("type", "SCOTCH")
                    put("quality", 100)
                    put("proof", 100)
                    put("inventory", 1_000)
                    put("price", 100.0)
                })
                db.nextTurn(gameId)
                check(db.releases(gameId).first { it.id == expandedRelease }.inventory ==
                    1_000 - marketCapacity("SCOTCH", 3, false) * 2)
                db.writableDatabase.execSQL("UPDATE warehouses SET condition = 20 WHERE id = ?", arrayOf(warehouseId))
                check(runCatching { db.addBatch(gameId, warehouseId, "Blocked", 1, "RYE") }.isFailure)
                db.protectWarehouse(gameId, warehouseId, "Repair")
                check(db.warehouses(gameId).first { it.id == warehouseId }.condition == 100)
                db.protectWarehouse(gameId, warehouseId, "Safety")
                db.protectWarehouse(gameId, warehouseId, "Insurance")
                check(db.warehouses(gameId).first { it.id == warehouseId }.let { it.safety && it.insured })
                db.writableDatabase.execSQL("UPDATE games SET cash = 0 WHERE id = ?", arrayOf(otherId))
                db.emergencyFunding(otherId)
                check(db.businessState(otherId).debt == 100_000.0)
                check(db.standings(otherId).first { it.game.id == otherId }.netWorth == 0.0)
                db.nextTurn(otherId)
                check(db.game(otherId)!!.cash == 99_000.0)
                check(runCatching { db.repayFunding(otherId) }.isFailure)
                db.writableDatabase.execSQL("UPDATE games SET cash = 105000 WHERE id = ?", arrayOf(otherId))
                db.repayFunding(otherId)
                check(db.businessState(otherId).debt == 0.0 && db.game(otherId)!!.cash == 5_000.0)
                GameDatabase(targetContext, name).use { reopened ->
                    check(reopened.standings(gameId).size == 8)
                    check(reopened.recipes(gameId).map { it.id }.contains(recipe.id))
                    check(reopened.warehouses(gameId).first { it.id == warehouseId }.insured)
                }
            }
        } finally {
            targetContext.deleteDatabase(name)
        }
        checkRisk(BusinessRisk.CASK, false)
        checkRisk(BusinessRisk.FIRE, false)
        checkRisk(BusinessRisk.FIRE, true)
        checkRisk(BusinessRisk.DEMAND, false)
        checkRisk(BusinessRisk.COST, false)
        checkRisk(BusinessRisk.WEATHER, false)
        checkRisk(BusinessRisk.STRUCTURE, false)
    }

    private fun checkRisk(risk: BusinessRisk, protected: Boolean) {
        val name = "risk-test-${UUID.randomUUID()}.db"
        val draw = BusinessRisk.entries.takeWhile { it != risk }.sumOf {
            quarterlyChance(it.annualChance) * if (protected && it in listOf(BusinessRisk.FIRE, BusinessRisk.STRUCTURE)) 0.4 else 1.0
        } + quarterlyChance(risk.annualChance) * (if (protected && risk == BusinessRisk.FIRE) 0.4 else 1.0) / 2
        val random = object : Random() {
            override fun nextBits(bitCount: Int): Int = 0
            override fun nextDouble(): Double = draw
        }
        try {
            GameDatabase(targetContext, name, businessRandom = random).use { db ->
                val id = db.createGame("Risk", "Tester")
                db.addWarehouse(id, "Rickhouse", 50)
                val warehouse = db.warehouses(id).single()
                if (protected) {
                    db.protectWarehouse(id, warehouse.id, "Safety")
                    db.protectWarehouse(id, warehouse.id, "Insurance")
                }
                db.addBatch(id, warehouse.id, "Stock", 2, "BOURBON")
                db.nextTurn(id)
                when (risk) {
                    BusinessRisk.CASK -> {
                        check(db.batches(id).single().yieldFactor == 0.94)
                        db.nextTurn(id)
                        check(db.batches(id).single().yieldFactor == 0.94)
                        GameDatabase(targetContext, name, businessRandom = random).use { reopened ->
                            reopened.nextTurn(id)
                            check(reopened.batches(id).single().yieldFactor == 0.94)
                            reopened.nextTurn(id)
                            check(reopened.batches(id).single().yieldFactor == 0.94 * 0.94)
                        }
                    }
                    BusinessRisk.FIRE -> {
                        check(db.batches(id).single().yieldFactor == if (protected) 0.75 else 0.4)
                        check(db.warehouses(id).single().condition < 20)
                        check(db.ledger(id).any { it.description.startsWith("Insurance claim") } == protected)
                    }
                    BusinessRisk.DEMAND -> {
                        check(db.businessState(id).demandQuarters == 2)
                        check(db.businessState(id).demandFactor(db.businessState(id).demandType) == 0.8)
                        check(db.standings(id).all {
                            db.businessState(it.game.id).demandQuarters == 2 &&
                                db.businessState(it.game.id).demandType == db.businessState(id).demandType
                        })
                        db.nextTurn(id)
                        db.nextTurn(id)
                        check(db.businessState(id).demandQuarters == 0)
                    }
                    BusinessRisk.COST -> {
                        check(db.businessState(id).productionFactor == 1.2)
                        check(db.standings(id).all { db.businessState(it.game.id).productionFactor == 1.2 })
                        val cash = db.game(id)!!.cash
                        db.addBatch(id, warehouse.id, "Expensive", 1, "BOURBON")
                        check(db.game(id)!!.cash == cash - 2_400)
                        db.nextTurn(id)
                        check(db.businessState(id).productionFactor == 1.0)
                    }
                    BusinessRisk.WEATHER -> {
                        check(db.businessState(id).storageFactor == 1.2)
                        db.nextTurn(id)
                        check(db.businessState(id).storageFactor == 1.0)
                    }
                    BusinessRisk.STRUCTURE -> {
                        check(db.batches(id).single().yieldFactor == 0.85)
                        check(db.warehouses(id).single().condition < 20)
                    }
                }
            }
        } finally {
            targetContext.deleteDatabase(name)
        }
    }

    private fun checkMigration() {
        val name = "migration-test-${UUID.randomUUID()}.db"
        try {
            LegacyDatabase(targetContext, name).use { legacy ->
                val sql = legacy.writableDatabase
                sql.execSQL("INSERT INTO games VALUES (1, 'Legacy', 'Tester', 2020, 4, 60)")
                sql.execSQL("INSERT INTO warehouses VALUES (1, 1, 'Old warehouse', 50)")
                sql.execSQL("INSERT INTO batches VALUES (1, 1, 1, 'Old batch', 2, 6, 'BOURBON')")
                sql.execSQL("INSERT INTO ledger VALUES (1, 1, '4-2020', 'Old transaction', -40)")
            }
            GameDatabase(targetContext, name, businessRandom = calmBusiness).use { migrated ->
                check(migrated.game(1)!!.cash == 6_000.0)
                val batch = migrated.batches(1).single()
                check(batch.ageMonths == 6 && batch.baseQuality == 40)
                check(batch.cask == Cask.FRESH_OAK && batch.productionGrade == ProductionGrade.STANDARD)
                check(migrated.ledger(1).single().amount == -4_000.0)
                migrated.nextTurn(1)
                check(migrated.game(1)!!.year == 2021 && migrated.game(1)!!.quarter == 1)
                migrated.releaseBatch(1, batch.id)
                check(migrated.releases(1).single().inventory == 31)
            }
        } finally {
            targetContext.deleteDatabase(name)
        }
    }

    private fun checkReleaseMigration() {
        val name = "release-migration-test-${UUID.randomUUID()}.db"
        try {
            VersionTwoDatabase(targetContext, name).use { legacy ->
                val sql = legacy.writableDatabase
                sql.execSQL("INSERT INTO games VALUES (1, 'Legacy', 'Tester', 2020, 1, 25)")
                sql.execSQL("INSERT INTO releases VALUES (1, 1, 'Old release', 'BOURBON', 60, 100, 10, 20, 40)")
            }
            GameDatabase(targetContext, name).use { migrated ->
                check(migrated.game(1)!!.cash == 2_500.0)
                val release = migrated.releases(1).single()
                check(release.price == roundedPrice(2_000 * suggestedPrice(60, 100) / 1_920) &&
                    release.revenue == 4_000.0 && release.inventory == 10 && !release.special)
                check(!migrated.game(1)!!.campaignActive)
            }
            GameDatabase(targetContext, name).use { reopened ->
                check(reopened.game(1)!!.cash == 2_500.0 &&
                    reopened.releases(1).single().price == roundedPrice(2_000 * suggestedPrice(60, 100) / 1_920))
            }
        } finally {
            targetContext.deleteDatabase(name)
        }
    }

    private fun checkVersionFourMigration() {
        val name = "version-four-test-${UUID.randomUUID()}.db"
        try {
            VersionFourDatabase(targetContext, name).use { legacy ->
                legacy.writableDatabase.execSQL("INSERT INTO releases VALUES (1, 1, 'Reserve', 'BOURBON', 80, 100, 20, 2000, 4000, 1)")
            }
            GameDatabase(targetContext, name).use { migrated ->
                val release = migrated.releases(1).single()
                check(release.special && !release.awardActive && release.lastCompetitionTurn == -1L)
                check(release.price == roundedPrice(2_000 * suggestedPrice(80, 100) / 2_360) && release.revenue == 4_000.0)
            }
        } finally {
            targetContext.deleteDatabase(name)
        }
    }

    private fun checkVersionFiveMigration() {
        val name = "version-five-test-${UUID.randomUUID()}.db"
        try {
            VersionFiveDatabase(targetContext, name).use { legacy ->
                val sql = legacy.writableDatabase
                sql.execSQL("INSERT INTO games VALUES (1, 'Established', 'Tester', 2030, 4, 10000000, 1)")
                sql.execSQL("INSERT INTO releases VALUES (1, 1, 'Winner', 'BOURBON', 80, 100, 20, 2360, 40000, 0, 1, 8124)")
                sql.execSQL("INSERT INTO warehouses VALUES (1, 1, 'Original', 50)")
                sql.execSQL("INSERT INTO batches VALUES (1, 1, 1, 'Aging stock', 2, 60, 'BOURBON', 55, 'SELECT', 'REFILL')")
            }
            GameDatabase(targetContext, name).use { migrated ->
                check(migrated.game(1)!!.cash == 10_000_000.0 && migrated.game(1)!!.campaignActive)
                val release = migrated.releases(1).single()
                check(release.awardActive && release.lastCompetitionTurn == 8124L && release.recipeId == null)
                check(release.revenue == 40_000.0 && release.price == suggestedPrice(80, 100))
                check(migrated.batches(1).single().ageMonths == 60 && migrated.batches(1).single().yieldFactor == 1.0)
                check(migrated.warehouses(1).single().condition == 100)
            }
        } finally {
            targetContext.deleteDatabase(name)
        }
    }

    private fun checkVersionThreeMigration() {
        val name = "version-three-test-${UUID.randomUUID()}.db"
        try {
            VersionTwoDatabase(targetContext, name, 3).use { legacy ->
                val sql = legacy.writableDatabase
                sql.execSQL("INSERT INTO games VALUES (1, 'Legacy', 'Tester', 2020, 1, 2500)")
                sql.execSQL("INSERT INTO releases VALUES (1, 1, 'Old release', 'BOURBON', 60, 100, 10, 2000, 4000)")
            }
            GameDatabase(targetContext, name).use { migrated ->
                check(migrated.game(1)!!.cash == 2_500.0 && !migrated.game(1)!!.campaignActive)
                check(!migrated.releases(1).single().special &&
                    migrated.releases(1).single().price == roundedPrice(2_000 * suggestedPrice(60, 100) / 1_920))
            }
        } finally {
            targetContext.deleteDatabase(name)
        }
    }
}

private class LegacyDatabase(context: Context, name: String) : SQLiteOpenHelper(context, name, null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE games (id INTEGER PRIMARY KEY, distillery_name TEXT, player_name TEXT, year INTEGER, quarter INTEGER, cash REAL)")
        db.execSQL("CREATE TABLE warehouses (id INTEGER PRIMARY KEY, game_id INTEGER, name TEXT, capacity INTEGER)")
        db.execSQL("CREATE TABLE batches (id INTEGER PRIMARY KEY, game_id INTEGER, warehouse_id INTEGER, name TEXT, barrels INTEGER, age_months INTEGER, type TEXT)")
        db.execSQL("CREATE TABLE events (id INTEGER PRIMARY KEY, game_id INTEGER, date TEXT, description TEXT)")
        db.execSQL("CREATE TABLE ledger (id INTEGER PRIMARY KEY, game_id INTEGER, date TEXT, description TEXT, amount REAL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
}

private class VersionTwoDatabase(context: Context, name: String, version: Int = 2) : SQLiteOpenHelper(context, name, null, version) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE games (id INTEGER PRIMARY KEY, distillery_name TEXT, player_name TEXT, year INTEGER, quarter INTEGER, cash REAL)")
        db.execSQL("CREATE TABLE ledger (id INTEGER PRIMARY KEY, game_id INTEGER, date TEXT, description TEXT, amount REAL)")
        db.execSQL("CREATE TABLE events (id INTEGER PRIMARY KEY, game_id INTEGER, date TEXT, description TEXT)")
        db.execSQL("CREATE TABLE releases (id INTEGER PRIMARY KEY, game_id INTEGER, name TEXT, type TEXT, quality INTEGER, proof INTEGER, inventory INTEGER, price REAL, revenue REAL)")
        db.execSQL("CREATE TABLE warehouses (id INTEGER PRIMARY KEY, game_id INTEGER, name TEXT, capacity INTEGER)")
        db.execSQL("CREATE TABLE batches (id INTEGER PRIMARY KEY, game_id INTEGER, warehouse_id INTEGER, name TEXT, barrels INTEGER, age_months INTEGER, type TEXT, base_quality INTEGER, production_grade TEXT, cask TEXT)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
}

private class VersionFourDatabase(private val context: Context, private val databaseName: String) : SQLiteOpenHelper(context, databaseName, null, 4) {
    override fun onCreate(db: SQLiteDatabase) {
        VersionTwoDatabase(context = context, name = databaseName).onCreate(db)
        db.execSQL("ALTER TABLE games ADD COLUMN campaign_active INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE releases ADD COLUMN special INTEGER NOT NULL DEFAULT 0")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
}

private class VersionFiveDatabase(private val context: Context, private val databaseName: String) : SQLiteOpenHelper(context, databaseName, null, 5) {
    override fun onCreate(db: SQLiteDatabase) {
        VersionFourDatabase(context, databaseName).onCreate(db)
        db.execSQL("ALTER TABLE releases ADD COLUMN award_active INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE releases ADD COLUMN last_competition_turn INTEGER NOT NULL DEFAULT -1")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
}

private class VersionSixDatabase(private val context: Context, private val databaseName: String) : SQLiteOpenHelper(context, databaseName, null, 6) {
    override fun onCreate(db: SQLiteDatabase) {
        VersionFiveDatabase(context, databaseName).onCreate(db)
        db.execSQL("ALTER TABLE games ADD COLUMN parent_id INTEGER")
        db.execSQL("ALTER TABLE games ADD COLUMN acquired INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE games ADD COLUMN started_turn INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE warehouses ADD COLUMN condition INTEGER NOT NULL DEFAULT 100")
        db.execSQL("ALTER TABLE warehouses ADD COLUMN safety INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE warehouses ADD COLUMN insured INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE batches ADD COLUMN yield_factor REAL NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE batches ADD COLUMN recipe_id INTEGER")
        db.execSQL("ALTER TABLE batches ADD COLUMN edition INTEGER NOT NULL DEFAULT 1")
        db.execSQL("DROP TABLE releases")
        db.execSQL("""CREATE TABLE releases (id INTEGER PRIMARY KEY AUTOINCREMENT, game_id INTEGER NOT NULL,
            name TEXT NOT NULL, type TEXT NOT NULL, quality INTEGER NOT NULL, proof INTEGER NOT NULL,
            inventory INTEGER NOT NULL, price REAL NOT NULL, revenue REAL NOT NULL DEFAULT 0,
            special INTEGER NOT NULL DEFAULT 0, award_active INTEGER NOT NULL DEFAULT 0,
            last_competition_turn INTEGER NOT NULL DEFAULT -1, recipe_id INTEGER, edition INTEGER NOT NULL DEFAULT 1)""")
        db.execSQL("""CREATE TABLE business (game_id INTEGER PRIMARY KEY, cooldown INTEGER NOT NULL DEFAULT 0,
            demand_quarters INTEGER NOT NULL DEFAULT 0, demand_type TEXT NOT NULL DEFAULT 'WHISKEY',
            cost_quarters INTEGER NOT NULL DEFAULT 0, weather_quarters INTEGER NOT NULL DEFAULT 0, debt REAL NOT NULL DEFAULT 0)""")
        db.execSQL("""CREATE TABLE recipes (id INTEGER PRIMARY KEY AUTOINCREMENT, game_id INTEGER NOT NULL, name TEXT NOT NULL,
            type TEXT NOT NULL, grade TEXT NOT NULL, cask TEXT NOT NULL, target_age INTEGER NOT NULL,
            proof INTEGER NOT NULL, next_edition INTEGER NOT NULL DEFAULT 2)""")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
}

private class VersionSevenDatabase(private val context: Context, private val databaseName: String) : SQLiteOpenHelper(context, databaseName, null, 7) {
    override fun onCreate(db: SQLiteDatabase) {
        VersionSixDatabase(context, databaseName).onCreate(db)
        db.execSQL("ALTER TABLE games ADD COLUMN market_size INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE games ADD COLUMN world_expanded INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE business ADD COLUMN negative_quarters INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE business ADD COLUMN outcome TEXT NOT NULL DEFAULT ''")
        db.execSQL("ALTER TABLE releases ADD COLUMN peak_popularity REAL NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE releases ADD COLUMN inherited_popularity REAL NOT NULL DEFAULT 0")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
}
