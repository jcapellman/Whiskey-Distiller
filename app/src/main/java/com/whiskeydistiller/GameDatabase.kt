package com.whiskeydistiller

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlin.random.Random

data class Game(
    val id: Long,
    val distilleryName: String,
    val playerName: String,
    val year: Int,
    val quarter: Int,
    val cash: Double,
    val campaignActive: Boolean,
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
    val baseQuality: Int,
    val productionGrade: ProductionGrade,
    val cask: Cask,
) {
    val quality: Int get() = spiritQuality(baseQuality, ageMonths, type, cask)
}

data class GameEvent(val date: String, val description: String)
data class LedgerEntry(val description: String, val amount: Double, val date: String)

class GameDatabase(
    context: Context,
    databaseName: String = "whiskey-distiller.db",
    private val competitionRandom: Random = Random.Default,
) : SQLiteOpenHelper(context.applicationContext, databaseName, null, 5) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE games (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                distillery_name TEXT NOT NULL,
                player_name TEXT NOT NULL,
                year INTEGER NOT NULL,
                quarter INTEGER NOT NULL,
                cash REAL NOT NULL,
                campaign_active INTEGER NOT NULL DEFAULT 0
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
                type TEXT NOT NULL,
                base_quality INTEGER NOT NULL,
                production_grade TEXT NOT NULL,
                cask TEXT NOT NULL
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
        createReleases(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE batches ADD COLUMN base_quality INTEGER NOT NULL DEFAULT 40")
            db.execSQL("ALTER TABLE batches ADD COLUMN production_grade TEXT NOT NULL DEFAULT 'STANDARD'")
            db.execSQL("ALTER TABLE batches ADD COLUMN cask TEXT NOT NULL DEFAULT 'FRESH_OAK'")
            createReleases(db)
        }
        if (oldVersion < 3) {
            db.execSQL("UPDATE games SET cash = cash * 100")
            db.execSQL("UPDATE ledger SET amount = amount * 100")
            db.execSQL("UPDATE releases SET price = price * 100, revenue = revenue * 100")
            db.execSQL(
                """INSERT INTO events (game_id, date, description)
                   SELECT id, quarter || '-' || year,
                   'Economy updated: cash, release prices, revenue and ledger amounts were rescaled. Older event descriptions retain their original amounts.'
                   FROM games""",
            )
        }
        if (oldVersion < 4) {
            db.execSQL("ALTER TABLE games ADD COLUMN campaign_active INTEGER NOT NULL DEFAULT 0")
            if (oldVersion >= 2) {
                db.execSQL("ALTER TABLE releases ADD COLUMN special INTEGER NOT NULL DEFAULT 0")
            }
        }
        if (oldVersion in 2..4) {
            db.execSQL("ALTER TABLE releases ADD COLUMN award_active INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE releases ADD COLUMN last_competition_turn INTEGER NOT NULL DEFAULT -1")
        }
    }

    private fun createReleases(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE releases (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                game_id INTEGER NOT NULL,
                name TEXT NOT NULL,
                type TEXT NOT NULL,
                quality INTEGER NOT NULL,
                proof INTEGER NOT NULL,
                inventory INTEGER NOT NULL,
                price REAL NOT NULL,
                revenue REAL NOT NULL DEFAULT 0,
                special INTEGER NOT NULL DEFAULT 0,
                award_active INTEGER NOT NULL DEFAULT 0,
                last_competition_turn INTEGER NOT NULL DEFAULT -1
            )""",
        )
    }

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
        """SELECT b.id, b.warehouse_id, w.name, b.name, b.barrels, b.age_months, b.type,
                  b.base_quality, b.production_grade, b.cask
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
                        cursor.getInt(7),
                        ProductionGrade.valueOf(cursor.getString(8)),
                        Cask.valueOf(cursor.getString(9)),
                    ),
                )
            }
        }
    }

    fun addBatch(
        gameId: Long,
        warehouseId: Long,
        name: String,
        barrels: Int,
        type: String,
        grade: ProductionGrade = ProductionGrade.STANDARD,
        cask: Cask = Cask.FRESH_OAK,
    ) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val current = game(gameId) ?: error("Saved game $gameId was not found")
            val warehouse = warehouses(gameId).firstOrNull { it.id == warehouseId }
                ?: error("Warehouse $warehouseId was not found")
            require(name.isNotBlank() && barrels > 0 && barrels <= warehouse.capacity - warehouse.barrelsStored) {
                "The batch exceeds the remaining warehouse capacity or has an invalid name."
            }
            require(type in spiritTypes) { "Choose a supported spirit type." }
            val cost = barrels * grade.cost
            require(current.cash >= cost) { "Not enough cash to produce this batch." }
            db.insertOrThrow(
                "batches",
                null,
                ContentValues().apply {
                    put("game_id", gameId)
                    put("warehouse_id", warehouseId)
                    put("name", name)
                    put("barrels", barrels)
                    put("age_months", 0)
                    put("type", type)
                    put("base_quality", grade.quality + Random.nextInt(-5, 6))
                    put("production_grade", grade.name)
                    put("cask", cask.name)
                },
            )
            db.execSQL("UPDATE games SET cash = cash - ? WHERE id = ?", arrayOf<Any>(cost, gameId))
            recordTransaction(db, current, "Produced $name", -cost)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun releaseBatch(gameId: Long, batchId: Long, proof: Int = 100, price: Double? = null, special: Boolean = false) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val current = game(gameId) ?: error("Saved game $gameId was not found")
            val batch = batches(gameId).firstOrNull { it.id == batchId }
                ?: error("Batch $batchId was not found")
            val inventory = bottleYield(batch.barrels, proof)
            val quality = bottledQuality(batch.quality, batch.ageMonths, proof)
            val specialCost = if (special) batch.barrels * SPECIAL_RELEASE_COST_PER_BARREL else 0.0
            require(!special || specialReleaseEligible(batch.ageMonths, quality)) {
                "Special releases require at least $SPECIAL_RELEASE_MIN_MONTHS months and $SPECIAL_RELEASE_MIN_QUALITY quality."
            }
            require(current.cash >= specialCost || !special) { "Not enough cash for a special release." }
            val requestedPrice = price ?: suggestedPrice(quality, proof, special)
            require(requestedPrice.isFinite() && requestedPrice in 100.0..10_000.0) { "Case price must be between $100 and $10,000." }
            val casePrice = roundedPrice(requestedPrice)
            db.insertOrThrow("releases", null, ContentValues().apply {
                put("game_id", gameId)
                put("name", batch.name)
                put("type", batch.type)
                put("quality", quality)
                put("proof", proof)
                put("inventory", inventory)
                put("price", casePrice)
                put("special", if (special) 1 else 0)
            })
            check(db.delete("batches", "id = ? AND game_id = ?", arrayOf(batchId.toString(), gameId.toString())) == 1)
            if (special) {
                db.execSQL("UPDATE games SET cash = cash - ? WHERE id = ?", arrayOf<Any>(specialCost, gameId))
                recordTransaction(db, current, "Special release: ${batch.name}", -specialCost)
            }
            db.insertOrThrow("events", null, ContentValues().apply {
                put("game_id", gameId)
                put("date", "${current.quarter}-${current.year}")
                put("description", "Bottled ${batch.name}${if (special) " as a special release" else ""}: $inventory cases, quality $quality/100, $proof proof. Sales begin next quarter.")
            })
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun releases(gameId: Long): List<BottledRelease> = readableDatabase.rawQuery(
        """SELECT id, name, type, quality, proof, inventory, price, revenue, special,
                  award_active, last_competition_turn FROM releases WHERE game_id = ? ORDER BY id""",
        arrayOf(gameId.toString()),
    ).use { cursor ->
        buildList {
            while (cursor.moveToNext()) add(
                BottledRelease(cursor.getLong(0), cursor.getString(1), cursor.getString(2), cursor.getInt(3),
                    cursor.getInt(4), cursor.getInt(5), cursor.getDouble(6), cursor.getDouble(7),
                    cursor.getInt(8) != 0, cursor.getInt(9) != 0, cursor.getLong(10)),
            )
        }
    }

    fun priceRelease(gameId: Long, releaseId: Long, price: Double) {
        require(price.isFinite() && price in 100.0..10_000.0) { "Case price must be between $100 and $10,000." }
        check(writableDatabase.update("releases", ContentValues().apply { put("price", roundedPrice(price)) },
            "id = ? AND game_id = ?", arrayOf(releaseId.toString(), gameId.toString())) == 1) {
            "Release $releaseId was not found."
        }
    }

    fun startCampaign(gameId: Long) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val current = game(gameId) ?: error("Saved game $gameId was not found")
            require(!current.campaignActive) { "A campaign is already scheduled for next quarter." }
            require(current.cash >= CAMPAIGN_COST) { "Not enough cash for a marketing campaign." }
            require(releases(gameId).any { it.inventory > 0 }) { "Bottle a release before starting a campaign." }
            db.execSQL("UPDATE games SET cash = cash - ?, campaign_active = 1 WHERE id = ?", arrayOf<Any>(CAMPAIGN_COST, gameId))
            recordTransaction(db, current, "Marketing campaign for next quarter", -CAMPAIGN_COST)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun enterCompetition(gameId: Long, releaseId: Long): Boolean {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val current = game(gameId) ?: error("Saved game $gameId was not found")
            val release = releases(gameId).firstOrNull { it.id == releaseId }
                ?: error("Release $releaseId was not found.")
            val turn = competitionTurn(current.year, current.quarter)
            require(release.inventory > 0) { "A release must have inventory to enter." }
            require(release.lastCompetitionTurn != turn) { "This release has already entered this quarter." }
            require(current.cash >= COMPETITION_ENTRY_COST) { "Not enough cash for the entry fee." }
            val won = competitionRandom.nextInt(100) < competitionChance(release.quality)
            db.execSQL("UPDATE games SET cash = cash - ? WHERE id = ?", arrayOf<Any>(COMPETITION_ENTRY_COST, gameId))
            db.execSQL(
                "UPDATE releases SET award_active = ?, last_competition_turn = ? WHERE id = ? AND game_id = ?",
                arrayOf<Any>(if (won) 1 else 0, turn, releaseId, gameId),
            )
            recordTransaction(db, current, "Competition entry: ${release.name}", -COMPETITION_ENTRY_COST)
            db.insertOrThrow("events", null, ContentValues().apply {
                put("game_id", gameId)
                put("date", "${current.quarter}-${current.year}")
                put("description", if (won) {
                    "${release.name} won an award! Next quarter's demand gets a 50% boost."
                } else {
                    "${release.name} did not win an award this quarter."
                })
            })
            db.setTransactionSuccessful()
            return won
        } finally {
            db.endTransaction()
        }
    }

    fun emergencyFunding(gameId: Long) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val current = game(gameId) ?: error("Saved game $gameId was not found")
            require(current.cash < PRODUCTION_COST && batches(gameId).isEmpty() &&
                releases(gameId).none { it.inventory > 0 }) {
                "Emergency funding is only available when no batches or bottled inventory remain."
            }
            val amount = STARTING_CASH - current.cash
            db.execSQL("UPDATE games SET cash = ? WHERE id = ?", arrayOf<Any>(STARTING_CASH, gameId))
            recordTransaction(db, current, "Emergency funding", amount)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun recordTransaction(db: SQLiteDatabase, game: Game, description: String, amount: Double) {
        val date = "${game.quarter}-${game.year}"
        db.insertOrThrow("ledger", null, ContentValues().apply {
            put("game_id", game.id)
            put("date", date)
            put("description", description)
            put("amount", amount)
        })
        db.insertOrThrow("events", null, ContentValues().apply {
            put("game_id", game.id)
            put("date", date)
            put("description", "$description: ${money(amount)}.")
        })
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
            ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else 0L }
            val cost = barrels * BARREL_COST
            val cash = current.cash - cost
            db.update(
                "games",
                ContentValues().apply {
                    put("year", year)
                    put("quarter", quarter)
                    put("cash", cash)
                    put("campaign_active", 0)
                },
                "id = ?",
                arrayOf(gameId.toString()),
            )
            // Oldest releases fill a shared seasonal market; splitting batches cannot create demand.
            spiritTypes.forEach { type ->
                var marketRemaining = marketCapacity(type, quarter, current.campaignActive)
                releases(gameId).filter { it.type == type && it.inventory > 0 }.forEach { release ->
                    val sold = minOf(release.inventory, marketRemaining,
                        quarterlyDemand(release.quality, release.proof, release.price, marketFactor(type, quarter),
                            release.special, current.campaignActive, release.awardActive))
                    if (sold > 0) {
                        marketRemaining -= sold
                        val proceeds = sold * release.price
                        db.execSQL("UPDATE releases SET inventory = inventory - ?, revenue = revenue + ? WHERE id = ?",
                            arrayOf<Any>(sold, proceeds, release.id))
                        db.execSQL("UPDATE games SET cash = cash + ? WHERE id = ?", arrayOf<Any>(proceeds, gameId))
                        recordTransaction(db, current.copy(quarter = quarter, year = year), "Sold $sold cases of ${release.name}", proceeds)
                    }
                }
            }
            db.execSQL("UPDATE releases SET award_active = 0 WHERE game_id = ?", arrayOf(gameId))
            if (current.campaignActive) {
                db.insertOrThrow("events", null, ContentValues().apply {
                    put("game_id", gameId)
                    put("date", date)
                    put("description", "Marketing campaign ran this quarter and has ended.")
                })
            }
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
        getInt(getColumnIndexOrThrow("campaign_active")) != 0,
    )

    companion object {
        const val STARTING_CASH = 100_000.0
        const val PRODUCTION_COST = 2_000.0
        const val BARREL_COST = 100.0
    }
}

fun money(amount: Double): String = "$" + "%,.2f".format(java.util.Locale.US, amount)
