package com.whiskeydistiller

import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Bundle
import java.util.UUID
import kotlin.math.abs
import kotlin.random.Random

class GameplayTestRunner : Instrumentation() {
    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        val name = "gameplay-test-${UUID.randomUUID()}.db"
        val db = GameDatabase(targetContext, name)
        val result = Bundle()
        var resultCode = Activity.RESULT_OK
        try {
            GameRulesChecks.run()
            checkMigration()
            checkReleaseMigration()
            checkVersionThreeMigration()
            checkVersionFourMigration()
            checkCompetitions()
            val gameId = db.createGame("Test distillery", "Tester")
            val otherGameId = db.createGame("Other", "Tester")
            db.addWarehouse(gameId, "Warehouse", 100)
            val warehouseId = db.warehouses(gameId).single().id
            db.addBatch(gameId, warehouseId, "First", 2, "BOURBON")
            check(db.game(gameId)!!.cash == 96_000.0)
            check(db.warehouses(gameId).single().barrelsStored == 2)
            val batchId = db.batches(gameId).single().id
            check(runCatching { db.releaseBatch(otherGameId, batchId) }.isFailure)
            check(runCatching { db.addBatch(gameId, warehouseId, "Too expensive", 49, "RYE") }.isFailure)
            check(db.game(gameId)!!.cash == 96_000.0 && db.batches(gameId).size == 1)
            check(runCatching { db.emergencyFunding(gameId) }.isFailure)

            db.nextTurn(gameId)
            check(db.game(gameId)!!.cash == 95_800.0)
            check(db.batches(gameId).single().ageMonths == 3)
            val batch = db.batches(gameId).single()
            check(batch.baseQuality in 35..45 && batch.quality > batch.baseQuality)
            check(runCatching { db.releaseBatch(gameId, batchId, price = -1.0) }.isFailure)
            check(db.batches(gameId).size == 1 && db.releases(gameId).isEmpty())
            db.releaseBatch(gameId, batchId)
            check(db.game(gameId)!!.cash == 95_800.0)
            check(db.batches(gameId).isEmpty())
            check(db.warehouses(gameId).single().barrelsStored == 0)
            check(db.ledger(gameId).map { it.amount } == listOf(-200.0, -4_000.0))
            check(db.events(gameId).any { it.description.startsWith("Bottled First") })
            check(runCatching { db.releaseBatch(gameId, batchId) }.isFailure)
            val release = db.releases(gameId).single()
            check(release.inventory == 32 && release.revenue == 0.0 && release.quality == batch.quality)
            check(runCatching { db.priceRelease(otherGameId, release.id, 2_000.0) }.isFailure)
            check(runCatching { db.priceRelease(gameId, release.id, Double.NaN) }.isFailure)
            db.priceRelease(gameId, release.id, release.price * 1.25)
            val repriced = db.releases(gameId).single()
            check(repriced.price == roundedPrice(release.price * 1.25))
            db.nextTurn(gameId)
            val sold = db.releases(gameId).single()
            check(sold.inventory in 1..31 && sold.revenue > 0 && sold.quality == release.quality)
            check(db.game(gameId)!!.cash == 95_800.0 + sold.revenue)
            check(db.ledger(gameId).first().amount == sold.revenue)
            check(db.ledger(gameId).first().date.startsWith("3-"))

            db.writableDatabase.execSQL("UPDATE games SET cash = -50 WHERE id = ?", arrayOf(gameId))
            check(runCatching { db.emergencyFunding(gameId) }.isFailure)
            while (db.releases(gameId).any { it.inventory > 0 }) db.nextTurn(gameId)
            check(abs(db.releases(gameId).single().revenue - 32 * repriced.price) < 0.0001)
            db.writableDatabase.execSQL("UPDATE games SET cash = -50 WHERE id = ?", arrayOf(gameId))
            db.emergencyFunding(gameId)
            check(db.game(gameId)!!.cash == 100_000.0)
            check(db.ledger(gameId).first().amount == 100_050.0)
            checkSharedMarket(db)
            checkMarketingAndSpecial(db, name)
            db.close()
            GameDatabase(targetContext, name).use { reopened ->
                check(reopened.game(gameId)!!.cash == 100_000.0)
                check(reopened.batches(gameId).isEmpty())
                check(reopened.releases(gameId).single().inventory == 0)
                check(abs(reopened.releases(gameId).single().revenue - 32 * repriced.price) < 0.0001)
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
        db.addWarehouse(gameId, "Warehouse", 10)
        val warehouseId = db.warehouses(gameId).single().id
        repeat(6) {
            db.addBatch(gameId, warehouseId, "Release $it", 1, "RYE")
            db.releaseBatch(gameId, db.batches(gameId).single().id, price = 100.0)
        }
        db.nextTurn(gameId)
        check(db.releases(gameId).sumOf { 16 - it.inventory } == 72)
        check(db.game(gameId)!!.cash == 95_200.0)
        db.nextTurn(gameId)
        check(db.releases(gameId).all { it.inventory == 0 })
        check(db.game(gameId)!!.cash == 97_600.0)
    }

    private fun checkMarketingAndSpecial(db: GameDatabase, databaseName: String) {
        val gameId = db.createGame("Campaign test", "Tester")
        val otherId = db.createGame("Other campaign", "Tester")
        check(runCatching { db.startCampaign(gameId) }.isFailure)
        db.addWarehouse(gameId, "Warehouse", 20)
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
        check(db.game(gameId)!!.cash == 80_800.0)
        check(db.events(gameId).count { it.description.contains("campaign ran") } == 1)
        db.nextTurn(gameId)
        check(db.releases(gameId).single().inventory == 4)

        val specialGame = db.createGame("Special test", "Tester")
        db.addWarehouse(specialGame, "Warehouse", 10)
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
        check(db.releases(specialGame).single().revenue == 16 * release.price)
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
            GameDatabase(targetContext, name, random).use { db ->
                val gameId = db.createGame("Competition", "Tester")
                val otherId = db.createGame("Other", "Tester")
                db.addWarehouse(gameId, "Warehouse", 20)
                val warehouse = db.warehouses(gameId).single().id
                db.addBatch(gameId, warehouse, "Award contender", 10, "RYE")
                db.releaseBatch(gameId, db.batches(gameId).single().id)
                val id = db.releases(gameId).single().id
                db.writableDatabase.execSQL("UPDATE releases SET quality = 80, price = 2360 WHERE id = ?", arrayOf(id))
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
                val expected = quarterlyDemand(80, 100, 2360.0, marketFactor("RYE", 2), award = true)
                db.nextTurn(gameId)
                check(db.releases(gameId).single().inventory == 160 - minOf(expected, 72))
                check(!db.releases(gameId).single().awardActive)
                check(!db.enterCompetition(gameId, id))
                check(!db.releases(gameId).single().awardActive)
                check(db.events(gameId).any { it.description.contains("did not win") })
                check(runCatching { db.enterCompetition(gameId, id) }.isFailure)
                db.nextTurn(gameId)
                val expectedUnboosted = quarterlyDemand(80, 100, 2360.0, marketFactor("RYE", 3))
                check(db.releases(gameId).single().inventory == 160 - minOf(expected, 72) - expectedUnboosted)
                db.writableDatabase.execSQL("UPDATE releases SET inventory = 0 WHERE id = ?", arrayOf(id))
                check(runCatching { db.enterCompetition(gameId, id) }.isFailure)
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
            GameDatabase(targetContext, name).use { migrated ->
                check(migrated.game(1)!!.cash == 6_000.0)
                val batch = migrated.batches(1).single()
                check(batch.ageMonths == 6 && batch.baseQuality == 40)
                check(batch.cask == Cask.FRESH_OAK && batch.productionGrade == ProductionGrade.STANDARD)
                check(migrated.ledger(1).single().amount == -4_000.0)
                migrated.nextTurn(1)
                check(migrated.game(1)!!.year == 2021 && migrated.game(1)!!.quarter == 1)
                migrated.releaseBatch(1, batch.id)
                check(migrated.releases(1).single().inventory == 32)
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
                check(release.price == 2_000.0 && release.revenue == 4_000.0 && release.inventory == 10 && !release.special)
                check(!migrated.game(1)!!.campaignActive)
            }
            GameDatabase(targetContext, name).use { reopened ->
                check(reopened.game(1)!!.cash == 2_500.0 && reopened.releases(1).single().price == 2_000.0)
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
                check(release.price == 2_000.0 && release.revenue == 4_000.0)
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
                check(!migrated.releases(1).single().special && migrated.releases(1).single().price == 2_000.0)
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
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
}

private class VersionFourDatabase(context: Context, name: String) : SQLiteOpenHelper(context, name, null, 4) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE releases (id INTEGER PRIMARY KEY, game_id INTEGER, name TEXT, type TEXT, quality INTEGER, proof INTEGER, inventory INTEGER, price REAL, revenue REAL, special INTEGER NOT NULL DEFAULT 0)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
}
