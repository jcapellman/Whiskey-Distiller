package com.whiskeydistiller

import android.app.Activity
import android.app.Instrumentation
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.os.Bundle
import java.util.UUID
import kotlin.math.abs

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
            val gameId = db.createGame("Test distillery", "Tester")
            val otherGameId = db.createGame("Other", "Tester")
            db.addWarehouse(gameId, "Warehouse", 10)
            val warehouseId = db.warehouses(gameId).single().id
            db.addBatch(gameId, warehouseId, "First", 2, "BOURBON")
            check(db.game(gameId)!!.cash == 60.0)
            check(db.warehouses(gameId).single().barrelsStored == 2)
            val batchId = db.batches(gameId).single().id
            check(runCatching { db.releaseBatch(otherGameId, batchId) }.isFailure)
            check(runCatching { db.addBatch(gameId, warehouseId, "Too expensive", 4, "RYE") }.isFailure)
            check(db.game(gameId)!!.cash == 60.0 && db.batches(gameId).size == 1)
            check(runCatching { db.emergencyFunding(gameId) }.isFailure)

            db.nextTurn(gameId)
            check(db.game(gameId)!!.cash == 40.0)
            check(db.batches(gameId).single().ageMonths == 3)
            val batch = db.batches(gameId).single()
            check(batch.baseQuality in 35..45 && batch.quality > batch.baseQuality)
            check(runCatching { db.releaseBatch(gameId, batchId, price = -1.0) }.isFailure)
            check(db.batches(gameId).size == 1 && db.releases(gameId).isEmpty())
            db.releaseBatch(gameId, batchId)
            check(db.game(gameId)!!.cash == 40.0)
            check(db.batches(gameId).isEmpty())
            check(db.warehouses(gameId).single().barrelsStored == 0)
            check(db.ledger(gameId).map { it.amount } == listOf(-20.0, -40.0))
            check(db.events(gameId).any { it.description.startsWith("Bottled First") })
            check(runCatching { db.releaseBatch(gameId, batchId) }.isFailure)
            val release = db.releases(gameId).single()
            check(release.inventory == 32 && release.revenue == 0.0 && release.quality == batch.quality)
            check(runCatching { db.priceRelease(otherGameId, release.id, 20.0) }.isFailure)
            check(runCatching { db.priceRelease(gameId, release.id, Double.NaN) }.isFailure)
            db.priceRelease(gameId, release.id, release.price * 1.25)
            val repriced = db.releases(gameId).single()
            check(repriced.price == roundedPrice(release.price * 1.25))
            db.nextTurn(gameId)
            val sold = db.releases(gameId).single()
            check(sold.inventory in 1..31 && sold.revenue > 0 && sold.quality == release.quality)
            check(db.game(gameId)!!.cash == 40.0 + sold.revenue)
            check(db.ledger(gameId).first().amount == sold.revenue)
            check(db.ledger(gameId).first().date.startsWith("3-"))

            db.writableDatabase.execSQL("UPDATE games SET cash = -50 WHERE id = ?", arrayOf(gameId))
            check(runCatching { db.emergencyFunding(gameId) }.isFailure)
            while (db.releases(gameId).any { it.inventory > 0 }) db.nextTurn(gameId)
            check(abs(db.releases(gameId).single().revenue - 32 * repriced.price) < 0.0001)
            db.writableDatabase.execSQL("UPDATE games SET cash = -50 WHERE id = ?", arrayOf(gameId))
            db.emergencyFunding(gameId)
            check(db.game(gameId)!!.cash == 100.0)
            check(db.ledger(gameId).first().amount == 150.0)
            checkSharedMarket(db)
            db.close()
            GameDatabase(targetContext, name).use { reopened ->
                check(reopened.game(gameId)!!.cash == 100.0)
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
        repeat(2) {
            db.addBatch(gameId, warehouseId, "Release $it", 1, "RYE")
            db.releaseBatch(gameId, db.batches(gameId).single().id, price = 1.0)
        }
        db.nextTurn(gameId)
        check(db.releases(gameId).sumOf { 16 - it.inventory } == 24)
        check(db.game(gameId)!!.cash == 84.0)
        db.nextTurn(gameId)
        check(db.releases(gameId).all { it.inventory == 0 })
        check(db.game(gameId)!!.cash == 92.0)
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
                check(migrated.game(1)!!.cash == 60.0)
                val batch = migrated.batches(1).single()
                check(batch.ageMonths == 6 && batch.baseQuality == 40)
                check(batch.cask == Cask.FRESH_OAK && batch.productionGrade == ProductionGrade.STANDARD)
                check(migrated.ledger(1).single().amount == -40.0)
                migrated.nextTurn(1)
                check(migrated.game(1)!!.year == 2021 && migrated.game(1)!!.quarter == 1)
                migrated.releaseBatch(1, batch.id)
                check(migrated.releases(1).single().inventory == 32)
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
