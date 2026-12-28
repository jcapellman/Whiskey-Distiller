package com.whiskeydistiller

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class Game(
    val id: Long,
    val distilleryName: String,
    val playerName: String,
    val year: Int,
    val quarter: Int,
    val cash: Double,
)

data class Warehouse(
    val id: Long,
    val name: String,
    val capacity: Int,
    val barrelsStored: Int,
)

data class Batch(
    val id: Long,
    val warehouseId: Long,
    val warehouseName: String,
    val name: String,
    val barrels: Int,
    val ageMonths: Int,
    val type: String,
)

data class GameEvent(val date: String, val description: String)
data class LedgerEntry(val description: String, val amount: Double, val date: String)

class GameDatabase(context: Context) :
    SQLiteOpenHelper(context.applicationContext, "whiskey-distiller.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE games (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                distillery_name TEXT NOT NULL,
                player_name TEXT NOT NULL,
                year INTEGER NOT NULL,
                quarter INTEGER NOT NULL,
                cash REAL NOT NULL
            )""",
        )
        db.execSQL(
            """CREATE TABLE warehouses (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                game_id INTEGER NOT NULL,
                name TEXT NOT NULL,
                capacity INTEGER NOT NULL
            )""",
        )
        db.execSQL(
            """CREATE TABLE batches (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                game_id INTEGER NOT NULL,
                warehouse_id INTEGER NOT NULL,
                name TEXT NOT NULL,
                barrels INTEGER NOT NULL,
                age_months INTEGER NOT NULL,
                type TEXT NOT NULL
            )""",
        )
        db.execSQL(
            """CREATE TABLE events (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                game_id INTEGER NOT NULL,
                date TEXT NOT NULL,
                description TEXT NOT NULL
            )""",
        )
        db.execSQL(
            """CREATE TABLE ledger (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                game_id INTEGER NOT NULL,
                date TEXT NOT NULL,
                description TEXT NOT NULL,
                amount REAL NOT NULL
            )""",
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun createGame(distilleryName: String, playerName: String): Long {
        val now = java.util.Calendar.getInstance()
        return writableDatabase.insertOrThrow(
            "games",
            null,
            ContentValues().apply {
                put("distillery_name", distilleryName)
                put("player_name", playerName)
                put("year", now.get(java.util.Calendar.YEAR))
                put("quarter", 1)
                put("cash", STARTING_CASH)
            },
        )
    }

    fun games(): List<Game> = readableDatabase.rawQuery(
        "SELECT * FROM games ORDER BY year DESC, quarter DESC, id DESC",
        null,
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(cursor.toGame())
        }
    }

    fun game(id: Long): Game? = readableDatabase.query(
        "games",
        null,
        "id = ?",
        arrayOf(id.toString()),
        null,
        null,
        null,
    ).use { cursor -> if (cursor.moveToFirst()) cursor.toGame() else null }

    fun warehouses(gameId: Long): List<Warehouse> = readableDatabase.rawQuery(
        """SELECT w.id, w.name, w.capacity, COALESCE(SUM(b.barrels), 0)
           FROM warehouses w LEFT JOIN batches b ON b.warehouse_id = w.id
           WHERE w.game_id = ? GROUP BY w.id ORDER BY w.name COLLATE NOCASE""",
        arrayOf(gameId.toString()),
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(Warehouse(cursor.getLong(0), cursor.getString(1), cursor.getInt(2), cursor.getInt(3)))
            }
        }
    }

    fun addWarehouse(gameId: Long, name: String, capacity: Int) {
        writableDatabase.insertOrThrow(
            "warehouses",
            null,
            ContentValues().apply {
                put("game_id", gameId)
                put("name", name)
                put("capacity", capacity)
            },
        )
    }

    fun batches(gameId: Long): List<Batch> = readableDatabase.rawQuery(
        """SELECT b.id, b.warehouse_id, w.name, b.name, b.barrels, b.age_months, b.type
           FROM batches b JOIN warehouses w ON w.id = b.warehouse_id
           WHERE b.game_id = ? ORDER BY b.name COLLATE NOCASE""",
        arrayOf(gameId.toString()),
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(
                    Batch(
                        cursor.getLong(0),
                        cursor.getLong(1),
                        cursor.getString(2),
                        cursor.getString(3),
                        cursor.getInt(4),
                        cursor.getInt(5),
                        cursor.getString(6),
                    ),
                )
            }
        }
    }

    fun addBatch(gameId: Long, warehouseId: Long, name: String, barrels: Int, type: String) {
        val warehouse = warehouses(gameId).firstOrNull { it.id == warehouseId }
            ?: error("Warehouse $warehouseId was not found")
        require(barrels > 0 && barrels <= warehouse.capacity - warehouse.barrelsStored) {
            "The batch exceeds the remaining warehouse capacity."
        }
        writableDatabase.insertOrThrow(
            "batches",
            null,
            ContentValues().apply {
                put("game_id", gameId)
                put("warehouse_id", warehouseId)
                put("name", name)
                put("barrels", barrels)
                put("age_months", 0)
                put("type", type)
            },
        )
    }

    fun events(gameId: Long): List<GameEvent> = readableDatabase.query(
        "events",
        arrayOf("date", "description"),
        "game_id = ?",
        arrayOf(gameId.toString()),
        null,
        null,
        "id DESC",
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(GameEvent(cursor.getString(0), cursor.getString(1)))
        }
    }

    fun ledger(gameId: Long): List<LedgerEntry> = readableDatabase.query(
        "ledger",
        arrayOf("description", "amount", "date"),
        "game_id = ?",
        arrayOf(gameId.toString()),
        null,
        null,
        "id DESC",
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) {
                add(LedgerEntry(cursor.getString(0), cursor.getDouble(1), cursor.getString(2)))
            }
        }
    }

    fun nextTurn(gameId: Long): Game {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val current = game(gameId) ?: error("Saved game $gameId was not found")
            val quarter = if (current.quarter == 4) 1 else current.quarter + 1
            val year = current.year + if (current.quarter == 4) 1 else 0
            val date = "$quarter-$year"
            db.execSQL("UPDATE batches SET age_months = age_months + 3 WHERE game_id = ?", arrayOf(gameId))
            val barrels = db.rawQuery(
                "SELECT COALESCE(SUM(barrels), 0) FROM batches WHERE game_id = ?",
                arrayOf(gameId.toString()),
            ).use { cursor -> if (cursor.moveToFirst()) cursor.getInt(0) else 0 }
            val cost = barrels * BARREL_COST
            val cash = current.cash - cost
            db.update(
                "games",
                ContentValues().apply {
                    put("year", year)
                    put("quarter", quarter)
                    put("cash", cash)
                },
                "id = ?",
                arrayOf(gameId.toString()),
            )
            if (cost > 0) {
                db.insertOrThrow(
                    "ledger",
                    null,
                    ContentValues().apply {
                        put("game_id", gameId)
                        put("date", date)
                        put("description", "Barrel storage")
                        put("amount", -cost)
                    },
                )
            }
            db.insertOrThrow(
                "events",
                null,
                ContentValues().apply {
                    put("game_id", gameId)
                    put("date", date)
                    put("description", if (cost > 0) "Quarterly storage cost: ${money(cost)}." else "A new quarter begins.")
                },
            )
            db.setTransactionSuccessful()
            return game(gameId) ?: error("Saved game $gameId disappeared")
        } finally {
            db.endTransaction()
        }
    }

    private fun android.database.Cursor.toGame() = Game(
        getLong(getColumnIndexOrThrow("id")),
        getString(getColumnIndexOrThrow("distillery_name")),
        getString(getColumnIndexOrThrow("player_name")),
        getInt(getColumnIndexOrThrow("year")),
        getInt(getColumnIndexOrThrow("quarter")),
        getDouble(getColumnIndexOrThrow("cash")),
    )

    companion object {
        const val STARTING_CASH = 100.0
        const val BARREL_COST = 10.0
    }
}

fun money(amount: Double): String = "$" + "%,.2f".format(java.util.Locale.US, amount)
