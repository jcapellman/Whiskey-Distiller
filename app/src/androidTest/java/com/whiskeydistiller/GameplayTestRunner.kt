package com.whiskeydistiller

import android.app.Activity
import android.app.Instrumentation
import android.os.Bundle
import java.util.UUID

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
            check(releaseValue(2, 3) == 90.0)
            db.releaseBatch(gameId, batchId)
            check(db.game(gameId)!!.cash == 130.0)
            check(db.batches(gameId).isEmpty())
            check(db.warehouses(gameId).single().barrelsStored == 0)
            check(db.ledger(gameId).map { it.amount } == listOf(90.0, -20.0, -40.0))
            check(db.events(gameId).any { it.description.startsWith("Released First") })
            check(runCatching { db.releaseBatch(gameId, batchId) }.isFailure)
            check(db.game(gameId)!!.cash == 130.0)

            db.writableDatabase.execSQL("UPDATE games SET cash = -50 WHERE id = ?", arrayOf(gameId))
            db.emergencyFunding(gameId)
            check(db.game(gameId)!!.cash == 100.0)
            check(db.ledger(gameId).first().amount == 150.0)
            db.close()
            GameDatabase(targetContext, name).use { reopened ->
                check(reopened.game(gameId)!!.cash == 100.0)
                check(reopened.batches(gameId).isEmpty())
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
}
